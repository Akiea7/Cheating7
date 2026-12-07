package com.sam.ruleroverlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import java.util.Collections;
import java.util.List;

public class RulerOverlayView extends View {

    private Paint boardPaint, linePaint, bouncePaint, ringPaint, contactPaint;
    private RectF boardRect = new RectF();
    private List<ScreenVisionAnalyzer.Disc> discs = Collections.emptyList();
    private float strikerX = 0f, strikerY = 0f, strikerRadius = 24f;
    private float aimDx = 0f, aimDy = -1f;
    private boolean hasVision = false;
    private int maxBounces = 2;

    public RulerOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initPaints();
    }

    private void initPaints() {
        boardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boardPaint.setColor(Color.parseColor("#66FFC107"));
        boardPaint.setStyle(Paint.Style.STROKE);
        boardPaint.setStrokeWidth(3f);

        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(Color.parseColor("#E6FFFFFF"));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(3.5f);

        bouncePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bouncePaint.setColor(Color.parseColor("#E6FFEA00"));
        bouncePaint.setStyle(Paint.Style.STROKE);
        bouncePaint.setStrokeWidth(3f);

        ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringPaint.setColor(Color.parseColor("#E6FFFFFF"));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(3f);

        // لون مميز لنقطة التماس (Contact Point) على حافة القرص الهدف
        contactPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        contactPaint.setColor(Color.parseColor("#FF00E5FF"));
        contactPaint.setStyle(Paint.Style.FILL);
    }

    public void updateVision(ScreenVisionAnalyzer.VisionResult result) {
        if (result == null) return;
        this.boardRect = result.boardRect;
        this.discs = result.discs;
        this.strikerX = result.strikerX;
        this.strikerY = result.strikerY;
        this.aimDx = result.aimDirX;
        this.aimDy = result.aimDirY;
        this.strikerRadius = Math.max(16f, boardRect.width() * 0.035f);
        this.hasVision = true;
        postInvalidate();
    }

    public void cycleBounces() {
        maxBounces = (maxBounces % 4) + 1;
        postInvalidate();
    }

    public int getMaxBounces() {
        return maxBounces;
    }

    private static class Hit {
        float x, y, t, nx, ny;
        ScreenVisionAnalyzer.Disc hitDisc;
    }

    private Hit getWallHit(float ox, float oy, float dx, float dy, float r) {
        Hit h = new Hit();
        h.t = Float.POSITIVE_INFINITY;

        if (dx < 0) {
            float t = (boardRect.left + r - ox) / dx;
            if (t > 0.01f && t < h.t) { h.t = t; h.nx = 1f; h.ny = 0f; }
        }
        if (dx > 0) {
            float t = (boardRect.right - r - ox) / dx;
            if (t > 0.01f && t < h.t) { h.t = t; h.nx = -1f; h.ny = 0f; }
        }
        if (dy < 0) {
            float t = (boardRect.top + r - oy) / dy;
            if (t > 0.01f && t < h.t) { h.t = t; h.nx = 0f; h.ny = 1f; }
        }
        if (dy > 0) {
            float t = (boardRect.bottom - r - oy) / dy;
            if (t > 0.01f && t < h.t) { h.t = t; h.nx = 0f; h.ny = -1f; }
        }

        if (Float.isInfinite(h.t)) h.t = 900f;
        h.x = ox + dx * h.t;
        h.y = oy + dy * h.t;
        return h;
    }

    private Hit getDiscHit(float ox, float oy, float dx, float dy, float r) {
        Hit best = null;
        for (ScreenVisionAnalyzer.Disc d : discs) {
            float combR = r + d.r;
            float fx = ox - d.x;
            float fy = oy - d.y;
            float b = 2f * (fx * dx + fy * dy);
            float c = (fx * fx + fy * fy) - combR * combR;
            float disc = b * b - 4f * c;
            if (disc < 0) continue;

            float t = (-b - (float) Math.sqrt(disc)) / 2f;
            if (t > 2f && (best == null || t < best.t)) {
                best = new Hit();
                best.t = t;
                best.x = ox + dx * t;
                best.y = oy + dy * t;
                best.hitDisc = d;
            }
        }
        return best;
    }

    private void drawWallBounces(Canvas canvas, float sx, float sy, float dx, float dy, float r) {
        float cx = sx, cy = sy, cdx = dx, cdy = dy;
        for (int i = 0; i <= maxBounces; i++) {
            Hit wall = getWallHit(cx, cy, cdx, cdy, r);
            canvas.drawLine(cx, cy, wall.x, wall.y, i == 0 ? linePaint : bouncePaint);
            canvas.drawCircle(wall.x, wall.y, 7f, ringPaint);

            float dot = cdx * wall.nx + cdy * wall.ny;
            cdx = cdx - 2f * dot * wall.nx;
            cdy = cdy - 2f * dot * wall.ny;
            cx = wall.x;
            cy = wall.y;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!hasVision) return;

        canvas.drawRect(boardRect, boardPaint);

        float len = (float) Math.hypot(aimDx, aimDy);
        if (len > 0.01f) {
            float dx = aimDx / len;
            float dy = aimDy / len;

            Hit discHit = getDiscHit(strikerX, strikerY, dx, dy, strikerRadius);
            Hit wallHit = getWallHit(strikerX, strikerY, dx, dy, strikerRadius);

            if (discHit != null && discHit.t < wallHit.t) {
                canvas.drawLine(strikerX, strikerY, discHit.x, discHit.y, linePaint);
                canvas.drawCircle(discHit.x, discHit.y, strikerRadius * 0.85f, ringPaint);

                float cDx = discHit.hitDisc.x - discHit.x;
                float cDy = discHit.hitDisc.y - discHit.y;
                float cLen = (float) Math.hypot(cDx, cDy);
                if (cLen > 0.01f) {
                    float dirX = cDx / cLen;
                    float dirY = cDy / cLen;

                    // حساب نقطة التماس على محيط القرص الهدف ورسمها
                    float contactX = discHit.hitDisc.x - dirX * discHit.hitDisc.r;
                    float contactY = discHit.hitDisc.y - dirY * discHit.hitDisc.r;
                    canvas.drawCircle(contactX, contactY, 6.5f, contactPaint);

                    drawWallBounces(canvas, discHit.hitDisc.x, discHit.hitDisc.y, dirX, dirY, discHit.hitDisc.r);
                }
            } else {
                drawWallBounces(canvas, strikerX, strikerY, dx, dy, strikerRadius);
            }
        }
    }
}
