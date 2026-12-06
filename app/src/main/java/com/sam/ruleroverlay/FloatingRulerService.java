package com.sam.ruleroverlay;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.nio.ByteBuffer;

public class FloatingRulerService extends Service {

    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_DATA = "data";
    private static final String CHANNEL_ID = "ruler_vision_channel";

    private WindowManager windowManager;
    private RulerOverlayView rulerView;
    private View quickControlView;

    private MediaProjectionManager projectionManager;
    private MediaProjection mediaProjection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;

    private HandlerThread workerThread;
    private Handler workerHandler;
    private ScreenVisionAnalyzer analyzer = new ScreenVisionAnalyzer();

    private boolean trackingEnabled = true;
    private long lastAnalyzeMs = 0L;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        projectionManager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);

        workerThread = new HandlerThread("VisionAnalyzerThread");
        workerThread.start();
        workerHandler = new Handler(workerThread.getLooper());

        startForegroundNotification();
        setupTouchPassThroughOverlay();
        setupQuickPill();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED);
            Intent data = intent.getParcelableExtra(EXTRA_DATA);
            if (resultCode == Activity.RESULT_OK && data != null) {
                startScreenCapture(resultCode, data);
            }
        }
        return START_STICKY;
    }

    private void startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "تتبع المسطرة الذكية", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);

            Notification n = new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle("المسطرة الذكية نشطة")
                    .setContentText("تعمل تلقائياً مع تمرير اللمس للعبة")
                    .setSmallIcon(android.R.drawable.ic_menu_compass)
                    .build();

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(202, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(202, n);
            }
        }
    }

    private void setupTouchPassThroughOverlay() {
        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        rulerView = new RulerOverlayView(this, null);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        windowManager.addView(rulerView, params);
    }

    private void setupQuickPill() {
        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        quickControlView = LayoutInflater.from(this).inflate(R.layout.floating_bubble, null);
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

        quickControlView.setOnTouchListener(new View.OnTouchListener() {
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
                            trackingEnabled = !trackingEnabled;
                            rulerView.setVisibility(trackingEnabled ? View.VISIBLE : View.GONE);
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(quickControlView, params);
    }

    private void startScreenCapture(int resultCode, Intent data) {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int width = metrics.widthPixels / 2;
        int height = metrics.heightPixels / 2;
        int density = metrics.densityDpi;

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        mediaProjection = projectionManager.getMediaProjection(resultCode, data);

        virtualDisplay = mediaProjection.createVirtualDisplay(
                "RulerVisionDisplay",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(),
                null,
                workerHandler
        );

        imageReader.setOnImageAvailableListener(reader -> {
            long now = System.currentTimeMillis();
            if (!trackingEnabled || now - lastAnalyzeMs < 50) {
                Image img = reader.acquireLatestImage();
                if (img != null) img.close();
                return;
            }
            lastAnalyzeMs = now;

            Image image = reader.acquireLatestImage();
            if (image == null) return;

            try {
                Bitmap bmp = imageToBitmap(image, width, height);
                if (bmp != null && rulerView != null) {
                    ScreenVisionAnalyzer.VisionResult res =
                            analyzer.analyze(bmp, rulerView.getWidth(), rulerView.getHeight());
                    rulerView.updateVision(res);
                    bmp.recycle();
                }
            } finally {
                image.close();
            }
        }, workerHandler);
    }

    private Bitmap imageToBitmap(Image image, int width, int height) {
        Image.Plane[] planes = image.getPlanes();
        if (planes.length == 0) return null;

        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * width;

        Bitmap bitmap = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888);
        bitmap.copyPixelsFromBuffer(buffer);
        return Bitmap.createBitmap(bitmap, 0, 0, width, height);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (virtualDisplay != null) virtualDisplay.release();
        if (mediaProjection != null) mediaProjection.stop();
        if (imageReader != null) imageReader.close();
        if (workerThread != null) workerThread.quitSafely();
        if (rulerView != null) windowManager.removeView(rulerView);
        if (quickControlView != null) windowManager.removeView(quickControlView);
    }
}
