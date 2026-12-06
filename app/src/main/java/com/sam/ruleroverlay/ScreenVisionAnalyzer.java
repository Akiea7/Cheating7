package com.sam.ruleroverlay;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;

public class ScreenVisionAnalyzer {

    public static class Disc {
        public final float x, y, r;
        public final int type; // 1 = red, 2 = dark, 3 = light/white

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

    private Float prevStrikerX = null;
    private Float prevStrikerY = null;
    private float lastAimDx = 0f;
    private float lastAimDy = -1f;

    public VisionResult analyze(Bitmap bitmap, int viewWidth, int viewHeight) {
        int bw = bitmap.getWidth();
        int bh = bitmap.getHeight();
        int step = Math.max(3, Math.min(bw, bh) / 160);

        // حساب توزيع البكسلات الخشبية أفقياً وعمودياً لاكتشاف حدود الرقعة بدقة
        int[] colWoodCount = new int[bw];
        int[] rowWoodCount = new int[bh];

        for (int y = 0; y < bh; y += step) {
            for (int x = 0; x < bw; x += step) {
                int c = bitmap.getPixel(x, y);
                int r = Color.red(c);
                int g = Color.green(c);
                int b = Color.blue(c);

                // خشب الرقعة الفاتح يمتاز بارتفاع R و G وانخفاض نسبي في B مقارنة بـ R
                if (r > 170 && g > 130 && b > 75 && (r - b) > 55 && g < 225) {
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
            if (colWoodCount[x] > maxCol * 0.35f) { leftB = x; break; }
        }
        for (int x = bw - 1; x >= 0; x--) {
            if (colWoodCount[x] > maxCol * 0.35f) { rightB = x; break; }
        }

        int topB = 0, bottomB = bh - 1;
        for (int y = 0; y < bh; y++) {
            if (rowWoodCount[y] > maxRow * 0.35f) { topB = y; break; }
        }
        for (int y = bh - 1; y >= 0; y--) {
            if (rowWoodCount[y] > maxRow * 0.35f) { bottomB = y; break; }
        }

        float scaleX = (float) viewWidth / bw;
        float scaleY = (float) viewHeight / bh;

        RectF boardRect;
        if (rightB - leftB > bw * 0.35f && bottomB - topB > bh * 0.2f) {
            boardRect = new RectF(leftB * scaleX, topB * scaleY, rightB * scaleX, bottomB * scaleY);
        } else {
            float size = Math.min(viewWidth - 48f, viewHeight * 0.55f);
            float l = (viewWidth - size) / 2f;
            float t = (viewHeight - size) / 2f;
            boardRect = new RectF(l, t, l + size, t + size);
        }

        // جمع مواقع الأقراص والنقاط البيضاء داخل الرقعة
        List<float[]> redPts = new ArrayList<>();
        List<float[]> darkPts = new ArrayList<>();
        List<float[]> whiteDots = new ArrayList<>();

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
                    redPts.add(new float[]{x, y});
                } else if (r < 75 && g < 75 && b < 85) {
                    darkPts.add(new float[]{x, y});
                } else if (r > 225 && g > 225 && b > 225) {
                    whiteDots.add(new float[]{x, y});
                }
            }
        }

        List<Disc> discs = new ArrayList<>();
        float discR = Math.max(12f, boardRect.width() * 0.028f);

        for (float[] pt : clusterPoints(redPts, step * 2.5f)) {
            discs.add(new Disc(pt[0] * scaleX, pt[1] * scaleY, discR, 1));
        }
        for (float[] pt : clusterPoints(darkPts, step * 2.5f)) {
            discs.add(new Disc(pt[0] * scaleX, pt[1] * scaleY, discR, 2));
        }

        // تحديد موقع المضرب: إذا ظهرت نقاط بيضاء متتالية للتصويب نبدأ من أقرب نقطة للأسفل/المضرب
        float strikerX = prevStrikerX != null ? prevStrikerX : boardRect.centerX();
        float strikerY = prevStrikerY != null ? prevStrikerY : (boardRect.top + boardRect.height() * 0.22f);

        List<float[]> dotClusters = clusterPoints(whiteDots, step * 2.2f);
        if (dotClusters.size() >= 2) {
            // نرتب النقاط البيضاء من الأسفل للأعلى أو حسب القرب من المضرب
            float[] first = dotClusters.get(0);
            float[] last = dotClusters.get(dotClusters.size() - 1);

            float fx = first[0] * scaleX;
            float fy = first[1] * scaleY;
            float lx = last[0] * scaleX;
            float ly = last[1] * scaleY;

            // غالباً أول نقطة قريبة من المضرب وآخر نقطة باتجاه التصويب
            strikerX = fx;
            strikerY = fy;

            float vx = lx - fx;
            float vy = ly - fy;
            float len = (float) Math.hypot(vx, vy);
            if (len > 4f) {
                lastAimDx = vx / len;
                lastAimDy = vy / len;
            }
        } else if (!discs.isEmpty()) {
            // إذا لم تظهر نقاط تصويب حالياً، نوجه نحو أقرب قرص للمضرب الحالي
            Disc nearest = discs.get(0);
            float best = Float.MAX_VALUE;
            for (Disc d : discs) {
                float dist = (float) Math.hypot(d.x - strikerX, d.y - strikerY);
                if (dist > discR * 1.5f && dist < best) {
                    best = dist;
                    nearest = d;
                }
            }
            float vx = nearest.x - strikerX;
            float vy = nearest.y - strikerY;
            float len = (float) Math.hypot(vx, vy);
            if (len > 4f) {
                lastAimDx = vx / len;
                lastAimDy = vy / len;
            }
        }

        prevStrikerX = strikerX;
        prevStrikerY = strikerY;

        return new VisionResult(boardRect, discs, strikerX, strikerY, lastAimDx, lastAimDy, true);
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
