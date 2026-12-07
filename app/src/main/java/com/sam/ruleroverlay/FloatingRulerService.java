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
import android.widget.Toast;

public class FloatingRulerService extends Service {

    private WindowManager windowManager;
    private RulerOverlayView rulerView;
    private WindowManager.LayoutParams overlayParams;
    private View bubbleView;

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
                            cycleMode();
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(bubbleView, params);
    }

    private void cycleMode() {
        if (!rulerView.isTouchEnabled()) {
            setOverlayTouchable(true);
            rulerView.setCurrentStep(RulerOverlayView.TouchStep.SET_STRIKER);
            Toast.makeText(this, "اللمس مفعل: حدد المضرب", Toast.LENGTH_SHORT).show();
            return;
        }

        switch (rulerView.getCurrentStep()) {
            case SET_STRIKER:
                rulerView.setCurrentStep(RulerOverlayView.TouchStep.SET_BALL);
                Toast.makeText(this, "حدد الكرة المطلوب ضربها", Toast.LENGTH_SHORT).show();
                break;
            case SET_BALL:
                rulerView.setCurrentStep(RulerOverlayView.TouchStep.SET_POCKET);
                Toast.makeText(this, "حدد الجيب المطلوب", Toast.LENGTH_SHORT).show();
                break;
            case SET_POCKET:
                setOverlayTouchable(false);
                Toast.makeText(this, "تم تمرير اللمس للعبة", Toast.LENGTH_SHORT).show();
                break;
            case SET_BOARD_CORNERS:
                rulerView.saveBoardConfig();
                rulerView.setCurrentStep(RulerOverlayView.TouchStep.SAVE_POCKETS);
                Toast.makeText(this, "تم حفظ اللوحة — اضغط لتحديد الجيوب", Toast.LENGTH_SHORT).show();
                break;
            case SAVE_POCKETS:
                rulerView.savePocketsConfig();
                rulerView.setCurrentStep(RulerOverlayView.TouchStep.SET_STRIKER);
                Toast.makeText(this, "تم حفظ الجيوب — حدد المضرب", Toast.LENGTH_SHORT).show();
                break;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (rulerView != null) windowManager.removeView(rulerView);
        if (bubbleView != null) windowManager.removeView(bubbleView);
    }
}
