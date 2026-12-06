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

    private RectF smoothBoard = null;
    private float smoothSx = -1f;
    private float smoothSy = -1f;
    private float smoothDx = 0f;
    private float smoothDy = -1f;

    public VisionResult analyze(Bitmap bitmap, int viewWidth, int viewHeight) {
        int bw = bitmap.getWidth();
        int bh = bitmap.getHeight();
        int step = Math.max(2, Math.min(bw, bh) / 180);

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
        for (int x = 0; x < bw; x++) if (colWood[x] > maxCol * 0.45f) { leftB = x; break; }
        for (int x = bw - 1; x >= 0; x--) if (colWood[x] > maxCol * 0.45f) { rightB = x; break; }

        int topB = 0, bottomB = bh - 1;
        for (int y = 0; y < bh; y++) if (rowWood[y] > maxRow * 0.45f) { topB = y; break; }
        for (int y = bh - 1; y >= 0; y--) if (rowWood[y] > maxRow * 0.45f) { bottomB = y; break; }

        float scaleX = (float) viewWidth / bw;
        float scaleY = (float) viewHeight / bh;

        RectF detectedBoard;
        if (rightB - leftB > bw * 0.4f && bottomB - topB > bh * 0.25f) {
            float l = leftB * scaleX;
            float t = topB * scaleY;
            float rRect = rightB * scaleX;
            float bRect = bottomB * scaleY;
            float padX = (rRect - l) * 0.04f;
            float padY = (bRect - t) * 0.055f;
            detectedBoard = new RectF(l + padX, t + padY, rRect - padX, bRect - padY);
        } else {
            float size = Math.min(viewWidth - 48f, viewHeight * 0.50f);
            float l = (viewWidth - size) / 2f;
            float t = (viewHeight - size) / 2f;
            detectedBoard = new RectF(l, t, l + size, t + size);
        }

        if (smoothBoard == null) {
            smoothBoard = new RectF(detectedBoard);
        } else {
            float bAlpha = 0.15f;
            smoothBoard.left += bAlpha * (detectedBoard.left - smoothBoard.left);
            smoothBoard.top += bAlpha * (detectedBoard.top - smoothBoard.top);
            smoothBoard.right += bAlpha * (detectedBoard.right - smoothBoard.right);
            smoothBoard.bottom += bAlpha * (detectedBoard.bottom - smoothBoard.bottom);
        }

        List<float[]> redPts = new ArrayList<>();
        List<float[]> darkPts = new ArrayList<>();
        List<float[]> arrowPts = new ArrayList<>();
        List<float[]> whitePts = new ArrayList<>();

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
                } else if (r > 220 && g >= 95 && g <= 185 && b < 65) {
                    arrowPts.add(new float[]{x * scaleX, y * scaleY});
                } else if (r > 235 && g > 235 && b > 235) {
                    whitePts.add(new float[]{x * scaleX, y * scaleY});
                }
            }
        }

        List<Disc> discs = new ArrayList<>();
        float discR = Math.max(12f, smoothBoard.width() * 0.028f);
        for (float[] pt : clusterPoints(redPts, step * scaleX * 2.5f)) {
            discs.add(new Disc(pt[0], pt[1], discR, 1));
        }
        for (float[] pt : clusterPoints(darkPts, step * scaleX * 2.5f)) {
            discs.add(new Disc(pt[0], pt[1], discR, 2));
        }

        if (smoothSx < 0f) {
            smoothSx = smoothBoard.centerX();
            smoothSy = smoothBoard.bottom - smoothBoard.height() * 0.16f;
        }

        float targetSx = smoothSx;
        float targetSy = smoothSy;
        float targetDx = smoothDx;
        float targetDy = smoothDy;

        // إذا ظهر السهم البرتقالي، المضرب يكون قريباً جداً من قاعدة السهم
        List<float[]> arrowClusters = clusterPoints(arrowPts, Math.max(10f, step * scaleX * 2.5f));
        if (!arrowClusters.isEmpty()) {
            float ax = 0f, ay = 0f;
            for (float[] p : arrowClusters) {
                ax += p[0];
                ay += p[1];
            }
            ax /= arrowClusters.size();
            ay /= arrowClusters.size();

            // نبحث عن أقرب نقطة بيضاء أو موقع المضرب على خط المضرب السفلي
            float[] nearDot = null;
            float bestDotDist = smoothBoard.width() * 0.25f;
            for (float[] wp : whitePts) {
                float d = (float) Math.hypot(wp[0] - ax, wp[1] - ay);
                if (d < bestDotDist) {
                    bestDotDist = d;
                    nearDot = wp;
                }
            }

            if (nearDot != null) {
                targetSx = nearDot[0];
                targetSy = nearDot[1];
            } else {
                // المضرب غالباً يقع خلف/قريب من السهم على خط المضرب
                targetSx = ax;
                targetSy = Math.min(smoothBoard.bottom - discR, ay + discR * 1.1f);
            }

            float vx = ax - targetSx;
            float vy = ay - targetSy;
            float len = (float) Math.hypot(vx, vy);
            if (len > 3f) {
                targetDx = vx / len;
                targetDy = vy / len;
            }
        } else {
            // إذا لم يظهر سهم برتقالي، نتحقق من وجود نقاط بيضاء متراصفة قرب خط المضرب السفلي
            float baselineY = smoothBoard.bottom - smoothBoard.height() * 0.16f;
            float bestX = smoothSx;
            float bestDiff = Float.MAX_VALUE;
            for (float[] wp : whitePts) {
                if (Math.abs(wp[1] - baselineY) < smoothBoard.height() * 0.08f
                        && wp[0] > smoothBoard.left + discR
                        && wp[0] < smoothBoard.right - discR) {
                    float diff = Math.abs(wp[0] - smoothSx);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        bestX = wp[0];
                    }
                }
            }
            if (bestDiff < smoothBoard.width() * 0.35f) {
                targetSx = bestX;
                targetSy = baselineY;
            }
        }

        float alpha = 0.4f;
        smoothSx += alpha * (targetSx - smoothSx);
        smoothSy += alpha * (targetSy - smoothSy);

        float bdx = smoothDx + alpha * (targetDx - smoothDx);
        float bdy = smoothDy + alpha * (targetDy - smoothDy);
        float blen = (float) Math.hypot(bdx, bdy);
        if (blen > 0.01f) {
            smoothDx = bdx / blen;
            smoothDy = bdy / blen;
        }

        return new VisionResult(new RectF(smoothBoard), discs, smoothSx, smoothSy, smoothDx, smoothDy, true);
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
