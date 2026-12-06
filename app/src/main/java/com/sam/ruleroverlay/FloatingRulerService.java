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
import android.widget.Button;

public class FloatingRulerService extends Service {

    private WindowManager windowManager;
    private View bubbleView;
    private View overlayView;
    private RulerOverlayView rulerView;
    private boolean isExpanded = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        bubbleView = LayoutInflater.from(this).inflate(R.layout.floating_bubble, null);
        WindowManager.LayoutParams bubbleParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = 60;
        bubbleParams.y = 450;

        setupBubbleTouch(bubbleView, bubbleParams);
        windowManager.addView(bubbleView, bubbleParams);

        overlayView = LayoutInflater.from(this).inflate(R.layout.floating_overlay, null);
        WindowManager.LayoutParams overlayParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        overlayParams.gravity = Gravity.CENTER;

        rulerView = overlayView.findViewById(R.id.rulerView);
        Button btnBounces = overlayView.findViewById(R.id.btnBounces);
        Button btnReset = overlayView.findViewById(R.id.btnReset);
        Button btnMinimize = overlayView.findViewById(R.id.btnMinimize);
        Button btnClose = overlayView.findViewById(R.id.btnClose);

        btnBounces.setOnClickListener(v -> {
            rulerView.cycleBounces();
            btnBounces.setText("ارتداد: " + rulerView.getMaxBounces());
        });

        btnReset.setOnClickListener(v -> rulerView.resetPositions());
        btnMinimize.setOnClickListener(v -> toggleOverlay(false));
        btnClose.setOnClickListener(v -> stopSelf());

        overlayView.setVisibility(View.GONE);
        windowManager.addView(overlayView, overlayParams);
    }

    private void toggleOverlay(boolean show) {
        isExpanded = show;
        overlayView.setVisibility(show ? View.VISIBLE : View.GONE);
        bubbleView.setVisibility(show ? View.GONE : View.VISIBLE);
    }

    private void setupBubbleTouch(View view, WindowManager.LayoutParams params) {
        view.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            private boolean isClick;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        isClick = true;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - initialTouchX);
                        int dy = (int) (event.getRawY() - initialTouchY);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            isClick = false;
                        }
                        params.x = initialX + dx;
                        params.y = initialY + dy;
                        windowManager.updateViewLayout(view, params);
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (isClick) {
                            toggleOverlay(!isExpanded);
                        }
                        return true;
                }
                return false;
            }
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (bubbleView != null) windowManager.removeView(bubbleView);
        if (overlayView != null) windowManager.removeView(overlayView);
    }
}
