package com.sam.ruleroverlay;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

public class RulerOverlayView extends View {

    private static final String PREFS_NAME = "carrom_aim";

    public enum TouchMode {
        AIM,
        CALIBRATE,
        CALIBRATE_POCKETS
    }

    private final float dp = getResources().getDisplayMetrics().density;
    private final SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

    private final PointF striker = new PointF();
    private final PointF target = new PointF();
    private final PointF pocket = new PointF();
    private final PointF boardTL = new PointF();
    private final PointF boardBR = new PointF();
    private final RectF board = new RectF();
    private final List<PointF> pockets = new ArrayList<>();

    private final PointF[] aimHandles = new PointF[]{striker, target, pocket};
    private final PointF[] calHandles = new PointF[]{boardTL, boardBR};

    private boolean boardReady = false;
    private boolean pointsReady = false;

    public boolean showGuideLines = true;
    public boolean showBankShot = true;
    public boolean showBoardFrame = true;
    public boolean autoDrawOnDrag = true;
    public boolean quickTapAim = true;
    public boolean showDragRay = true;
    public boolean showPowerBar = true;

    public int maxBounces = 3;
    public float maxPowerDistance = 420f * dp;
    public float handleRadius = 10f * dp;
    public float contactOffset = 0f;

    private boolean touchEnabled = false;
    private TouchMode touchMode = TouchMode.AIM;

    private PointF active = null;
    private int activePointerId = -1;
    private float grabDx = 0f;
    private float grabDy = 0f;
    private final float touchRadius = 32f * dp;
    private final float strikerSnapRadius = 48f * dp;
    private final float pocketSnapRadius = 36f * dp;

    // بيانات السحب وحساب القوة والارتدادات المتعددة
    private boolean isDraggingStriker = false;
    private float dragOriginX = 0f;
    private float dragOriginY = 0f;
    private float dragCurrentX = 0f;
    private float dragCurrentY = 0f;
    private float dragPowerRatio = 0f;
    private final List<PointF> multiBouncePts = new ArrayList<>();

    private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint aimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint reflectionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pocketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final PointF ghost = new PointF();
    private boolean ghostOk = false;
    private float dirX = 0f;
    private float dirY = 0f;
    private float cutDeg = 0f;
    private int lastDeg = -1;
    private int lastContactInt = -1;
    private String infoText = "";

    private final float[] bankPts = new float[8];
    private final float[] bankLen = new float[4];
    private final boolean[] bankOk = new boolean[4];

