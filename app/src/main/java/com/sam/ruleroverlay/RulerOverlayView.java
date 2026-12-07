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
        AIM_AND_STRIKER,
        CALIBRATE_BOARD,
        CALIBRATE_POCKETS
    }

    private Paint boardPaint, pocketPaint, strikerPaint, aimLinePaint, ballPathPaint, bouncePaint, contactPaint, ringPaint;
    private RectF boardRect = new RectF();
    private final List<PointF> pockets = new ArrayList<>();

    private PointF strikerPos = new PointF();
    private float aimAngleRad = (float) (-Math.PI / 2.0); // للأعلى افتراضياً
    private float strikerRadius = 28f;
    private float ballRadius = 22f;
    private int maxBounces = 2;

    private boolean touchEnabled = false;
    private TouchMode touchMode = TouchMode.AIM_AND_STRIKER;
    private int boardCornerStage = 0;
    private boolean draggingStriker = false;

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

        aimLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        aimLinePaint.setColor(Color.parseColor("#F2FFFFFF"));
        aimLinePaint.setStyle(Paint.Style.STROKE);
        aimLinePaint.setStrokeWidth(3.5f);

        ballPathPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ballPathPaint.setColor(Color.parseColor("#F2FF5252"));
        ballPathPaint.setStyle(Paint.Style.STROKE);
        ballPathPaint.setStrokeWidth(3.5f);

        bouncePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bouncePaint.setColor(Color.parseColor("#F2FFEA00"));
        bouncePaint.setStyle(Paint.Style.STROKE);
        bouncePaint.setStrokeWidth(3f);

        ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringPaint.setColor(Color.parseColor("#E6FFFFFF"));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(3f);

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
        ballRadius = Math.max(14f, bw * 0.028f);
        strikerRadius = Math.max(18f, bw * 0.036f);
    }

    private void setDefaultPockets() {
        pockets.clear();
        pockets.add(new PointF(boardRect.left + ballRadius, boardRect.top + ballRadius));
        pockets.add(new PointF(boardRect.right - ballRadius, boardRect.top + ballRadius));
        pockets.add(new PointF(boardRect.left + ballRadius, boardRect.bottom - ballRadius));
        pockets.add(new PointF(boardRect.right - ballRadius, boardRect.bottom - ballRadius));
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
        this.draggingStriker = false;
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
        }
        invalidate();
    }

    public TouchMode getTouchMode() {
        return touchMode;
    }

    private static class WallHit {
        float x, y, t, nx, ny;
    }

    private WallHit raycastBoard(float ox, float oy, float dx, float dy, float r) {
        WallHit hit = new WallHit();
        hit.t = Float.POSITIVE_INFINITY;

        if (dx < 0) {
            float t = (boardRect.left + r - ox) / dx;
            if (t > 0.01f && t < hit.t) { hit.t = t; hit.nx = 1f; hit.ny = 0f; }
        }
        if (dx > 0) {
            float t = (boardRect.right - r - ox) / dx;
            if (t > 0.01f && t < hit.t) { hit.t = t; hit.nx = -1f; hit.ny = 0f; }
        }
        if (dy < 0) {
            float t = (boardRect.top + r - oy) / dy;
            if (t > 0.01f && t < hit.t) { hit.t = t; hit.nx = 0f; hit.ny = 1f; }
        }
        if (dy > 0) {
            float t = (boardRect.bottom - r - oy) / dy;
            if (t > 0.01f && t < hit.t) { hit.t = t; hit.nx = 0f; hit.ny = -1f; }
        }

        if (Float.isInfinite(hit.t)) hit.t = 800f;
        hit.x = ox + dx * hit.t;
        hit.y = oy + dy * hit.t;
        return hit;
    }

    private void drawBallTrajectoryWithBounces(Canvas canvas, float startX, float startY, float dirX, float dirY) {
        float cx = startX;
        float cy = startY;
        float cdx = dirX;
        float cdy = dirY;

        for (int i = 0; i <= maxBounces; i++) {
            WallHit wh = raycastBoard(cx, cy, cdx, cdy, ballRadius);
            canvas.drawLine(cx, cy, wh.x, wh.y, i == 0 ? ballPathPaint : bouncePaint);
            canvas.drawCircle(wh.x, wh.y, 6.5f, ringPaint);

            float dot = cdx * wh.nx + cdy * wh.ny;
            cdx = cdx - 2f * dot * wh.nx;
            cdy = cdy - 2f * dot * wh.ny;
            cx = wh.x;
            cy = wh.y;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (boardRect.isEmpty()) return;

        canvas.drawRect(boardRect, boardPaint);

        float pocketR = ballRadius * 1.35f;
        for (PointF p : pockets) {
            canvas.drawCircle(p.x, p.y, pocketR, pocketPaint);
        }

        // رسم المضرب
        canvas.drawCircle(strikerPos.x, strikerPos.y, strikerRadius, strikerPaint);

        // رسم خط المؤشر من المضرب
        float dx = (float) Math.cos(aimAngleRad);
        float dy = (float) Math.sin(aimAngleRad);
        WallHit strikerHit = raycastBoard(strikerPos.x, strikerPos.y, dx, dy, strikerRadius);
        canvas.drawLine(strikerPos.x, strikerPos.y, strikerHit.x, strikerHit.y, aimLinePaint);
        canvas.drawCircle(strikerHit.x, strikerHit.y, 7f, ringPaint);

        // إذا وجهت المؤشر باتجاه كرة (نقطة تماس على مسار المؤشر)، نرسم مسار الكرة وارتداداتها
        // نحسب نقطة التماس على امتداد المؤشر ونعرض مسار الكرة الناتج عند أي نقطة توجيه
        float contactX = strikerHit.x;
        float contactY = strikerHit.y;
        canvas.drawCircle(contactX, contactY, 7f, contactPaint);

        // اتجاه حركة الكرة المندفعة من نقطة التماس نحو الجدران
        float ballDirX = dx;
        float ballDirY = dy;
        drawBallTrajectoryWithBounces(canvas, contactX, contactY, ballDirX, ballDirY);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!touchEnabled) return false;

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

        // وضع المضرب والمؤشر:
        // ضغطة قريبة من المضرب تحرك المضرب، وضغطة/سحب في أي مكان توجه زاوية المؤشر
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            if (Math.hypot(x - strikerPos.x, y - strikerPos.y) <= strikerRadius * 2.2f) {
                draggingStriker = true;
                strikerPos.set(x, y);
            } else {
                draggingStriker = false;
                aimAngleRad = (float) Math.atan2(y - strikerPos.y, x - strikerPos.x);
            }
            invalidate();
            return true;
        } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
            if (draggingStriker) {
                strikerPos.set(x, y);
            } else {
                aimAngleRad = (float) Math.atan2(y - strikerPos.y, x - strikerPos.x);
            }
            invalidate();
            return true;
        } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            draggingStriker = false;
            return true;
        }

        return false;
    }
}
