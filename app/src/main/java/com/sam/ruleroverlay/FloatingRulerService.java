package com.sam.ruleroverlay;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

public class FloatingRulerService extends Service {

    private static FloatingRulerService instance;

    private WindowManager windowManager;
    private RulerOverlayView rulerView;
    private WindowManager.LayoutParams overlayParams;
    private View bubbleView;

    private boolean visibleState = true;
    private boolean touchAimMode = false;
    private float dragStartX = 0f, dragStartY = 0f;

    public static FloatingRulerService getInstance() {
        return instance;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        setupOverlayWindow();
        setupQuickBubble();
    }

    private void setupOverlayWindow() {
        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        rulerView = new RulerOverlayView(this, null);
        overlayParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        overlayParams.gravity = Gravity.TOP | Gravity.START;
        windowManager.addView(rulerView, overlayParams);

        rulerView.setOnTouchListener((v, event) -> {
            if (!touchAimMode || !visibleState) return false;
            float x = event.getX();
            float y = event.getY();
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    dragStartX = x;
                    dragStartY = y;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    // سحب عكسي مثل سحب المضرب للخلف للتصويب للأمام
                    float dx = dragStartX - x;
                    float dy = dragStartY - y;
                    if (Math.hypot(dx, dy) > 4f) {
                        rulerView.setAimVector(dx, dy);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    return true;
            }
            return false;
        });
    }

    private void setTouchAimMode(boolean enabled) {
        this.touchAimMode = enabled;
        if (enabled) {
            overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        } else {
            overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        }
        if (rulerView != null && rulerView.isAttachedToWindow()) {
            windowManager.updateViewLayout(rulerView, overlayParams);
        }
    }

    private void setupQuickBubble() {
        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        bubbleView = LayoutInflater.from(this).inflate(R.layout.floating_bubble, null);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = 16;
        params.y = 260;

        bubbleView.setOnTouchListener(new View.OnTouchListener() {
            private int ix, iy;
            private float tx, ty;
            private boolean click;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        ix = params.x;
                        iy = params.y;
                        tx = event.getRawX();
                        ty = event.getRawY();
                        click = true;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - tx);
                        int dy = (int) (event.getRawY() - ty);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) click = false;
                        params.x = ix - dx;
                        params.y = iy + dy;
                        windowManager.updateViewLayout(v, params);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (click) {
                            // نقرة واحدة:
                            // 1) لعب وتمرير لمس (المسطرة ظاهرة)
                            // 2) توجيه بالسحب المباشر للمسطرة
                            // 3) قفل الرقعة والعودة للعب
                            if (!visibleState) {
                                visibleState = true;
                                rulerView.setVisibility(View.VISIBLE);
                                setTouchAimMode(false);
                            } else if (!touchAimMode) {
                                setTouchAimMode(true);
                            } else {
                                setTouchAimMode(false);
                                rulerView.setBoardLocked(true);
                            }
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(bubbleView, params);
    }

    public void updateAimFromDrag(float dx, float dy) {
        if (rulerView == null || !visibleState) return;
        rulerView.setAimVector(dx, dy);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        instance = null;
        if (rulerView != null) windowManager.removeView(rulerView);
        if (bubbleView != null) windowManager.removeView(bubbleView);
    }
}
