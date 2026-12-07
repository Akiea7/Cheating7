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

    public enum TouchStep {
        SET_STRIKER,
        SET_BALL,
        SET_POCKET,
        SET_BOARD_CORNERS,
        SAVE_POCKETS
    }

    private Paint boardPaint, pocketPaint, strikerPaint, ballPaint, pathPaint, toBallPaint, contactPaint;
    private RectF boardRect = new RectF();
    private final List<PointF> pockets = new ArrayList<>();

    private PointF strikerPos = new PointF();
    private PointF ballPos = null;
    private PointF targetPocket = null;

    private float discRadius = 22f;
    private float strikerRadius = 28f;

    private boolean touchEnabled = false;
    private TouchStep currentStep = TouchStep.SET_STRIKER;
    private int boardCornerIndex = 0; // 0 = top-left, 1 = bottom-right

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
                initDefaultPockets();
            }
        }
    }

    private void updateSizesFromBoard() {
        float bw = Math.max(120f, boardRect.width());
        discRadius = Math.max(14f, bw * 0.028f);
        strikerRadius = Math.max(18f, bw * 0.036f);
    }

    private void initDefaultPockets() {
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
                    prefs.getFloat("board_left", 0f),
                    prefs.getFloat("board_top", 0f),
                    prefs.getFloat("board_right", 0f),
                    prefs.getFloat("board_bottom", 0f)
            );
            updateSizesFromBoard();
        }
        int pocketCount = prefs.getInt("pocket_count", 0);
        if (pocketCount > 0) {
            pockets.clear();
            for (int i = 0; i < pocketCount; i++) {
                float px = prefs.getFloat("pocket_x_" + i, 0f);
                float py = prefs.getFloat("pocket_y_" + i, 0f);
                pockets.add(new PointF(px, py));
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
        invalidate();
    }

    public boolean isTouchEnabled() {
        return touchEnabled;
    }

    public void setCurrentStep(TouchStep step) {
        this.currentStep = step;
        if (step == TouchStep.SET_BOARD_CORNERS) {
            boardCornerIndex = 0;
        } else if (step == TouchStep.SAVE_POCKETS) {
            pockets.clear();
        }
        invalidate();
    }

    public TouchStep getCurrentStep() {
        return currentStep;
    }

    public void moveStrikerBy(float dx, float dy) {
        strikerPos.x += dx;
        strikerPos.y += dy;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (boardRect.isEmpty()) return;

        // 1. رسم حدود اللوحة المحفوظة
        canvas.drawRect(boardRect, boardPaint);

        // 2. رسم الجيوب المحفوظة
        float pocketR = discRadius * 1.35f;
        for (PointF p : pockets) {
            canvas.drawCircle(p.x, p.y, pocketR, pocketPaint);
        }

        // 3. رسم المضرب
        canvas.drawCircle(strikerPos.x, strikerPos.y, strikerRadius, strikerPaint);

        // 4. رسم الكرة المطلوب ضربها
        if (ballPos != null) {
            canvas.drawCircle(ballPos.x, ballPos.y, discRadius, ballPaint);
        }

        // 5. حساب ورسم المسار من المضرب -> نقطة التماس على الكرة -> الجيب المحدد
        if (ballPos != null && targetPocket != null) {
            float toPocketX = targetPocket.x - ballPos.x;
            float toPocketY = targetPocket.y - ballPos.y;
            float pocketDist = (float) Math.hypot(toPocketX, toPocketY);

            if (pocketDist > 1f) {
                float dirX = toPocketX / pocketDist;
                float dirY = toPocketY / pocketDist;

                // نقطة التماس على حافة الكرة (بالاتجاه المعاكس لحركة الكرة نحو الجيب)
                float contactX = ballPos.x - dirX * discRadius;
                float contactY = ballPos.y - dirY * discRadius;

                // مركز المضرب المطلوب عند لحظة التماس
                float strikeCenterX = contactX - dirX * strikerRadius;
                float strikeCenterY = contactY - dirY * strikerRadius;

                // خط من موقع المضرب الحالي نحو نقطة التماس/الاصطدام
                canvas.drawLine(strikerPos.x, strikerPos.y, strikeCenterX, strikeCenterY, toBallPaint);

                // نقطة التماس (Contact Point)
                canvas.drawCircle(contactX, contactY, 7f, contactPaint);

                // مسار الكرة من موقعها الحالي إلى الجيب المحدد
                canvas.drawLine(ballPos.x, ballPos.y, targetPocket.x, targetPocket.y, pathPaint);
            }
        } else if (ballPos != null) {
            // خط مباشر من المضرب إلى الكرة إذا لم يُحدّد الجيب بعد
            canvas.drawLine(strikerPos.x, strikerPos.y, ballPos.x, ballPos.y, toBallPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!touchEnabled) return false;

        float x = event.getX();
        float y = event.getY();

        if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
            if (currentStep == TouchStep.SET_STRIKER) {
                strikerPos.set(x, y);
                invalidate();
                return true;
            } else if (currentStep == TouchStep.SET_BALL && event.getAction() == MotionEvent.ACTION_DOWN) {
                ballPos = new PointF(x, y);
                invalidate();
                return true;
            } else if (currentStep == TouchStep.SET_POCKET && event.getAction() == MotionEvent.ACTION_DOWN) {
                if (!pockets.isEmpty()) {
                    PointF nearest = pockets.get(0);
                    float bestDist = Float.MAX_VALUE;
                    for (PointF p : pockets) {
                        float d = (float) Math.hypot(p.x - x, p.y - y);
                        if (d < bestDist) {
                            bestDist = d;
                            nearest = p;
                        }
                    }
                    targetPocket = nearest;
                } else {
                    targetPocket = new PointF(x, y);
                }
                invalidate();
                return true;
            } else if (currentStep == TouchStep.SET_BOARD_CORNERS && event.getAction() == MotionEvent.ACTION_DOWN) {
                if (boardCornerIndex == 0) {
                    boardRect.left = x;
                    boardRect.top = y;
                    boardCornerIndex = 1;
                } else {
                    boardRect.right = Math.max(x, boardRect.left + 120f);
                    boardRect.bottom = Math.max(y, boardRect.top + 120f);
                    updateSizesFromBoard();
                    saveBoardConfig();
                    boardCornerIndex = 0;
                }
                invalidate();
                return true;
            } else if (currentStep == TouchStep.SAVE_POCKETS && event.getAction() == MotionEvent.ACTION_DOWN) {
                pockets.add(new PointF(x, y));
                savePocketsConfig();
                invalidate();
                return true;
            }
        }
        return false;
    }
}
