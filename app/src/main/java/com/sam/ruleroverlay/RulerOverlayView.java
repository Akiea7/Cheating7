package com.sam.ruleroverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

public class RulerOverlayView extends View {

    private static final String PREFS_NAME = "carrom_saved_config";

    public enum TouchMode {
        PICK_STRIKER_BALL_POCKET,
        CALIBRATE_BOARD,
        CALIBRATE_POCKETS
    }

    private Paint boardPaint, pocketPaint, strikerPaint, ballPaint, toBallPaint, pathPaint, contactPaint;
    private RectF boardRect = new RectF();
    private final List<PointF> pockets = new ArrayList<>();

    private PointF strikerPos = new PointF();
    private PointF ballPos = null;
    private PointF targetPocket = null;

    private float discRadius = 22f;
    private float strikerRadius = 28f;

    private boolean touchEnabled = false;
    private TouchMode touchMode = TouchMode.PICK_STRIKER_BALL_POCKET;
    private int pickStage = 0; // 0 = striker, 1 = ball, 2 = pocket
    private int boardCornerStage = 0; // 0 = top-left, 1 = bottom-right

    public RulerOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initPaints();
        loadSavedConfig();
    }

    private void initPaints() {
        boardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boardPaint.setColor(Color.parseColor("#B3FFC107"));
        boardPaint.setStyle(Paint.Style.STROKE);
        boardPaint.setStrokeWidth(3.5f);

        pocketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pocketPaint.setColor(Color.parseColor("#CCFF9100"));
        pocketPaint.setStyle(Paint.Style.STROKE);
        pocketPaint.setStrokeWidth(3.5f);

        strikerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strikerPaint.setColor(Color.parseColor("#E600E676"));
        strikerPaint.setStyle(Paint.Style.STROKE);
        strikerPaint.setStrokeWidth(4f);

        ballPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ballPaint.setColor(Color.parseColor("#E6FF5252"));
        ballPaint.setStyle(Paint.Style.STROKE);
        ballPaint.setStrokeWidth(4f);

        toBallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        toBallPaint.setColor(Color.parseColor("#F2FFFFFF"));
        toBallPaint.setStyle(Paint.Style.STROKE);
        toBallPaint.setStrokeWidth(3.5f);

        pathPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pathPaint.setColor(Color.parseColor("#F2FFEA00"));
        pathPaint.setStyle(Paint.Style.STROKE);
        pathPaint.setStrokeWidth(3.5f);

        contactPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        contactPaint.setColor(Color.parseColor("#FF00E5FF"));
        contactPaint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0 && boardRect.isEmpty()) {
            float size = Math.min(w - 56f, h * 0.50f);
            float l = (w - size) / 2f;
            float t = (h - size) / 2f;
            boardRect.set(l, t, l + size, t + size);
            updateSizesFromBoard();
            strikerPos.set(boardRect.centerX(), boardRect.bottom - size * 0.16f);
            if (pockets.isEmpty()) {
                setDefaultPockets();
            }
        }
    }

    private void updateSizesFromBoard() {
        float bw = Math.max(120f, boardRect.width());
        discRadius = Math.max(14f, bw * 0.028f);
        strikerRadius = Math.max(18f, bw * 0.036f);
    }

    private void setDefaultPockets() {
        pockets.clear();
        pockets.add(new PointF(boardRect.left + discRadius, boardRect.top + discRadius));
        pockets.add(new PointF(boardRect.right - discRadius, boardRect.top + discRadius));
        pockets.add(new PointF(boardRect.left + discRadius, boardRect.bottom - discRadius));
        pockets.add(new PointF(boardRect.right - discRadius, boardRect.bottom - discRadius));
    }

    public void loadSavedConfig() {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.contains("board_left")) {
            boardRect.set(
                    prefs.getFloat("board_left", boardRect.left),
                    prefs.getFloat("board_top", boardRect.top),
                    prefs.getFloat("board_right", boardRect.right),
                    prefs.getFloat("board_bottom", boardRect.bottom)
            );
            updateSizesFromBoard();
        }
        int count = prefs.getInt("pocket_count", 0);
        if (count > 0) {
            pockets.clear();
            for (int i = 0; i < count; i++) {
                pockets.add(new PointF(
                        prefs.getFloat("pocket_x_" + i, 0f),
                        prefs.getFloat("pocket_y_" + i, 0f)
                ));
            }
        }
        invalidate();
    }

    public void saveBoardConfig() {
        SharedPreferences.Editor ed = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        ed.putFloat("board_left", boardRect.left);
        ed.putFloat("board_top", boardRect.top);
        ed.putFloat("board_right", boardRect.right);
        ed.putFloat("board_bottom", boardRect.bottom);
        ed.apply();
    }

    public void savePocketsConfig() {
        SharedPreferences.Editor ed = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        ed.putInt("pocket_count", pockets.size());
        for (int i = 0; i < pockets.size(); i++) {
            ed.putFloat("pocket_x_" + i, pockets.get(i).x);
            ed.putFloat("pocket_y_" + i, pockets.get(i).y);
        }
        ed.apply();
    }

    public void setTouchEnabled(boolean enabled) {
        this.touchEnabled = enabled;
        if (enabled) {
            pickStage = 0;
        }
        invalidate();
    }

    public boolean isTouchEnabled() {
        return touchEnabled;
    }

    public void setTouchMode(TouchMode mode) {
        this.touchMode = mode;
        if (mode == TouchMode.CALIBRATE_BOARD) {
            boardCornerStage = 0;
        } else if (mode == TouchMode.CALIBRATE_POCKETS) {
            pockets.clear();
        } else {
            pickStage = 0;
        }
        invalidate();
    }

    public TouchMode getTouchMode() {
        return touchMode;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (boardRect.isEmpty()) return;

        canvas.drawRect(boardRect, boardPaint);

        float pocketR = discRadius * 1.35f;
        for (PointF p : pockets) {
            canvas.drawCircle(p.x, p.y, pocketR, pocketPaint);
        }

        canvas.drawCircle(strikerPos.x, strikerPos.y, strikerRadius, strikerPaint);

        if (ballPos != null) {
            canvas.drawCircle(ballPos.x, ballPos.y, discRadius, ballPaint);
        }

        if (ballPos != null && targetPocket != null) {
            float vx = targetPocket.x - ballPos.x;
            float vy = targetPocket.y - ballPos.y;
            float dist = (float) Math.hypot(vx, vy);

            if (dist > 1f) {
                float dirX = vx / dist;
                float dirY = vy / dist;

                // نقطة التماس على حافة الكرة
                float contactX = ballPos.x - dirX * discRadius;
                float contactY = ballPos.y - dirY * discRadius;

                // مركز المضرب عند لحظة التماس
                float strikeTargetX = contactX - dirX * strikerRadius;
                float strikeTargetY = contactY - dirY * strikerRadius;

                canvas.drawLine(strikerPos.x, strikerPos.y, strikeTargetX, strikeTargetY, toBallPaint);
                canvas.drawCircle(contactX, contactY, 7f, contactPaint);
                canvas.drawLine(ballPos.x, ballPos.y, targetPocket.x, targetPocket.y, pathPaint);
            }
        } else if (ballPos != null) {
            canvas.drawLine(strikerPos.x, strikerPos.y, ballPos.x, ballPos.y, toBallPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!touchEnabled) return false;
        if (event.getAction() != MotionEvent.ACTION_DOWN && event.getAction() != MotionEvent.ACTION_MOVE) {
            return false;
        }

        float x = event.getX();
        float y = event.getY();

        if (touchMode == TouchMode.CALIBRATE_BOARD && event.getAction() == MotionEvent.ACTION_DOWN) {
            if (boardCornerStage == 0) {
                boardRect.left = x;
                boardRect.top = y;
                boardCornerStage = 1;
            } else {
                boardRect.right = Math.max(x, boardRect.left + 120f);
                boardRect.bottom = Math.max(y, boardRect.top + 120f);
                updateSizesFromBoard();
                saveBoardConfig();
                boardCornerStage = 0;
            }
            invalidate();
            return true;
        }

        if (touchMode == TouchMode.CALIBRATE_POCKETS && event.getAction() == MotionEvent.ACTION_DOWN) {
            pockets.add(new PointF(x, y));
            savePocketsConfig();
            invalidate();
            return true;
        }

        // تسلسل سريع: مضرب -> كرة -> جيب
        if (pickStage == 0) {
            strikerPos.set(x, y);
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                pickStage = 1;
            }
            invalidate();
            return true;
        } else if (pickStage == 1 && event.getAction() == MotionEvent.ACTION_DOWN) {
            ballPos = new PointF(x, y);
            pickStage = 2;
            invalidate();
            return true;
        } else if (pickStage == 2 && event.getAction() == MotionEvent.ACTION_DOWN) {
            if (!pockets.isEmpty()) {
                PointF best = pockets.get(0);
                float minD = Float.MAX_VALUE;
                for (PointF p : pockets) {
                    float d = (float) Math.hypot(p.x - x, p.y - y);
                    if (d < minD) {
                        minD = d;
                        best = p;
                    }
                }
                targetPocket = best;
            } else {
                targetPocket = new PointF(x, y);
            }
            pickStage = 0;
            invalidate();
            return true;
        }

        return false;
    }
}
