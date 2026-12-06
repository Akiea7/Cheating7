package com.sam.ruleroverlay;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;

public class ScreenVisionAnalyzer {

    public static class Disc {
        public final float x, y, r;
        public final int type; // 0 = neutral/striker, 1 = red, 2 = dark

        public Disc(float x, float y, float r, int type) {
            this.x = x;
            this.y = y;
            this.r = r;
            this.type = type;
        }
    }

    public static class VisionResult {
        public final RectF boardRect;
        public final List<Disc> discs;
        public final float strikerX, strikerY;
        public final float aimDirX, aimDirY;
        public final boolean hasAimVector;

        public VisionResult(RectF boardRect, List<Disc> discs, float strikerX, float strikerY,
                            float aimDirX, float aimDirY, boolean hasAimVector) {
            this.boardRect = boardRect;
            this.discs = discs;
            this.strikerX = strikerX;
            this.strikerY = strikerY;
            this.aimDirX = aimDirX;
            this.aimDirY = aimDirY;
            this.hasAimVector = hasAimVector;
        }
    }

    public VisionResult analyze(Bitmap bitmap, int viewWidth, int viewHeight) {
        int bw = bitmap.getWidth();
        int bh = bitmap.getHeight();
        int step = Math.max(4, Math.min(bw, bh) / 140);

        int minX = bw, maxX = 0, minY = bh, maxY = 0;
        int boardSamples = 0;

        List<float[]> redPts = new ArrayList<>();
        List<float[]> darkPts = new ArrayList<>();

        for (int y = step; y < bh - step; y += step) {
            for (int x = step; x < bw - step; x += step) {
                int c = bitmap.getPixel(x, y);
                int r = Color.red(c);
                int g = Color.green(c);
                int b = Color.blue(c);

                // كشف الخشب الفاتح للرقعة (يستبعد الخلفية الزرقاء الداكنة بالخارج)
                boolean isBoardWood = (r > 155 && g > 115 && b > 65 && r > b + 35);
                if (isBoardWood) {
                    boardSamples++;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;

                    // تصنيف الأقراص الحمراء والداكنة داخل الرقعة
                    if (r > 165 && g < 85 && b < 85) {
                        redPts.add(new float[]{x, y});
                    } else if (r < 75 && g < 75 && b < 85) {
                        darkPts.add(new float[]{x, y});
                    }
                }
            }
        }

        float scaleX = (float) viewWidth / bw;
        float scaleY = (float) viewHeight / bh;

        RectF boardRect;
        if (boardSamples > 80 && maxX > minX + 60 && maxY > minY + 60) {
            boardRect = new RectF(minX * scaleX, minY * scaleY, maxX * scaleX, maxY * scaleY);
        } else {
            float size = Math.min(viewWidth - 60f, viewHeight - 160f);
            float l = (viewWidth - size) / 2f;
            float t = (viewHeight - size) / 2f;
            boardRect = new RectF(l, t, l + size, t + size);
        }

        List<Disc> discs = new ArrayList<>();
        float discR = Math.max(12f, boardRect.width() * 0.028f);

        for (float[] pt : clusterPoints(redPts, step * 2.2f)) {
            discs.add(new Disc(pt[0] * scaleX, pt[1] * scaleY, discR, 1));
        }
        for (float[] pt : clusterPoints(darkPts, step * 2.2f)) {
            discs.add(new Disc(pt[0] * scaleX, pt[1] * scaleY, discR, 2));
        }

        // موقع افتراضي للمضرب قرب أسفل الرقعة مع إمكانية توجيهه نحو أقرب قرص
        float strikerX = boardRect.centerX() + boardRect.width() * 0.14f;
        float strikerY = boardRect.bottom - boardRect.height() * 0.16f;

        float aimDx = 0f, aimDy = -1f;
        boolean hasAim = false;

        if (!discs.isEmpty()) {
            Disc target = discs.get(0);
            float bestDist = Float.MAX_VALUE;
            for (Disc d : discs) {
                float dist = (float) Math.hypot(d.x - strikerX, d.y - strikerY);
                if (dist > discR * 2f && dist < bestDist) {
                    bestDist = dist;
                    target = d;
                }
            }
            float vx = target.x - strikerX;
            float vy = target.y - strikerY;
            float len = (float) Math.hypot(vx, vy);
            if (len > 1f) {
                aimDx = vx / len;
                aimDy = vy / len;
                hasAim = true;
            }
        }

        return new VisionResult(boardRect, discs, strikerX, strikerY, aimDx, aimDy, hasAim);
    }

    private List<float[]> clusterPoints(List<float[]> pts, float radius) {
        List<float[]> centers = new ArrayList<>();
        for (float[] p : pts) {
            boolean merged = false;
            for (float[] c : centers) {
                if (Math.hypot(p[0] - c[0], p[1] - c[1]) <= radius) {
                    c[0] = (c[0] + p[0]) / 2f;
                    c[1] = (c[1] + p[1]) / 2f;
                    merged = true;
                    break;
                }
            }
            if (!merged) {
                centers.add(new float[]{p[0], p[1]});
            }
        }
        return centers;
    }
}
