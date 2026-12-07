package com.sam.ruleroverlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

public class RulerOverlayView extends View {

    public static class TargetDisc {
        public final float x, y, r;
        public TargetDisc(float x, float y, float r) {
            this.x = x;
            this.y = y;
            this.r = r;
        }
    }

    private Paint boardPaint, lockedBoardPaint, linePaint, bouncePaint, ringPaint, contactPaint, strikerPaint;
    private RectF boardRect = new RectF();
    private final List<TargetDisc> discs = new ArrayList<>();

    private float strikerX = 0f, strikerY = 0f, strikerRadius = 24f;
    private float aimDx = 0f, aimDy = -1f;
    private int maxBounces = 2;
    private boolean boardLocked = false;
    private boolean adjustMode = false; // مفعل فقط عند ضبط المضرب أو حدود الرقعة
    private String activeDrag = null;

    public RulerOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initPaints();
    }

    private void initPaints() {
        boardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boardPaint.setColor(Color.parseColor("#99FFC107"));
        boardPaint.setStyle(Paint.Style.STROKE);
        boardPaint.setStrokeWidth(3.5f);

        lockedBoardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        lockedBoardPaint.setColor(Color.parseColor("#4D00E676"));
        lockedBoardPaint.setStyle(Paint.Style.STROKE);
        lockedBoardPaint.setStrokeWidth(2.5f);

        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(Color.parseColor("#F2FFFFFF"));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(3.5f);

        bouncePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bouncePaint.setColor(Color.parseColor("#F2FFEA00"));
        bouncePaint.setStyle(Paint.Style.STROKE);
        bouncePaint.setStrokeWidth(3f);

        ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringPaint.setColor(Color.parseColor("#F2FFFFFF"));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(3f);

        contactPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        contactPaint.setColor(Color.parseColor("#FF00E5FF"));
        contactPaint.setStyle(Paint.Style.FILL);

        strikerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strikerPaint.setColor(Color.parseColor("#CC00E676"));
        strikerPaint.setStyle(Paint.Style.STROKE);
        strikerPaint.setStrokeWidth(3.5f);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0 && boardRect.isEmpty()) {
            resetBoardAndStriker();
        }
    }

    public void resetBoardAndStriker() {
        if (boardLocked) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float size = Math.min(w - 56f, h * 0.50f);
        float l = (w - size) / 2f;
        float t = (h - size) / 2f;
        boardRect = new RectF(l, t, l + size, t + size);

        strikerRadius = Math.max(18f, size * 0.036f);
        strikerX = boardRect.centerX();
        strikerY = boardRect.bottom - size * 0.16f;
        aimDx = 0f;
        aimDy = -1f;
        invalidate();
    }

    public void setBoardLocked(boolean locked) {
        this.boardLocked = locked;
        invalidate();
    }

    public boolean isBoardLocked() {
        return boardLocked;
    }

    public void setAdjustMode(boolean adjust) {
        this.adjustMode = adjust;
        invalidate();
    }

    public boolean isAdjustMode() {
        return adjustMode;
    }

    public void cycleBounces() {
        maxBounces = (maxBounces % 4) + 1;
        invalidate();
    }

    public int getMaxBounces() {
        return maxBounces;
    }

    public void setAimVector(float dx, float dy) {
        float len = (float) Math.hypot(dx, dy);
        if (len > 2f) {
            this.aimDx = dx / len;
            this.aimDy = dy / len;
            postInvalidate();
        }
    }

    public void setSampleDiscs(List<TargetDisc> newDiscs) {
        discs.clear();
        if (newDiscs != null) discs.addAll(newDiscs);
        postInvalidate();
    }

    private static class Hit {
        float x, y, t, nx, ny;
        TargetDisc hitDisc;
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
        for (TargetDisc d : discs) {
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
        if (boardRect.isEmpty()) return;

        canvas.drawRect(boardRect, boardLocked ? lockedBoardPaint : boardPaint);

        if (adjustMode) {
            canvas.drawCircle(strikerX, strikerY, strikerRadius, strikerPaint);
            if (!boardLocked) {
                canvas.drawCircle(boardRect.left, boardRect.top, 14f, boardPaint);
                canvas.drawCircle(boardRect.right, boardRect.bottom, 14f, boardPaint);
            }
        }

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

                    // نقطة التماس على محيط القرص الهدف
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

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!adjustMode) return false;
        float x = event.getX();
        float y = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (Math.hypot(x - strikerX, y - strikerY) <= 50f) {
                    activeDrag = "striker";
                    return true;
                } else if (!boardLocked && Math.hypot(x - boardRect.left, y - boardRect.top) <= 45f) {
                    activeDrag = "topLeft";
                    return true;
                } else if (!boardLocked && Math.hypot(x - boardRect.right, y - boardRect.bottom) <= 45f) {
                    activeDrag = "bottomRight";
                    return true;
                }
                return false;

            case MotionEvent.ACTION_MOVE:
                if (activeDrag == null) return false;
                if ("striker".equals(activeDrag)) {
                    strikerX = x;
                    strikerY = y;
                } else if ("topLeft".equals(activeDrag)) {
                    boardRect.left = Math.min(x, boardRect.right - 140f);
                    boardRect.top = Math.min(y, boardRect.bottom - 140f);
                } else if ("bottomRight".equals(activeDrag)) {
                    boardRect.right = Math.max(x, boardRect.left + 140f);
                    boardRect.bottom = Math.max(y, boardRect.top + 140f);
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