    public RulerOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initPaints();
        loadContactOffset();
        maxBounces = prefs.getInt("max_bounces", 3);
    }

    private void initPaints() {
        framePaint.setColor(Color.argb(170, 255, 200, 30));
        framePaint.setStrokeWidth(2f * dp);
        framePaint.setStyle(Paint.Style.STROKE);

        linePaint.setColor(Color.CYAN);
        linePaint.setStrokeWidth(2f * dp);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setPathEffect(new DashPathEffect(new float[]{8f * dp, 6f * dp}, 0f));

        aimPaint.setColor(Color.GREEN);
        aimPaint.setStrokeWidth(2.4f * dp);
        aimPaint.setStyle(Paint.Style.STROKE);

        reflectionPaint.setColor(Color.YELLOW);
        reflectionPaint.setStrokeWidth(2.2f * dp);
        reflectionPaint.setStyle(Paint.Style.STROKE);
        reflectionPaint.setStrokeCap(Paint.Cap.ROUND);

        pocketPaint.setColor(Color.argb(190, 255, 165, 0));
        pocketPaint.setStrokeWidth(2f * dp);
        pocketPaint.setStyle(Paint.Style.STROKE);

        barBgPaint.setColor(Color.argb(150, 0, 0, 0));
        barBgPaint.setStyle(Paint.Style.FILL);

        barFillPaint.setStyle(Paint.Style.FILL);

        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(14f * dp);
        textPaint.setShadowLayer(3f * dp, 0f, 0f, Color.BLACK);
    }

    public int getMaxBounces() {
        return maxBounces;
    }

    public void setMaxBounces(int bounces) {
        this.maxBounces = Math.max(1, Math.min(6, bounces));
        prefs.edit().putInt("max_bounces", this.maxBounces).apply();
        if (isDraggingStriker) {
            computeMultiBounceFromDrag();
        }
        invalidate();
    }

    public void changeBounces(int delta) {
        setMaxBounces(this.maxBounces + delta);
    }

    public void clearDragState() {
        isDraggingStriker = false;
        dragPowerRatio = 0f;
        multiBouncePts.clear();
        invalidate();
    }

    private void loadContactOffset() {
        contactOffset = prefs.getFloat("contact_offset", 0f);
    }

    public void saveContactOffset() {
        prefs.edit().putFloat("contact_offset", contactOffset).apply();
    }

    public void adjustContactOffset(float deltaPx) {
        float current = contact();
        contactOffset = Math.max(8f * dp, current + deltaPx);
        saveContactOffset();
        invalidate();
    }

    public void resetContactOffset() {
        contactOffset = 0f;
        saveContactOffset();
        invalidate();
    }

    public void setTouchEnabled(boolean enabled) {
        this.touchEnabled = enabled;
        if (!enabled) {
            active = null;
            activePointerId = -1;
            isDraggingStriker = false;
            multiBouncePts.clear();
        }
        invalidate();
    }

    public boolean isTouchEnabled() {
        return touchEnabled;
    }

    public void setTouchMode(TouchMode mode) {
        this.touchMode = mode;
        this.active = null;
        this.activePointerId = -1;
        this.isDraggingStriker = false;
        this.multiBouncePts.clear();
        if (mode == TouchMode.CALIBRATE_POCKETS) {
            pockets.clear();
        }
        invalidate();
    }

    public TouchMode getTouchMode() {
        return touchMode;
    }

    public void savePocketsConfig() {
        SharedPreferences.Editor ed = prefs.edit();
        ed.putInt("pocket_count", pockets.size());
        for (int i = 0; i < pockets.size(); i++) {
            ed.putFloat("px_" + i, pockets.get(i).x);
            ed.putFloat("py_" + i, pockets.get(i).y);
        }
        ed.apply();
    }

    private void loadPocketsConfig() {
        int count = prefs.getInt("pocket_count", 0);
        if (count > 0) {
            pockets.clear();
            for (int i = 0; i < count; i++) {
                pockets.add(new PointF(
                        prefs.getFloat("px_" + i, 0f),
                        prefs.getFloat("py_" + i, 0f)
                ));
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;

        if (!boardReady) {
            if (!loadBoard(w, h)) {
                float side = w * 0.87f;
                float cx = w / 2f;
                float cy = h * 0.43f;
                boardTL.set(cx - side / 2f, cy - side / 2f);
                boardBR.set(cx + side / 2f, cy + side / 2f);
            }
            syncBoard();
            loadPocketsConfig();
            boardReady = true;
        }

        if (!pointsReady) {
            float bw = board.width();
            striker.set(board.centerX(), board.bottom - bw * 0.11f);
            target.set(board.centerX(), board.centerY());
            if (!pockets.isEmpty()) {
                pocket.set(pockets.get(0));
            } else {
                pocket.set(board.left + bw * 0.05f, board.top + bw * 0.05f);
            }
            pointsReady = true;
        }
    }

    private void syncBoard() {
        board.set(
                Math.min(boardTL.x, boardBR.x), Math.min(boardTL.y, boardBR.y),
                Math.max(boardTL.x, boardBR.x), Math.max(boardTL.y, boardBR.y)
        );
    }

    public void saveBoard() {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        prefs.edit()
                .putFloat("l", board.left / getWidth())
                .putFloat("t", board.top / getHeight())
                .putFloat("r", board.right / getWidth())
                .putFloat("b", board.bottom / getHeight())
                .apply();
    }

    private boolean loadBoard(int w, int h) {
        if (!prefs.contains("l")) return false;
        boardTL.set(prefs.getFloat("l", 0f) * w, prefs.getFloat("t", 0f) * h);
        boardBR.set(prefs.getFloat("r", 1f) * w, prefs.getFloat("b", 1f) * h);
        return true;
    }

    private float contact() {
        return contactOffset > 0f ? contactOffset : board.width() * 0.049f;
    }

    private float strikerR() {
        return contact() * 0.56f;
    }

    private float pieceR() {
        return contact() - strikerR();
    }

    private float clampVal(float v, float minV, float maxV) {
        return Math.max(minV, Math.min(maxV, v));
    }

    private void selectNearestPocketToTarget() {
        if (pockets.isEmpty()) return;
        PointF bestP = null;
        float bestDist = Float.MAX_VALUE;
        for (PointF p : pockets) {
            float d = (float) Math.hypot(p.x - target.x, p.y - target.y);
            if (d < bestDist) {
                bestDist = d;
                bestP = p;
            }
        }
        if (bestP != null) {
            pocket.set(bestP.x, bestP.y);
        }
    }

    private void computeShot() {
        float vx = pocket.x - target.x;
        float vy = pocket.y - target.y;
        float d = (float) Math.hypot(vx, vy);
        if (d < 1f) {
            ghostOk = false;
            return;
        }
        dirX = vx / d;
        dirY = vy / d;
        float c = contact();
        ghost.set(target.x - dirX * c, target.y - dirY * c);
        ghostOk = true;

        float ix = ghost.x - striker.x;
        float iy = ghost.y - striker.y;
        float il = (float) Math.hypot(ix, iy);
        if (il < 1f) {
            cutDeg = 0f;
        } else {
            float cos = clampVal((ix * dirX + iy * dirY) / il, -1f, 1f);
            cutDeg = (float) Math.toDegrees(Math.acos(cos));
        }
    }

    private void computeMultiBounceFromDrag() {
        multiBouncePts.clear();
        dragPowerRatio = 0f;
        if (!isDraggingStriker || !boardReady) return;

        float dx = dragCurrentX - dragOriginX;
        float dy = dragCurrentY - dragOriginY;
        float dist = (float) Math.hypot(dx, dy);
        if (dist < 4f * dp) return;

        dragPowerRatio = clampVal(dist / maxPowerDistance, 0f, 1f);
        // اتجاه السحب العكسي (سحب للخلف للتصويب للأمام مثل المضرب)
        float aimAngle = (float) Math.atan2(-dy, -dx);

        float inset = strikerR();
        float l = board.left + inset;
        float r = board.right - inset;
        float t = board.top + inset;
        float b = board.bottom - inset;
        if (r <= l || b <= t) return;

        float curX = clampVal(striker.x, l, r);
        float curY = clampVal(striker.y, t, b);
        float curAngle = aimAngle;
        float remPower = Math.max(40f * dp, dragPowerRatio * board.width() * 1.8f);
        int bounces = 0;

        multiBouncePts.add(new PointF(curX, curY));

        while (bounces < maxBounces && remPower > 1f) {
            float vx = (float) Math.cos(curAngle);
            float vy = (float) Math.sin(curAngle);

            float minDist = Float.POSITIVE_INFINITY;
            boolean hitVertical = false;
            float hitX = curX;
            float hitY = curY;

            if (vx > 0.0001f) {
                float dWall = (r - curX) / vx;
                if (dWall > 0.01f && dWall < minDist) {
                    minDist = dWall;
                    hitVertical = true;
                    hitX = r;
                    hitY = curY + vy * dWall;
                }
            } else if (vx < -0.0001f) {
                float dWall = (l - curX) / vx;
                if (dWall > 0.01f && dWall < minDist) {
                    minDist = dWall;
                    hitVertical = true;
                    hitX = l;
                    hitY = curY + vy * dWall;
                }
            }

            if (vy > 0.0001f) {
                float dWall = (b - curY) / vy;
                if (dWall > 0.01f && dWall < minDist) {
                    minDist = dWall;
                    hitVertical = false;
                    hitX = curX + vx * dWall;
                    hitY = b;
                }
            } else if (vy < -0.0001f) {
                float dWall = (t - curY) / vy;
                if (dWall > 0.01f && dWall < minDist) {
                    minDist = dWall;
                    hitVertical = false;
                    hitX = curX + vx * dWall;
                    hitY = t;
                }
            }

            if (minDist == Float.POSITIVE_INFINITY || remPower < minDist) {
                multiBouncePts.add(new PointF(curX + vx * remPower, curY + vy * remPower));
                break;
            }

            hitX = clampVal(hitX, l, r);
            hitY = clampVal(hitY, t, b);
            multiBouncePts.add(new PointF(hitX, hitY));

            if (hitVertical) {
                curAngle = (float) Math.PI - curAngle;
            } else {
                curAngle = -curAngle;
            }

            curX = hitX;
            curY = hitY;
            remPower -= minDist;
            bounces++;
        }
    }

    private int angleColor(float deg) {
        if (deg <= 60f) return Color.GREEN;
        if (deg <= 80f) return Color.rgb(255, 165, 0);
        return Color.RED;
    }

    private int progressColor(float progress) {
        float p = clampVal(progress, 0f, 1f);
        int red = Math.round(255f * p);
        int green = Math.round(255f * (1f - p));
        return Color.rgb(red, green, 40);
    }

    private float distToSegment(float px, float py, float ax, float ay, float bx, float by) {
        float abx = bx - ax;
        float aby = by - ay;
        float len2 = abx * abx + aby * aby;
        if (len2 < 0.001f) return (float) Math.hypot(px - ax, py - ay);
        float t = clampVal(((px - ax) * abx + (py - ay) * aby) / len2, 0f, 1f);
        return (float) Math.hypot(px - (ax + t * abx), py - (ay + t * aby));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!boardReady) return;

        boolean editing = touchEnabled && touchMode != TouchMode.AIM;
        if (editing) canvas.drawColor(Color.argb(28, 0, 0, 0));

        if (editing || showBoardFrame) {
            framePaint.setStrokeWidth((touchEnabled && touchMode == TouchMode.CALIBRATE ? 3f : 1.5f) * dp);
            canvas.drawRect(board, framePaint);
        }

        float pRadius = pieceR() * 1.35f;
        for (PointF p : pockets) {
            canvas.drawCircle(p.x, p.y, pRadius, pocketPaint);
        }

        if (!(touchEnabled && touchMode == TouchMode.CALIBRATE)) {
            computeShot();
            if (ghostOk) {
                if (showGuideLines) drawGuides(canvas);
                if (showBankShot) drawBankShots(canvas);
            }
            if (showDragRay && isDraggingStriker && multiBouncePts.size() >= 2) {
                drawMultiBounceRay(canvas);
            }
            if (showPowerBar && isDraggingStriker) {
                drawPowerIndicator(canvas);
            }
        }

        if (touchEnabled && touchMode == TouchMode.CALIBRATE) {
            drawHandle(canvas, boardTL, Color.WHITE);
            drawHandle(canvas, boardBR, Color.WHITE);
        } else if (touchEnabled && touchMode == TouchMode.AIM) {
            drawHandle(canvas, striker, Color.GREEN);
            drawHandle(canvas, target, Color.RED);
            drawHandle(canvas, pocket, Color.YELLOW);
        } else {
            drawDot(canvas, striker, Color.GREEN);
            drawDot(canvas, target, Color.RED);
            drawDot(canvas, pocket, Color.YELLOW);
        }
    }

    private void drawMultiBounceRay(Canvas canvas) {
        int segCount = multiBouncePts.size() - 1;
        for (int i = 0; i < segCount; i++) {
            PointF a = multiBouncePts.get(i);
            PointF b = multiBouncePts.get(i + 1);
            float ratio = (segCount == 1) ? 0f : (float) i / (float) segCount;
            reflectionPaint.setColor(progressColor(ratio));
            reflectionPaint.setStrokeWidth(2.6f * dp);
            canvas.drawLine(a.x, a.y, b.x, b.y, reflectionPaint);
        }

        for (int i = 1; i < multiBouncePts.size() - 1; i++) {
            PointF bp = multiBouncePts.get(i);
            drawGlowPoint(canvas, bp.x, bp.y, Color.YELLOW, 5.5f * dp);
        }
    }

    private void drawGlowPoint(Canvas canvas, float x, float y, int color, float radius) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        RadialGradient grad = new RadialGradient(
                x, y, radius * 2.2f,
                new int[]{Color.argb(230, r, g, b), Color.argb(90, r, g, b), Color.TRANSPARENT},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        );
        glowPaint.setShader(grad);
        glowPaint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(x, y, radius * 2.2f, glowPaint);
        glowPaint.setShader(null);

        pointPaint.setStyle(Paint.Style.FILL);
        pointPaint.setColor(color);
        canvas.drawCircle(x, y, radius, pointPaint);

        pointPaint.setStyle(Paint.Style.STROKE);
        pointPaint.setStrokeWidth(1.5f * dp);
        pointPaint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, radius, pointPaint);
    }

    private void drawPowerIndicator(Canvas canvas) {
        float barW = 190f * dp;
        float barH = 12f * dp;
        float left = (getWidth() - barW) / 2f;
        float top = Math.max(24f * dp, board.top - 36f * dp);

        canvas.drawRoundRect(left, top, left + barW, top + barH, 6f * dp, 6f * dp, barBgPaint);

        float fillW = barW * dragPowerRatio;
        if (fillW > 1f) {
            LinearGradient barGrad = new LinearGradient(
                    left, top, left + barW, top,
                    new int[]{Color.GREEN, Color.YELLOW, Color.RED},
                    null,
                    Shader.TileMode.CLAMP
            );
            barFillPaint.setShader(barGrad);
            canvas.drawRoundRect(left, top, left + fillW, top + barH, 6f * dp, 6f * dp, barFillPaint);
            barFillPaint.setShader(null);
        }

        framePaint.setStrokeWidth(1.3f * dp);
        canvas.drawRoundRect(left, top, left + barW, top + barH, 6f * dp, 6f * dp, framePaint);

        textPaint.setColor(Color.WHITE);
        int pct = Math.round(dragPowerRatio * 100f);
        canvas.drawText("القوة: " + pct + "% | ارتداد: " + maxBounces, left, top - 6f * dp, textPaint);
    }

    private void drawGuides(Canvas canvas) {
        int col = angleColor(cutDeg);
        float sr = strikerR();
        float pr = pieceR();

        canvas.drawLine(target.x, target.y, pocket.x, pocket.y, linePaint);

        aimPaint.setColor(col);
        canvas.drawLine(striker.x, striker.y, ghost.x, ghost.y, aimPaint);

        pointPaint.setStyle(Paint.Style.STROKE);
        pointPaint.setStrokeWidth(1.5f * dp);
        pointPaint.setColor(col);
        canvas.drawCircle(ghost.x, ghost.y, sr, pointPaint);

        pointPaint.setColor(Color.argb(200, 255, 255, 255));
        canvas.drawCircle(target.x, target.y, pr, pointPaint);

        int deg = (int) cutDeg;
        int cVal = Math.round(contact());
        if (deg != lastDeg || cVal != lastContactInt) {
            lastDeg = deg;
            lastContactInt = cVal;
            infoText = deg + "° | C:" + cVal;
        }
        textPaint.setColor(col);
        canvas.drawText(infoText, ghost.x + sr + 4f * dp, ghost.y - sr, textPaint);
    }

    private void drawBankShots(Canvas canvas) {
        float c = contact();
        float inset = strikerR();
        float l = board.left + inset;
        float r = board.right - inset;
        float t = board.top + inset;
        float b = board.bottom - inset;
        float sx = striker.x;
        float sy = striker.y;
        float gx = ghost.x;
        float gy = ghost.y;

        if (sx <= l || sx >= r || sy <= t || sy >= b) return;
        if (gx <= l || gx >= r || gy <= t || gy >= b) return;

        int best = -1;
        for (int i = 0; i < 4; i++) {
            bankOk[i] = false;
            float bx = 0f;
            float by = 0f;
            switch (i) {
                case 0: {
                    float k = (sx - l) / ((sx - l) + (gx - l));
                    bx = l;
                    by = sy + (gy - sy) * k;
                    break;
                }
                case 1: {
                    float k = (r - sx) / ((r - sx) + (r - gx));
                    bx = r;
                    by = sy + (gy - sy) * k;
                    break;
                }
                case 2: {
                    float k = (sy - t) / ((sy - t) + (gy - t));
                    bx = sx + (gx - sx) * k;
                    by = t;
                    break;
                }
                default: {
                    float k = (b - sy) / ((b - sy) + (b - gy));
                    bx = sx + (gx - sx) * k;
                    by = b;
                    break;
                }
            }

            float ix = gx - bx;
            float iy = gy - by;
            float il = (float) Math.hypot(ix, iy);
            if (il < 1f) continue;
            if ((ix * dirX + iy * dirY) / il < 0.17f) continue;
            if (distToSegment(target.x, target.y, sx, sy, bx, by) < c * 0.98f) continue;

            float len = (float) Math.hypot(bx - sx, by - sy) + il;
            bankOk[i] = true;
            bankPts[2 * i] = bx;
            bankPts[2 * i + 1] = by;
            bankLen[i] = len;
            if (best < 0 || len < bankLen[best]) best = i;
        }
        if (best < 0) return;

        for (int i = 0; i < 4; i++) {
            if (!bankOk[i]) continue;
            float bx = bankPts[2 * i];
            float by = bankPts[2 * i + 1];
            reflectionPaint.setColor(Color.YELLOW);
            reflectionPaint.setStrokeWidth(2f * dp);
            reflectionPaint.setAlpha(i == best ? 255 : 80);
            canvas.drawLine(sx, sy, bx, by, reflectionPaint);
            canvas.drawLine(bx, by, gx, gy, reflectionPaint);
        }
        reflectionPaint.setAlpha(255);
        drawGlowPoint(canvas, bankPts[2 * best], bankPts[2 * best + 1], Color.YELLOW, 4f * dp);
    }

    private void drawHandle(Canvas canvas, PointF p, int color) {
        pointPaint.setStyle(Paint.Style.FILL);
        pointPaint.setColor(Color.argb(140, Color.red(color), Color.green(color), Color.blue(color)));
        canvas.drawCircle(p.x, p.y, handleRadius, pointPaint);

        pointPaint.setStyle(Paint.Style.STROKE);
        pointPaint.setStrokeWidth(1.5f * dp);
        pointPaint.setColor(Color.WHITE);
        canvas.drawCircle(p.x, p.y, handleRadius, pointPaint);
    }

    private void drawDot(Canvas canvas, PointF p, int color) {
        pointPaint.setStyle(Paint.Style.FILL);
        pointPaint.setColor(color);
        canvas.drawCircle(p.x, p.y, handleRadius * 0.3f, pointPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!touchEnabled) return false;

        int action = event.getActionMasked();
        if (touchMode == TouchMode.CALIBRATE_POCKETS && action == MotionEvent.ACTION_DOWN) {
            pockets.add(new PointF(event.getX(), event.getY()));
            savePocketsConfig();
            invalidate();
            return true;
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                float ex = event.getX();
                float ey = event.getY();
                PointF[] handles = (touchMode == TouchMode.CALIBRATE) ? calHandles : aimHandles;
                PointF best = null;
                float bestDist = touchRadius;
                for (PointF p : handles) {
                    float d = (float) Math.hypot(ex - p.x, ey - p.y);
                    if (d <= bestDist) {
                        bestDist = d;
                        best = p;
                    }
                }

                if (best == null && touchMode == TouchMode.AIM) {
                    float dStriker = (float) Math.hypot(ex - striker.x, ey - striker.y);
                    if (autoDrawOnDrag && dStriker <= strikerSnapRadius) {
                        best = striker;
                    }

                    if (best == null && !pockets.isEmpty()) {
                        for (PointF savedP : pockets) {
                            float dpDist = (float) Math.hypot(ex - savedP.x, ey - savedP.y);
                            if (dpDist <= pocketSnapRadius) {
                                pocket.set(savedP.x, savedP.y);
                                best = pocket;
                                break;
                            }
                        }
                    }

                    if (best == null && quickTapAim && board.contains(ex, ey)) {
                        target.set(ex, ey);
                        selectNearestPocketToTarget();
                        best = target;
                    }
                }

                active = best;
                if (best == null) return false;
                activePointerId = event.getPointerId(0);
                grabDx = best.x - ex;
                grabDy = best.y - ey;

                if (touchMode == TouchMode.AIM && best == striker) {
                    isDraggingStriker = true;
                    dragOriginX = ex;
                    dragOriginY = ey;
                    dragCurrentX = ex;
                    dragCurrentY = ey;
                    computeMultiBounceFromDrag();
                }

                invalidate();
                return true;
            }

            case MotionEvent.ACTION_MOVE: {
                PointF p = active;
                if (p == null) return false;
                int idx = event.findPointerIndex(activePointerId);
                if (idx < 0) return false;
                float tx = event.getX(idx);
                float ty = event.getY(idx);
                p.x = clampVal(tx + grabDx, 0f, getWidth());
                p.y = clampVal(ty + grabDy, 0f, getHeight());
                if (touchMode == TouchMode.CALIBRATE) syncBoard();
                if (touchMode == TouchMode.AIM && p == target) {
                    selectNearestPocketToTarget();
                }
                if (touchMode == TouchMode.AIM && p == striker && isDraggingStriker) {
                    dragCurrentX = tx;
                    dragCurrentY = ty;
                    computeMultiBounceFromDrag();
                }
                invalidate();
                return true;
            }

            case MotionEvent.ACTION_POINTER_UP: {
                if (event.getPointerId(event.getActionIndex()) == activePointerId) endDrag();
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean had = active != null;
                endDrag();
                return had;
            }
        }
        return false;
    }

    private void endDrag() {
        if (active != null && touchMode == TouchMode.CALIBRATE) saveBoard();
        active = null;
        activePointerId = -1;
        isDraggingStriker = false;
        dragPowerRatio = 0f;
        multiBouncePts.clear();
        invalidate();
    }
}
