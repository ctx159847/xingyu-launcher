package com.bai.handheldreplica;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.IBinder;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * 星屿桌面 · 性能浮窗（完全重写）
 *
 * 三档样式：
 *   小号 · FPS 胶囊   —— 极简，只给帧率和一条曲线
 *   中号 · 竞速仪表   —— FPS 大数字 + 曲线 + CPU / GPU / 温度三条细条
 *   大号 · 指挥中心   —— 六块数据卡 + 帧率曲线 + 内存电量功耗
 *
 * 交互：点一下切换样式；按住拖动挪位置；拖到底部中央的关闭区松手即关闭。
 */
public class PerfHudService extends Service {

    static final String CHANNEL = "xingyu_perf_hud";
    static final int NOTIF_ID = 0x10de;
    static final String PREFS = "handheld_replica_prefs";

    private static final String[] STYLE_NAMES = {"小号 · FPS 胶囊", "中号 · 竞速仪表", "大号 · 全量指挥中心"};

    private final Handler main = new Handler();
    private SharedPreferences prefs;
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    /** 收成小图标，点一下还原 */
    private boolean minimized;
    private HudView view;
    private int style = 1;
    private boolean sampling;
    private long lastFpsAt;
    private int framesInSecond;

    /** 真实帧率：跟着 vsync 数帧 */
    private final Choreographer.FrameCallback frameCb = new Choreographer.FrameCallback() {
        public void doFrame(long ns) {
            framesInSecond++;
            long now = SystemClock.uptimeMillis();
            if (now - lastFpsAt >= 1000L) {
                float fps = framesInSecond * 1000f / Math.max(1L, now - lastFpsAt);
                if (view != null) view.setRealFps(fps);
                framesInSecond = 0;
                lastFpsAt = now;
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    private final Runnable tick = new Runnable() {
        public void run() {
            if (!sampling) return;
            try {
                PerfMonitor.Snapshot s = PerfMonitor.sample(PerfHudService.this);
                if (view != null && s != null) view.push(s);
            } catch (Throwable ignore) {
            }
            main.postDelayed(this, 1000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        style = prefs.getInt("perf_hud_style", 1);
        if (style < 0 || style > 2) style = 1;
        minimized = prefs.getBoolean("perf_hud_min", false);

        startForeground(NOTIF_ID, buildNotification());
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        attachView();

        sampling = true;
        lastFpsAt = SystemClock.uptimeMillis();
        Choreographer.getInstance().postFrameCallback(frameCb);
        main.postDelayed(tick, 320L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        sampling = false;
        main.removeCallbacks(tick);
        try {
            Choreographer.getInstance().removeFrameCallback(frameCb);
        } catch (Throwable ignore) {
        }
        if (view != null && wm != null) {
            try {
                wm.removeView(view);
            } catch (Throwable ignore) {
            }
            view = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ================= 通知 =================

    private Notification buildNotification() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 11, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "星屿性能浮窗",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("真实 FPS、帧率曲线与 Root 性能遥测浮窗");
            ch.setShowBadge(false);
            try {
                nm.createNotificationChannel(ch);
            } catch (Throwable ignore) {
            }
        }

        int smallIcon = android.R.drawable.ic_menu_info_details;
        try {
            int appIcon = getApplicationInfo().icon;
            if (appIcon != 0) smallIcon = appIcon;
        } catch (Throwable ignore) {
        }

        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(smallIcon)
                .setContentTitle("星屿性能浮窗 · " + STYLE_NAMES[style])
                .setContentText("点浮窗切换小 / 中 / 大样式；拖动移动，拖到底部关闭")
                .setOngoing(true)
                .setContentIntent(pi)
                .setShowWhen(false);
        try {
            return b.build();
        } catch (Throwable t) {
            return new Notification();
        }
    }

    // ================= 浮窗 =================

    private int[] sizeFor(int st) {
        float d = getResources().getDisplayMetrics().density;
        int w, h;
        if (st == 0) {
            w = (int) (192 * d);
            h = (int) (66 * d);
        } else if (st == 1) {
            w = (int) (302 * d);
            h = (int) (150 * d);
        } else {
            w = (int) (396 * d);
            h = (int) (308 * d);
        }
        return new int[]{w, h};
    }

    private int[] viewSize() {
        if (!minimized) return sizeFor(style);
        float d = getResources().getDisplayMetrics().density;
        int s = (int) (56 * d);
        return new int[]{s, s};
    }

    void setMinimized(boolean m) {
        minimized = m;
        prefs.edit().putBoolean("perf_hud_min", m).apply();
        applyStyle();
        if (view != null) view.invalidate();
    }

    void attachView() {
        view = new HudView(this);
        view.setTheme(HomeSkin.get(prefs.getInt("gamer_theme", 0)));

        int[] wh = viewSize();
        int x = prefs.getInt("perf_hud_x", -1);
        int y = prefs.getInt("perf_hud_y", -1);

        lp = new WindowManager.LayoutParams(
                wh[0], wh[1],
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = x > 0 ? x : 24;
        lp.y = y > 0 ? y : 24;

        try {
            wm.addView(view, lp);
        } catch (Throwable t) {
            notifyOverlayNeeded();
            view = null;
            stopSelf();
        }
    }

    /** 没拿到「显示在其他应用上层」权限时，弹一条可点击的通知引导去授权 */
    private void notifyOverlayNeeded() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL, "星屿性能浮窗",
                    NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);

            Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(this, 13, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            int smallIcon = android.R.drawable.ic_menu_info_details;
            try {
                int appIcon = getApplicationInfo().icon;
                if (appIcon != 0) smallIcon = appIcon;
            } catch (Throwable ignore) {
            }

            Notification n = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(smallIcon)
                    .setContentTitle("性能浮窗需要「悬浮窗」权限")
                    .setContentText("点这里去开启「显示在其他应用上层」，回来再打开一次浮窗")
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(NOTIF_ID + 1, n);
        } catch (Throwable ignore) {
        }
        prefs.edit().putBoolean("perf_hud_enabled", false).apply();
    }

    void applyStyle() {
        if (view == null || lp == null || wm == null) return;
        int[] wh = viewSize();
        lp.width = wh[0];
        lp.height = wh[1];
        try {
            wm.updateViewLayout(view, lp);
        } catch (Throwable ignore) {
        }
        view.invalidate();
    }

    void cycleStyle() {
        style = (style + 1) % 3;
        prefs.edit().putInt("perf_hud_style", style).apply();
        applyStyle();
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(NOTIF_ID, buildNotification());
            } catch (Throwable ignore) {
            }
        }
    }

    void moveBy(float dx, float dy) {
        if (lp == null || view == null || wm == null) return;
        lp.x += (int) dx;
        lp.y += (int) dy;
        try {
            wm.updateViewLayout(view, lp);
        } catch (Throwable ignore) {
        }
    }

    void persistPosition() {
        if (lp == null) return;
        prefs.edit().putInt("perf_hud_x", lp.x).putInt("perf_hud_y", lp.y).apply();
    }

    // ================= HUD 视图 =================

    class HudView extends View {

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Typeface mono = Typeface.create("monospace", Typeface.BOLD);
        private final Typeface sans = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final Deque<Float> hist = new ArrayDeque<Float>();

        private HomeSkin skin = HomeSkin.get(0);
        private PerfMonitor.Snapshot data;
        private float realFps = 60f;

        private float downRawX, downRawY;
        private int startX, startY;
        private long downAt;
        private boolean dragging, moved;
        private boolean nearClose;

        HudView(Context c) {
            super(c);
            t.setTypeface(sans);
        }

        void setTheme(HomeSkin s) {
            skin = s == null ? HomeSkin.get(0) : s;
            invalidate();
        }

        void setRealFps(float f) {
            if (f <= 0.5f || f > 240f) return;
            realFps = realFps * 0.35f + f * 0.65f;
            invalidate();
        }

        void push(PerfMonitor.Snapshot s) {
            data = s;
            float fps = s.fpsMeasured ? s.fps : realFps;
            hist.addLast(fps);
            while (hist.size() > 64) hist.removeFirst();
            invalidate();
        }

        private String gpuText(float v) {
            return v < 0 ? "--" : String.format(Locale.US, "%d%%", (int) v);
        }

        private String tempText(float v) {
            return v <= 0 ? "--" : String.format(Locale.US, "%.0f°C", v);
        }

        private float dp(float v) {
            return v * getResources().getDisplayMetrics().density;
        }

        private float fpsNow() {
            if (data != null && data.fpsMeasured && data.fps > 0) return data.fps;
            return realFps;
        }

        private int fpsColor(float f) {
            if (f >= 56f) return 0xFF4BE38A;
            if (f >= 42f) return skin.primary;
            if (f >= 26f) return 0xFFFFC94B;
            return 0xFFFF5C5C;
        }

        private int tempColor(float cT) {
            if (cT <= 0) return skin.textDim;
            if (cT < 44f) return 0xFF4BE38A;
            if (cT < 58f) return 0xFFFFC94B;
            return 0xFFFF5C5C;
        }

        private int loadColor(float pct) {
            if (pct < 55f) return skin.primary;
            if (pct < 80f) return 0xFFFFC94B;
            return 0xFFFF5C5C;
        }

        // ---------- 触控 ----------

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = ev.getRawX();
                    downRawY = ev.getRawY();
                    startX = lp == null ? 0 : lp.x;
                    startY = lp == null ? 0 : lp.y;
                    downAt = SystemClock.uptimeMillis();
                    dragging = true;
                    moved = false;
                    nearClose = false;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = ev.getRawX() - downRawX;
                    float dy = ev.getRawY() - downRawY;
                    if (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4)) moved = true;
                    if (moved && lp != null) {
                        lp.x = startX + (int) dx;
                        lp.y = startY + (int) dy;
                        try {
                            wm.updateViewLayout(this, lp);
                        } catch (Throwable ignore) {
                        }
                    }
                    int[] screen = screenSize();
                    nearClose = ev.getRawY() > screen[1] * 0.78f
                            && Math.abs(ev.getRawX() - screen[0] / 2f) < screen[0] * 0.22f;
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean closeNow = nearClose;
                    long dur = SystemClock.uptimeMillis() - downAt;
                    dragging = false;
                    nearClose = false;
                    invalidate();
                    float ux = ev.getX(), uy = ev.getY();
                    if (minimized) {
                        if (!moved && dur < 420L) {
                            performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                            setMinimized(false);
                        } else {
                            persistPosition();
                        }
                        return true;
                    }
                    if (closeNow) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                        stopSelf();
                    } else if (!moved && dur < 320L) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        if (collapseRect(getWidth(), getHeight()).contains(ux, uy)) setMinimized(true);
                        else cycleStyle();
                    } else {
                        persistPosition();
                    }
                    return true;
                }
            }
            return super.onTouchEvent(ev);
        }

        private int[] screenSize() {
            try {
                WindowManager w = (WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE);
                android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
                w.getDefaultDisplay().getRealMetrics(dm);
                return new int[]{dm.widthPixels, dm.heightPixels};
            } catch (Throwable t) {
                return new int[]{getWidth(), getHeight()};
            }
        }

        // ---------- 绘制 ----------

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 2 || h <= 2) return;
            if (minimized) {
                drawMini(c, w, h);
                return;
            }

            drawShell(c, w, h);
            if (style == 0) drawSmall(c, w, h);
            else if (style == 1) drawMedium(c, w, h);
            else drawLarge(c, w, h);
            drawCornerTag(c, w, h);
            drawCollapseBtn(c, w, h);
            if (nearClose || dragging) drawCloseZone(c);
        }

        private RectF collapseRect(float w, float h) {
            float s = dp(18);
            return new RectF(w - s - dp(7), h / 2f - s / 2f, w - dp(7), h / 2f + s / 2f);
        }

        private void drawCollapseBtn(Canvas c, float w, float h) {
            RectF r = collapseRect(w, h);
            chamfer(r.left, r.top, r.right, r.bottom, dp(4));
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(withAlpha(skin.primary, 0x33));
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1f));
            p.setColor(withAlpha(skin.primary, 0x99));
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(skin.primary, 0xEE));
            c.drawRect(r.left + dp(4), r.centerY() - dp(1), r.right - dp(4), r.centerY() + dp(1), p);
        }

        /** 收起来的样子：一颗会跳 FPS 的圆角图标 */
        private void drawMini(Canvas c, float w, float h) {
            float fps = fpsNow();
            int col = fpsColor(fps);
            float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f - dp(1.5f);

            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(0xC80A1018);
            c.drawCircle(cx, cy, r, p);
            p.setShader(new android.graphics.RadialGradient(cx, cy - r * 0.3f, r * 1.6f,
                    withAlpha(col, 0x2E), 0x00000000, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
            p.setShader(null);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.6f));
            p.setColor(withAlpha(col, 0xCC));
            c.drawCircle(cx, cy, r, p);

            // 缺口式进度弧：帧率 / 60
            p.setStrokeWidth(dp(2.2f));
            p.setColor(withAlpha(col, 0xFF));
            rect.set(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f);
            float sweep = Math.max(0f, Math.min(1f, fps / 60f)) * 300f;
            c.drawArc(rect, 120f, sweep, false, p);

            t.setTypeface(mono);
            t.setTextAlign(Paint.Align.CENTER);
            t.setTextSize(r * 0.78f);
            t.setColor(col);
            c.drawText(String.format(Locale.US, "%.0f", fps), cx, cy + r * 0.28f, t);
            t.setTextSize(r * 0.26f);
            t.setColor(withAlpha(skin.textDim, 0xEE));
            c.drawText("FPS", cx, cy + r * 0.66f, t);
            t.setTextAlign(Paint.Align.LEFT);
        }

        private Path chamfer(float l, float tp, float r, float b, float cut) {
            path.reset();
            path.moveTo(l + cut, tp);
            path.lineTo(r - cut, tp);
            path.lineTo(r, tp + cut);
            path.lineTo(r, b - cut);
            path.lineTo(r - cut, b);
            path.lineTo(l + cut, b);
            path.lineTo(l, b - cut);
            path.lineTo(l, tp + cut);
            path.close();
            return path;
        }

        private void drawShell(Canvas c, float w, float h) {
            float cut = Math.min(Math.min(w, h) * 0.16f, dp(20));
            chamfer(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f), cut);

            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(0xCC0A1018);
            c.drawPath(path, p);

            // 顶部一道强调色渐隐
            p.setShader(new LinearGradient(0, 0, w * 0.85f, 0,
                    withAlpha(skin.primary, 0x46), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(dp(1), dp(1), w * 0.85f, dp(2.6f), p);
            p.setShader(null);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1f));
            p.setColor(withAlpha(skin.primary, 0x66));
            c.drawPath(path, p);

            p.setStrokeWidth(dp(2f));
            p.setColor(withAlpha(skin.primary, 0xAA));
            c.drawLine(dp(6), dp(1), dp(6) + Math.min(dp(26), w * 0.16f), dp(1), p);
        }

        private void drawCornerTag(Canvas c, float w, float h) {
            String tag = style == 0 ? "S" : style == 1 ? "M" : "L";
            t.setTypeface(mono);
            t.setTextSize(h * (style == 0 ? 0.11f : 0.062f));
            t.setColor(withAlpha(skin.primary, 0x99));
            t.setTextAlign(Paint.Align.RIGHT);
            c.drawText(tag, w - dp(9), dp(3) + t.getTextSize(), t);
            t.setTextAlign(Paint.Align.LEFT);
        }

        private void drawCloseZone(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 2 || h <= 2) return;
            int accent = nearClose ? 0xFFFF5C5C : withAlpha(skin.primary, 0x88);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.6f));
            p.setColor(accent);
            c.drawPath(path, p);

            String hint = nearClose ? "松手关闭浮窗" : "拖动中";
            t.setTypeface(sans);
            t.setTextSize(dp(9));
            t.setColor(withAlpha(accent, 0xFF));
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText(hint, w / 2f, h - dp(5), t);
            t.setTextAlign(Paint.Align.LEFT);
        }

        /** 一条带切角的细进度条 */
        private void bar(Canvas c, float l, float tp, float w, float h, float pct, int color) {
            float cut = Math.min(h * 0.45f, w * 0.03f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x26FFFFFF);
            chamfer(l, tp, l + w, tp + h, cut);
            c.drawPath(path, p);

            float fw = Math.max(0, Math.min(1f, pct / 100f)) * w;
            p.setColor(color);
            if (fw > h * 0.9f) {
                chamfer(l, tp, l + fw, tp + h, cut);
                c.drawPath(path, p);
            } else {
                c.drawRect(l, tp, l + Math.max(fw, dp(2.5f)), tp + h, p);
            }
        }

        private void label(Canvas c, String s, float x, float y, float size, int color, boolean monoFont) {
            t.setTypeface(monoFont ? mono : sans);
            t.setTextSize(size);
            t.setColor(color);
            c.drawText(s, x, y, t);
        }

        private void spark(Canvas c, float l, float tp, float w, float h, int color) {
            if (hist.size() < 2) return;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.4f));
            p.setColor(withAlpha(color, 0xCC));
            int n = hist.size();
            float step = n <= 33 ? w / Math.max(1, n - 1) : w / 63f;
            float min = 0, max = 70f;
            Path sp = new Path();
            int i = 0;
            for (Float v : hist) {
                float val = v == null ? 0 : v;
                float x = l + w - (n - 1 - i) * step;
                float y = tp + h - Math.max(0f, Math.min(1f, (val - min) / (max - min))) * h;
                if (i == 0) sp.moveTo(x, y);
                else sp.lineTo(x, y);
                i++;
            }
            c.drawPath(sp, p);

            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(color, 0x10));
            Path fill = new Path(sp);
            fill.lineTo(l + w, tp + h);
            fill.lineTo(l + w - (n - 1) * step, tp + h);
            fill.close();
            c.drawPath(fill, p);
        }

        // 小号：FPS 胶囊
        private void drawSmall(Canvas c, float w, float h) {
            float fps = fpsNow();
            int col = fpsColor(fps);
            String num = String.format(Locale.US, "%.0f", fps);

            t.setTypeface(mono);
            t.setTextSize(h * 0.36f);
            t.setColor(col);
            float nx = dp(11);
            c.drawText(num, nx, h * 0.60f, t);
            float nw = t.measureText(num);

            t.setTypeface(sans);
            t.setTextSize(h * 0.16f);
            t.setColor(skin.textDim);
            float fx = nx + nw + dp(6);
            c.drawText("FPS", fx, h * 0.60f, t);
            float fw = t.measureText("FPS");

            float sparkL = fx + fw + dp(10);
            spark(c, sparkL, dp(8), Math.max(dp(18), w - sparkL - dp(10)), h * 0.40f, col);

            float cpu = data == null ? 0 : data.cpuUsagePct;
            float tmp = data == null ? 0 : data.cpuTempC;
            String line = String.format(Locale.US, "CPU %.0f%%  ·  %s  ·  %d%%",
                    cpu, tempText(tmp), data == null ? 0 : data.batteryPct);
            t.setTypeface(sans);
            t.setTextSize(h * 0.145f);
            t.setColor(withAlpha(skin.textDim, 0xFF));
            c.drawText(line, dp(11), h - dp(7), t);
        }
        // 中号：竞速仪表
        private void drawMedium(Canvas c, float w, float h) {
            float fps = fpsNow();
            int col = fpsColor(fps);

            label(c, "竞速仪表", dp(12), dp(11) + dp(9), dp(9), skin.primary, false);
            label(c, "PERF · M", dp(12), dp(11) + dp(19), dp(6.5f), withAlpha(skin.textDim, 0xAA), true);

            label(c, String.format(Locale.US, "%.0f", fps), dp(13), dp(62), dp(30), col, true);
            label(c, "FPS", dp(13) + dp(52), dp(62), dp(9), skin.textDim, false);

            spark(c, dp(126), dp(30), w - dp(126) - dp(14), dp(40), col);

            float cpu = data == null ? 0 : data.cpuUsagePct;
            float gpuB = data == null ? 0 : data.gpuBusyPct;
            float tmp = data == null ? 0 : data.cpuTempC;

            float rowY = dp(80);
            float rowH = dp(6);
            float leftL = dp(12);
            float barL = dp(58);
            float barW = w - barL - dp(64);

            label(c, "CPU", leftL, rowY + rowH, dp(8), skin.textDim, true);
            bar(c, barL, rowY, barW, rowH, cpu, loadColor(cpu));
            label(c, String.format(Locale.US, "%.0f%%", cpu), barL + barW + dp(6), rowY + rowH, dp(8), skin.textMain, true);

            rowY += dp(18);
            label(c, "GPU", leftL, rowY + rowH, dp(8), skin.textDim, true);
            bar(c, barL, rowY, barW, rowH, Math.max(0f, gpuB), loadColor(gpuB));
            label(c, gpuText(gpuB), barL + barW + dp(6), rowY + rowH, dp(8), skin.textMain, true);

            rowY += dp(18);
            label(c, "TEMP", leftL, rowY + rowH, dp(8), skin.textDim, true);
            bar(c, barL, rowY, barW, rowH, Math.max(0f, Math.min(100f, tmp / 90f * 100f)), tempColor(tmp));
            label(c, tempText(tmp), barL + barW + dp(6), rowY + rowH, dp(8), skin.textMain, true);

            int memPct = data == null ? 0 : (int) data.memUsedPct;
            String foot = String.format(Locale.US, "MEM %d/%dMB  ·  BAT %d%%  ·  %s",
                    data == null ? 0 : data.memUsedMb, data == null ? 0 : data.memTotalMb,
                    data == null ? 0 : data.batteryPct,
                    data != null && data.plugged ? "充电中" : "放电中");
            label(c, foot, dp(12), h - dp(9), dp(7.5f), withAlpha(skin.textDim, 0xEE), false);
        }

        // 大号：指挥中心
        private void drawLarge(Canvas c, float w, float h) {
            float fps = fpsNow();
            int col = fpsColor(fps);

            label(c, "全量指挥中心", dp(14), dp(13) + dp(10), dp(10), skin.primary, false);
            label(c, "COMMAND CENTER · L", dp(14), dp(13) + dp(21), dp(6.5f), withAlpha(skin.textDim, 0xAA), true);

            float pad = dp(12), gap = dp(8);
            float cw = (w - pad * 2 - gap) / 2f;
            float ch = (h - dp(42) - gap * 2 - dp(9)) / 3f;
            float top = dp(40);

            // 卡1 FPS + 曲线
            float x0 = pad, y0 = top;
            card(c, x0, y0, cw, ch);
            label(c, "帧率", x0 + dp(10), y0 + dp(17), dp(7.5f), skin.textDim, false);
            label(c, String.format(Locale.US, "%.0f", fps), x0 + dp(10), y0 + ch - dp(13), dp(20), col, true);
            label(c, "FPS", x0 + dp(10) + dp(40), y0 + ch - dp(13), dp(7f), skin.textDim, false);
            spark(c, x0 + cw * 0.46f, y0 + dp(14), cw * 0.46f, ch - dp(36), col);

            // 卡2 CPU
            float x1 = pad + cw + gap;
            float cpu = data == null ? 0 : data.cpuUsagePct;
            card(c, x1, y0, cw, ch);
            label(c, "CPU 负载", x1 + dp(10), y0 + dp(17), dp(7.5f), skin.textDim, false);
            label(c, String.format(Locale.US, "%.0f%%", cpu), x1 + dp(10), y0 + ch - dp(13), dp(20), loadColor(cpu), true);
            bar(c, x1 + dp(10), y0 + ch - dp(8), cw - dp(20), dp(4), cpu, loadColor(cpu));

            // 卡3 GPU
            float y1 = top + ch + gap;
            float gpuB = data == null ? 0 : data.gpuBusyPct;
            card(c, pad, y1, cw, ch);
            label(c, "GPU 负载", pad + dp(10), y1 + dp(17), dp(7.5f), skin.textDim, false);
            label(c, gpuText(gpuB), pad + dp(10), y1 + ch - dp(13), dp(20), loadColor(gpuB), true);
            bar(c, pad + dp(10), y1 + ch - dp(8), cw - dp(20), dp(4), Math.max(0f, gpuB), loadColor(gpuB));

            // 卡4 温度
            float tmpC = data == null ? 0 : data.cpuTempC;
            float tmpG = data == null ? 0 : data.gpuTempC;
            card(c, x1, y1, cw, ch);
            label(c, "温度", x1 + dp(10), y1 + dp(17), dp(7.5f), skin.textDim, false);
            label(c, tempText(tmpC), x1 + dp(10), y1 + ch - dp(13), dp(20), tempColor(tmpC), true);
            label(c, "GPU " + tempText(tmpG), x1 + cw - dp(58), y1 + dp(17), dp(7f), tempColor(tmpG), true);
            bar(c, x1 + dp(10), y1 + ch - dp(8), cw - dp(20), dp(4), Math.max(0f, Math.min(100f, tmpC / 90f * 100f)), tempColor(tmpC));

            // 卡5 内存
            float y2 = y1 + ch + gap;
            int memPct = data == null ? 0 : (int) data.memUsedPct;
            card(c, pad, y2, cw, ch);
            label(c, "内存", pad + dp(10), y2 + dp(17), dp(7.5f), skin.textDim, false);
            label(c, String.format(Locale.US, "%d%%", memPct), pad + dp(10), y2 + ch - dp(13), dp(20), loadColor(memPct), true);
            bar(c, pad + dp(46), y2 + ch - dp(12), cw - dp(58), dp(4), memPct, loadColor(memPct));

            // 卡6 电量 / 功耗
            int bat = data == null ? 0 : data.batteryPct;
            float watt = data == null ? 0 : (data.plugged ? data.chargePowerW : data.consumptionW);
            card(c, x1, y2, cw, ch);
            label(c, "电量 / 功耗", x1 + dp(10), y2 + dp(17), dp(7.5f), skin.textDim, false);
            label(c, String.format(Locale.US, "%d%%", bat), x1 + dp(10), y2 + ch - dp(13), dp(20),
                    bat <= 15 ? 0xFFFF5C5C : skin.textMain, true);
            label(c, String.format(Locale.US, "%.1fW", watt), x1 + cw - dp(54), y2 + ch - dp(13), dp(8f), skin.secondary, true);
        }

        private void card(Canvas c, float l, float tp, float w, float h) {
            chamfer(l, tp, l + w, tp + h, Math.min(h, w) * 0.12f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xB416202B);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1f));
            p.setColor(withAlpha(skin.panelEdge, 0xCC));
            c.drawPath(path, p);
        }
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}












