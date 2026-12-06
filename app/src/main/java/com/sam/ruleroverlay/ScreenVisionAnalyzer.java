package com.sam.ruleroverlay;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;

public class ScreenVisionAnalyzer {

    public static class Disc {
        public final float x, y, r;
        public final int type; // 1 = red, 2 = dark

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

    private float smoothStrikerX = -1f;
    private float smoothStrikerY = -1f;
    private float smoothDx = 0f;
    private float smoothDy = -1f;

    public VisionResult analyze(Bitmap bitmap, int viewWidth, int viewHeight) {
        int bw = bitmap.getWidth();
        int bh = bitmap.getHeight();
        int step = Math.max(3, Math.min(bw, bh) / 160);

        int[] colWoodCount = new int[bw];
        int[] rowWoodCount = new int[bh];

        for (int y = 0; y < bh; y += step) {
            for (int x = 0; x < bw; x += step) {
                int c = bitmap.getPixel(x, y);
                int r = Color.red(c);
                int g = Color.green(c);
                int b = Color.blue(c);

                if (r > 175 && g > 132 && b > 75 && (r - b) > 55 && g < 220) {
                    for (int dx = 0; dx < step && x + dx < bw; dx++) colWoodCount[x + dx]++;
                    for (int dy = 0; dy < step && y + dy < bh; dy++) rowWoodCount[y + dy]++;
                }
            }
        }

        int maxCol = 1, maxRow = 1;
        for (int v : colWoodCount) if (v > maxCol) maxCol = v;
        for (int v : rowWoodCount) if (v > maxRow) maxRow = v;

        int leftB = 0, rightB = bw - 1;
        for (int x = 0; x < bw; x++) {
            if (colWoodCount[x] > maxCol * 0.42f) { leftB = x; break; }
        }
        for (int x = bw - 1; x >= 0; x--) {
            if (colWoodCount[x] > maxCol * 0.42f) { rightB = x; break; }
        }

        int topB = 0, bottomB = bh - 1;
        for (int y = 0; y < bh; y++) {
            if (rowWoodCount[y] > maxRow * 0.42f) { topB = y; break; }
        }
        for (int y = bh - 1; y >= 0; y--) {
            if (rowWoodCount[y] > maxRow * 0.42f) { bottomB = y; break; }
        }

        float scaleX = (float) viewWidth / bw;
        float scaleY = (float) viewHeight / bh;

        RectF boardRect;
        if (rightB - leftB > bw * 0.35f && bottomB - topB > bh * 0.2f) {
            float l = leftB * scaleX;
            float t = topB * scaleY;
            float rRect = rightB * scaleX;
            float bRect = bottomB * scaleY;
            // تقليص طفيف لإبعاد الحواف الخارجية وشريط المضرب السفلي
            float padX = (rRect - l) * 0.03f;
            float padY = (bRect - t) * 0.045f;
            boardRect = new RectF(l + padX, t + padY, rRect - padX, bRect - padY);
        } else {
            float size = Math.min(viewWidth - 48f, viewHeight * 0.52f);
            float l = (viewWidth - size) / 2f;
            float t = (viewHeight - size) / 2f;
            boardRect = new RectF(l, t, l + size, t + size);
        }

        List<float[]> redPts = new ArrayList<>();
        List<float[]> darkPts = new ArrayList<>();
        List<float[]> whitePts = new ArrayList<>();

        int startX = Math.max(0, leftB);
        int endX = Math.min(bw - 1, rightB);
        int startY = Math.max(0, topB);
        int endY = Math.min(bh - 1, bottomB);

        for (int y = startY; y <= endY; y += step) {
            for (int x = startX; x <= endX; x += step) {
                int c = bitmap.getPixel(x, y);
                int r = Color.red(c);
                int g = Color.green(c);
                int b = Color.blue(c);

                if (r > 175 && g < 85 && b < 85) {
                    redPts.add(new float[]{x * scaleX, y * scaleY});
                } else if (r < 75 && g < 75 && b < 85) {
                    darkPts.add(new float[]{x * scaleX, y * scaleY});
                } else if (r > 232 && g > 232 && b > 232) {
                    whitePts.add(new float[]{x * scaleX, y * scaleY});
                }
            }
        }

        List<Disc> discs = new ArrayList<>();
        float discR = Math.max(12f, boardRect.width() * 0.028f);
        for (float[] pt : clusterPoints(redPts, step * scaleX * 2.5f)) {
            discs.add(new Disc(pt[0], pt[1], discR, 1));
        }
        for (float[] pt : clusterPoints(darkPts, step * scaleX * 2.5f)) {
            discs.add(new Disc(pt[0], pt[1], discR, 2));
        }

        if (smoothStrikerX < 0f) {
            smoothStrikerX = boardRect.centerX();
            smoothStrikerY = boardRect.top + boardRect.height() * 0.22f;
        }

        // البحث عن أفضل زوج من النقاط البيضاء المتقاربة داخل الرقعة لتحديد اتجاه التصويب
        List<float[]> wClusters = clusterPoints(whitePts, Math.max(10f, step * scaleX * 2f));
        float targetSx = smoothStrikerX;
        float targetSy = smoothStrikerY;
        float targetDx = smoothDx;
        float targetDy = smoothDy;

        if (wClusters.size() >= 2) {
            float bestScore = Float.MAX_VALUE;
            float[] pA = null, pB = null;
            for (int i = 0; i < wClusters.size(); i++) {
                for (int j = i + 1; j < wClusters.size(); j++) {
                    float dist = (float) Math.hypot(wClusters.get(j)[0] - wClusters.get(i)[0],
                            wClusters.get(j)[1] - wClusters.get(i)[1]);
                    if (dist > 18f && dist < boardRect.width() * 0.45f) {
                        float midDistToPrev = (float) Math.hypot(
                                ((wClusters.get(i)[0] + wClusters.get(j)[0]) * 0.5f) - smoothStrikerX,
                                ((wClusters.get(i)[1] + wClusters.get(j)[1]) * 0.5f) - smoothStrikerY);
                        float score = midDistToPrev - dist * 0.25f;
                        if (score < bestScore) {
                            bestScore = score;
                            pA = wClusters.get(i);
                            pB = wClusters.get(j);
                        }
                    }
                }
            }

            if (pA != null && pB != null) {
                // نختار النقطة الأقرب لموقع المضرب الحالي كنقطة بداية
                float dA = (float) Math.hypot(pA[0] - smoothStrikerX, pA[1] - smoothStrikerY);
                float dB = (float) Math.hypot(pB[0] - smoothStrikerX, pB[1] - smoothStrikerY);
                float[] startPt = dA <= dB ? pA : pB;
                float[] endPt = dA <= dB ? pB : pA;

                targetSx = startPt[0];
                targetSy = startPt[1];
                float vx = endPt[0] - startPt[0];
                float vy = endPt[1] - startPt[1];
                float len = (float) Math.hypot(vx, vy);
                if (len > 2f) {
                    targetDx = vx / len;
                    targetDy = vy / len;
                }
            }
        }

        // تنعيم الحركة لمنع القفزات العشوائية بين الإطارات
        float alpha = 0.35f;
        smoothStrikerX = smoothStrikerX + alpha * (targetSx - smoothStrikerX);
        smoothStrikerY = smoothStrikerY + alpha * (targetSy - smoothStrikerY);

        float blendDx = smoothDx + alpha * (targetDx - smoothDx);
        float blendDy = smoothDy + alpha * (targetDy - smoothDy);
        float bLen = (float) Math.hypot(blendDx, blendDy);
        if (bLen > 0.01f) {
            smoothDx = blendDx / bLen;
            smoothDy = blendDy / bLen;
        }

        return new VisionResult(boardRect, discs, smoothStrikerX, smoothStrikerY, smoothDx, smoothDy, true);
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
