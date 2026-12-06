package com.sam.ruleroverlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class RulerOverlayView extends View {

    private Paint boardPaint, handlePaint, pocketPaint, strikerPaint, coinPaint, aimPaint, bouncePaint, ghostPaint, textPaint;

    private float left, top, right, bottom;
    private float strikerX, strikerY, strikerRadius = 24f;
    private float coinX, coinY, coinRadius = 20f;
    private float aimX, aimY, aimRadius = 18f;

    private int maxBounces = 2;
    private String activeDrag = null;

    public RulerOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initPaints();
    }

    private void initPaints() {
        boardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boardPaint.setColor(Color.parseColor("#E6FFC107"));
        boardPaint.setStyle(Paint.Style.STROKE);
        boardPaint.setStrokeWidth(4f);

        handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        handlePaint.setColor(Color.parseColor("#FFFFC107"));
        handlePaint.setStyle(Paint.Style.FILL);

        pocketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pocketPaint.setColor(Color.parseColor("#59FF5252"));
        pocketPaint.setStyle(Paint.Style.FILL);

        strikerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strikerPaint.setColor(Color.parseColor("#FF00E676"));
        strikerPaint.setStyle(Paint.Style.STROKE);
        strikerPaint.setStrokeWidth(4f);

        coinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        coinPaint.setColor(Color.parseColor("#FFFF4081"));
        coinPaint.setStyle(Paint.Style.STROKE);
        coinPaint.setStrokeWidth(4f);

        aimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        aimPaint.setColor(Color.parseColor("#FFFFFFFF"));
        aimPaint.setStyle(Paint.Style.STROKE);
        aimPaint.setStrokeWidth(3f);

        bouncePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bouncePaint.setColor(Color.parseColor("#FFFFEA00"));
        bouncePaint.setStyle(Paint.Style.STROKE);
        bouncePaint.setStrokeWidth(4f);
        bouncePaint.setPathEffect(new DashPathEffect(new float[]{12f, 10f}, 0));

        ghostPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ghostPaint.setColor(Color.parseColor("#9900E676"));
        ghostPaint.setStyle(Paint.Style.STROKE);
        ghostPaint.setStrokeWidth(3f);
        ghostPaint.setPathEffect(new DashPathEffect(new float[]{8f, 8f}, 0));

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.parseColor("#FF00E676"));
        textPaint.setTextSize(34f);
        textPaint.setFakeBoldText(true);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        resetPositions();
    }

    public void resetPositions() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float size = Math.min(w - 80f, h - 80f);
        left = (w - size) / 2f;
        top = (h - size) / 2f;
        right = left + size;
        bottom = top + size;

        strikerX = left + size * 0.42f;
        strikerY = top + size * 0.80f;

        coinX = left + size * 0.52f;
        coinY = top + size * 0.45f;

        aimX = coinX - 15f;
        aimY = coinY + 20f;
        invalidate();
    }

    public void cycleBounces() {
        maxBounces = (maxBounces % 4) + 1;
        invalidate();
    }

    public int getMaxBounces() {
        return maxBounces;
    }

    private static class HitResult {
        float x, y, t, nx, ny;
    }

    private HitResult getWallHit(float ox, float oy, float dx, float dy, float r) {
        HitResult res = new HitResult();
        res.t = Float.POSITIVE_INFINITY;

        if (dx < 0) {
            float t = (left + r - ox) / dx;
            if (t > 0.01f && t < res.t) { res.t = t; res.nx = 1f; res.ny = 0f; }
        }
        if (dx > 0) {
            float t = (right - r - ox) / dx;
            if (t > 0.01f && t < res.t) { res.t = t; res.nx = -1f; res.ny = 0f; }
        }
        if (dy < 0) {
            float t = (top + r - oy) / dy;
            if (t > 0.01f && t < res.t) { res.t = t; res.nx = 0f; res.ny = 1f; }
        }
        if (dy > 0) {
            float t = (bottom - r - oy) / dy;
            if (t > 0.01f && t < res.t) { res.t = t; res.nx = 0f; res.ny = -1f; }
        }

        if (Float.isInfinite(res.t)) res.t = 1000f;
        res.x = ox + dx * res.t;
        res.y = oy + dy * res.t;
        return res;
    }

    private HitResult getCircleHit(float ox, float oy, float dx, float dy, float cx, float cy, float combR) {
        float fx = ox - cx;
        float fy = oy - cy;
        float b = 2f * (fx * dx + fy * dy);
        float c = (fx * fx + fy * fy) - combR * combR;
        float disc = b * b - 4f * c;
        if (disc < 0) return null;

        float t = (-b - (float) Math.sqrt(disc)) / 2f;
        if (t <= 0.01f) return null;

        HitResult res = new HitResult();
        res.t = t;
        res.x = ox + dx * t;
        res.y = oy + dy * t;
        return res;
    }

    private void drawBounces(Canvas canvas, float sx, float sy, float dx, float dy, float r, Paint paint) {
        float cx = sx, cy = sy, cdx = dx, cdy = dy;
        for (int i = 0; i <= maxBounces; i++) {
            HitResult hit = getWallHit(cx, cy, cdx, cdy, r);
            canvas.drawLine(cx, cy, hit.x, hit.y, paint);
            canvas.drawCircle(hit.x, hit.y, 7f, handlePaint);

            float dot = cdx * hit.nx + cdy * hit.ny;
            cdx = cdx - 2f * dot * hit.nx;
            cdy = cdy - 2f * dot * hit.ny;
            cx = hit.x;
            cy = hit.y;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // رسم الإطار والجيوب الأربعة
        canvas.drawRect(left, top, right, bottom, boardPaint);
        canvas.drawCircle(left, top, 24f, pocketPaint);
        canvas.drawCircle(right, top, 24f, pocketPaint);
        canvas.drawCircle(left, bottom, 24f, pocketPaint);
        canvas.drawCircle(right, bottom, 24f, pocketPaint);

        // مقابض تحريك الإطار
        canvas.drawCircle(left, top, 14f, handlePaint);
        canvas.drawCircle(right, bottom, 14f, handlePaint);

        // حساب متجه التصويب
        float dx = aimX - strikerX;
        float dy = aimY - strikerY;
        float len = (float) Math.hypot(dx, dy);

        if (len > 1f) {
            dx /= len;
            dy /= len;

            int deg = Math.round((float) (Math.atan2(-dy, dx) * 180.0 / Math.PI));
            canvas.drawText("الزاوية: " + deg + "°", left + 12f, top - 14f, textPaint);

            HitResult coinHit = getCircleHit(strikerX, strikerY, dx, dy, coinX, coinY, strikerRadius + coinRadius);
            HitResult wallHit = getWallHit(strikerX, strikerY, dx, dy, strikerRadius);

            if (coinHit != null && coinHit.t < wallHit.t) {
                canvas.drawLine(strikerX, strikerY, coinHit.x, coinHit.y, strikerPaint);
                canvas.drawCircle(coinHit.x, coinHit.y, strikerRadius, ghostPaint);

                float cDx = coinX - coinHit.x;
                float cDy = coinY - coinHit.y;
                float cLen = (float) Math.hypot(cDx, cDy);
                if (cLen > 0.01f) {
                    cDx /= cLen;
                    cDy /= cLen;
                    drawBounces(canvas, coinX, coinY, cDx, cDy, coinRadius, bouncePaint);
                }
            } else {
                drawBounces(canvas, strikerX, strikerY, dx, dy, strikerRadius, bouncePaint);
            }
        }

        // رسم المضرب والهدف ومقبض التوجيه
        canvas.drawCircle(strikerX, strikerY, strikerRadius, strikerPaint);
        canvas.drawCircle(coinX, coinY, coinRadius, coinPaint);
        canvas.drawCircle(aimX, aimY, aimRadius, aimPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (Math.hypot(x - aimX, y - aimY) <= 45f) {
                    activeDrag = "aim";
                    return true;
                } else if (Math.hypot(x - coinX, y - coinY) <= 45f) {
                    activeDrag = "coin";
                    return true;
                } else if (Math.hypot(x - strikerX, y - strikerY) <= 45f) {
                    activeDrag = "striker";
                    return true;
                } else if (Math.hypot(x - left, y - top) <= 40f) {
                    activeDrag = "topLeft";
                    return true;
                } else if (Math.hypot(x - right, y - bottom) <= 40f) {
                    activeDrag = "bottomRight";
                    return true;
                }
                return false;

            case MotionEvent.ACTION_MOVE:
                if (activeDrag == null) return false;
                if ("aim".equals(activeDrag)) {
                    aimX = x;
                    aimY = y;
                } else if ("coin".equals(activeDrag)) {
                    coinX = x;
                    coinY = y;
                } else if ("striker".equals(activeDrag)) {
                    float ddx = x - strikerX;
                    float ddy = y - strikerY;
                    strikerX = x;
                    strikerY = y;
                    aimX += ddx;
                    aimY += ddy;
                } else if ("topLeft".equals(activeDrag)) {
                    left = Math.min(x, right - 140f);
                    top = Math.min(y, bottom - 140f);
                } else if ("bottomRight".equals(activeDrag)) {
                    right = Math.max(x, left + 140f);
                    bottom = Math.max(y, top + 140f);
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activeDrag = null;
                return true;
        }
        return false;
    }
}
