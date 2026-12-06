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

    private float smoothSx = -1f;
    private float smoothSy = -1f;
    private float smoothDx = 0f;
    private float smoothDy = -1f;

    public VisionResult analyze(Bitmap bitmap, int viewWidth, int viewHeight) {
        int bw = bitmap.getWidth();
        int bh = bitmap.getHeight();
        int step = Math.max(3, Math.min(bw, bh) / 150);

        int[] colWood = new int[bw];
        int[] rowWood = new int[bh];

        for (int y = 0; y < bh; y += step) {
            for (int x = 0; x < bw; x += step) {
                int c = bitmap.getPixel(x, y);
                int r = Color.red(c);
                int g = Color.green(c);
                int b = Color.blue(c);

                if (r > 175 && g > 132 && b > 75 && (r - b) > 55 && g < 220) {
                    for (int dx = 0; dx < step && x + dx < bw; dx++) colWood[x + dx]++;
                    for (int dy = 0; dy < step && y + dy < bh; dy++) rowWood[y + dy]++;
                }
            }
        }

        int maxCol = 1, maxRow = 1;
        for (int v : colWood) if (v > maxCol) maxCol = v;
        for (int v : rowWood) if (v > maxRow) maxRow = v;

        int leftB = 0, rightB = bw - 1;
        for (int x = 0; x < bw; x++) if (colWood[x] > maxCol * 0.42f) { leftB = x; break; }
        for (int x = bw - 1; x >= 0; x--) if (colWood[x] > maxCol * 0.42f) { rightB = x; break; }

        int topB = 0, bottomB = bh - 1;
        for (int y = 0; y < bh; y++) if (rowWood[y] > maxRow * 0.42f) { topB = y; break; }
        for (int y = bh - 1; y >= 0; y--) if (rowWood[y] > maxRow * 0.42f) { bottomB = y; break; }

        float scaleX = (float) viewWidth / bw;
        float scaleY = (float) viewHeight / bh;

        RectF boardRect;
        if (rightB - leftB > bw * 0.35f && bottomB - topB > bh * 0.2f) {
            float l = leftB * scaleX;
            float t = topB * scaleY;
            float rRect = rightB * scaleX;
            float bRect = bottomB * scaleY;
            float padX = (rRect - l) * 0.035f;
            float padY = (bRect - t) * 0.05f;
            boardRect = new RectF(l + padX, t + padY, rRect - padX, bRect - padY);
        } else {
            float size = Math.min(viewWidth - 48f, viewHeight * 0.52f);
            float l = (viewWidth - size) / 2f;
            float t = (viewHeight - size) / 2f;
            boardRect = new RectF(l, t, l + size, t + size);
        }

        List<float[]> redPts = new ArrayList<>();
        List<float[]> darkPts = new ArrayList<>();
        List<float[]> arrowPts = new ArrayList<>(); // السهم البرتقالي/الأصفر للمؤشر

        int sx0 = Math.max(0, leftB);
        int sx1 = Math.min(bw - 1, rightB);
        int sy0 = Math.max(0, topB);
        int sy1 = Math.min(bh - 1, bottomB);

        for (int y = sy0; y <= sy1; y += step) {
            for (int x = sx0; x <= sx1; x += step) {
                int c = bitmap.getPixel(x, y);
                int r = Color.red(c);
                int g = Color.green(c);
                int b = Color.blue(c);

                if (r > 175 && g < 85 && b < 85) {
                    redPts.add(new float[]{x * scaleX, y * scaleY});
                } else if (r < 75 && g < 75 && b < 85) {
                    darkPts.add(new float[]{x * scaleX, y * scaleY});
                } else if (r > 215 && g > 110 && g < 210 && b < 60) {
                    arrowPts.add(new float[]{x * scaleX, y * scaleY});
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

        if (smoothSx < 0f) {
            smoothSx = boardRect.centerX();
            smoothSy = boardRect.top + boardRect.height() * 0.22f;
        }

        // تحديد المضرب والاتجاه من السهم إذا ظهر، وإلا الحفاظ على آخر موضع واتجاه بسلاسة
        List<float[]> arrowClusters = clusterPoints(arrowPts, Math.max(12f, step * scaleX * 2.2f));
        float targetSx = smoothSx;
        float targetSy = smoothSy;
        float targetDx = smoothDx;
        float targetDy = smoothDy;

        if (!arrowClusters.isEmpty()) {
            // نأخذ مركز كتلة السهم كاتجاه وموقع قريب من المضرب
            float ax = 0f, ay = 0f;
            for (float[] p : arrowClusters) {
                ax += p[0];
                ay += p[1];
            }
            ax /= arrowClusters.size();
            ay /= arrowClusters.size();

            float vx = ax - smoothSx;
            float vy = ay - smoothSy;
            float len = (float) Math.hypot(vx, vy);
            if (len > 6f) {
                targetDx = vx / len;
                targetDy = vy / len;
            }
        }

        float alpha = 0.35f;
        smoothSx += alpha * (targetSx - smoothSx);
        smoothSy += alpha * (targetSy - smoothSy);

        float bdx = smoothDx + alpha * (targetDx - smoothDx);
        float bdy = smoothDy + alpha * (targetDy - smoothDy);
        float blen = (float) Math.hypot(bdx, bdy);
        if (blen > 0.01f) {
            smoothDx = bdx / blen;
            smoothDy = bdy / blen;
        }

        return new VisionResult(boardRect, discs, smoothSx, smoothSy, smoothDx, smoothDy, true);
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
