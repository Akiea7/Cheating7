package com.sam.ruleroverlay;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

public class FloatingRulerService extends Service {

    private WindowManager windowManager;
    private RulerOverlayView rulerView;
    private WindowManager.LayoutParams overlayParams;
    private View bubbleView;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean longPressTriggered = false;

    private final Runnable longPressRunnable = () -> {
        longPressTriggered = true;
        cycleCalibrationMode();
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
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
    }

    private void setOverlayTouchable(boolean touchable) {
        rulerView.setTouchEnabled(touchable);
        if (touchable) {
            overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        } else {
            overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        }
        if (rulerView.isAttachedToWindow()) {
            windowManager.updateViewLayout(rulerView, overlayParams);
        }
    }

    private void cycleCalibrationMode() {
        setOverlayTouchable(true);
        RulerOverlayView.TouchMode mode = rulerView.getTouchMode();
        if (mode != RulerOverlayView.TouchMode.CALIBRATE_BOARD) {
            rulerView.setTouchMode(RulerOverlayView.TouchMode.CALIBRATE_BOARD);
            Toast.makeText(this, "معايرة الإطار: اضغط أعلى يسار ثم أسفل يمين", Toast.LENGTH_SHORT).show();
        } else {
            rulerView.saveBoardConfig();
            rulerView.setTouchMode(RulerOverlayView.TouchMode.CALIBRATE_POCKETS);
            Toast.makeText(this, "معايرة الجيوب: اضغط على كل جيب للحفظ", Toast.LENGTH_SHORT).show();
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
                        longPressTriggered = false;
                        handler.postDelayed(longPressRunnable, 650);
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - tx);
                        int dy = (int) (event.getRawY() - ty);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            click = false;
                            handler.removeCallbacks(longPressRunnable);
                        }
                        params.x = ix - dx;
                        params.y = iy + dy;
                        windowManager.updateViewLayout(v, params);
                        return true;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        handler.removeCallbacks(longPressRunnable);
                        if (!longPressTriggered && click) {
                            if (rulerView.getTouchMode() != RulerOverlayView.TouchMode.PICK_STRIKER_BALL_POCKET) {
                                rulerView.saveBoardConfig();
                                rulerView.savePocketsConfig();
                                rulerView.setTouchMode(RulerOverlayView.TouchMode.PICK_STRIKER_BALL_POCKET);
                                setOverlayTouchable(false);
                                Toast.makeText(FloatingRulerService.this, "تم الحفظ والعودة للعب", Toast.LENGTH_SHORT).show();
                            } else if (!rulerView.isTouchEnabled()) {
                                setOverlayTouchable(true);
                                Toast.makeText(FloatingRulerService.this, "حدد المضرب ثم الكرة ثم الجيب", Toast.LENGTH_SHORT).show();
                            } else {
                                setOverlayTouchable(false);
                                Toast.makeText(FloatingRulerService.this, "تم تمرير اللمس للعبة", Toast.LENGTH_SHORT).show();
                            }
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(bubbleView, params);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(longPressRunnable);
        if (rulerView != null) windowManager.removeView(rulerView);
        if (bubbleView != null) windowManager.removeView(bubbleView);
    }
}
