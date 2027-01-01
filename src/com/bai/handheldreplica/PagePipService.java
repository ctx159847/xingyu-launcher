package com.bai.handheldreplica;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 第二页（自由画布页）的画中画悬浮窗。
 * 把自由页上的常驻信息 —— 时间 / 日期 / 收藏应用 —— 做成一块可拖动的浮窗，
 * 在任何应用上层都能看到；点右上角「◉」收成小球，再点一下恢复。
 */
public class PagePipService extends Service {

    static final String PREFS = "handheld_replica_prefs";
    static final String CHANNEL = "xingyu_page_pip";
    static final int NID = 9601;

    public static volatile boolean running = false;

    private SharedPreferences prefs;
    private WindowManager wm;
    private View root;
    private WindowManager.LayoutParams lp;
    private boolean mini = false;
    private float d;
    private HomeSkin skin;
    private int accent;

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView clockView;
    private TextView dateView;
    private Runnable ticker;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        skin = HomeSkin.get(prefs.getInt("gamer_theme", 0));
        accent = skin.primary;
        d = getResources().getDisplayMetrics().density;
        makeChannel();
        try {
            startForeground(NID, buildNotification());
        } catch (Throwable ignore) {
        }
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        mini = prefs.getBoolean("pip_page_min", false);
        rebuild();
        running = true;
        ticker = new Runnable() {
            public void run() {
                if (clockView != null) {
                    String t = timeText();
                    if (!t.contentEquals(clockView.getText())) clockView.setText(t);
                }
                if (dateView != null) {
                    String t = dateText();
                    if (!t.contentEquals(dateView.getText())) dateView.setText(t);
                }
                // 跨过零点会把日期换掉，所以按秒对表，成本可以忽略
                h.postDelayed(this, 1000L);
            }
        };
        h.post(ticker);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (ticker != null) h.removeCallbacks(ticker);
        if (root != null && wm != null) {
            try {
                wm.removeView(root);
            } catch (Throwable ignore) {
            }
        }
        root = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ================= 窗口 =================

    private int dp(float v) {
        return Math.round(v * d);
    }

    private int[] size() {
        if (mini) return new int[]{dp(62), dp(62)};
        int sw = getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(dp(380), Math.max(dp(240), (int) (sw * 0.64f)));
        // 高度交给内容决定，避免固定高度把收藏行和时间截断
        return new int[]{w, WindowManager.LayoutParams.WRAP_CONTENT};
    }

    /** 把窗口夹回屏幕内：切页、转屏、换尺寸之后都要跑一次 */
    private void clampPos() {
        if (lp == null) return;
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int w = lp.width > 0 ? lp.width : dp(380);
        int h = lp.height > 0 ? lp.height : dp(240);
        lp.x = Math.max(0, Math.min(Math.max(0, sw - w), lp.x));
        lp.y = Math.max(0, Math.min(Math.max(0, sh - Math.min(h, sh)), lp.y));
    }

    private void rebuild() {
        if (root != null && wm != null) {
            try {
                wm.removeView(root);
            } catch (Throwable ignore) {
            }
        }
        root = mini ? buildBall() : buildCard();
        int[] s = size();
        if (lp == null) {
            lp = new WindowManager.LayoutParams(s[0], s[1],
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = Math.max(dp(16), prefs.getInt("pip_page_x", dp(40)));
            lp.y = Math.max(dp(30), prefs.getInt("pip_page_y", dp(150)));
        }
        lp.width = s[0];
        lp.height = s[1];
        clampPos();
        boolean fail = false;
        try {
            if (root.getParent() != null && wm != null) wm.removeView(root);
            wm.addView(root, lp);
        } catch (Throwable t) {
            fail = true;
        }
        if (fail) {
            running = false;
            prefs.edit().putBoolean("pip_page_on", false).apply();
            notifyOverlayNeeded();
            stopSelf();
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration cfg) {
        super.onConfigurationChanged(cfg);
        // 转屏后把窗口拉回可见区域，宽高重新按新屏幕算
        if (wm == null || root == null) return;
        int w = Math.min(dp(380), Math.max(dp(240),
                (int) (cfg.screenWidthDp * getResources().getDisplayMetrics().density * 0.64f)));
        lp.width = mini ? dp(62) : w;
        lp.height = mini ? dp(62) : WindowManager.LayoutParams.WRAP_CONTENT;
        clampPos();
        try {
            wm.updateViewLayout(root, lp);
        } catch (Throwable ignore) {
        }
    }

    // ================= 小球 =================

    private View buildBall() {
        clockView = null;
        dateView = null;
        TextView ball = new TextView(this);
        ball.setText("◈");
        ball.setTextSize(21);
        ball.setGravity(Gravity.CENTER);
        ball.setTextColor(0xFF06121B);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(accent);
        bg.setStroke(dp(2), 0xFF04121A);
        ball.setBackground(bg);
        ball.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mini = false;
                prefs.edit().putBoolean("pip_page_min", false).apply();
                rebuild();
            }
        });
        drag(ball, true);
        return ball;
    }

    // ================= 卡片 =================

    private View buildCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(10), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{withAlpha(accent, 0xEE), 0xFF060D14});
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), withAlpha(accent, 0xFF));
        card.setBackground(bg);

        // 顶条
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        TextView title = new TextView(this);
        title.setText("◈ 第二页 · 画中画");
        title.setTextSize(11.5f);
        title.setTextColor(0xFF06121B);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        TextView fold = new TextView(this);
        fold.setText("◉");
        fold.setTextSize(13);
        fold.setTextColor(0xFF06121B);
        fold.setGravity(Gravity.CENTER);
        fold.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable fbg = new GradientDrawable();
        fbg.setShape(GradientDrawable.OVAL);
        fbg.setColor(withAlpha(0xFF000000, 0x33));
        fold.setBackground(fbg);
        fold.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                mini = true;
                prefs.edit().putBoolean("pip_page_min", true).apply();
                rebuild();
            }
        });
        bar.addView(fold);

        drag(bar, false);

        // 时钟 + 日期
        clockView = new TextView(this);
        clockView.setText(timeText());
        clockView.setTextColor(0xFFF4FBFF);
        clockView.setTextSize(30);
        clockView.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(6);
        card.addView(clockView, clp);

        TextView date = new TextView(this);
        date.setText(dateText());
        date.setTextColor(0xFFCDE6F3);
        date.setTextSize(10.5f);
        date.setTypeface(Typeface.MONOSPACE);
        card.addView(date);
        dateView = date;

        // 收藏应用（最多 8 个）
        LinearLayout apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.HORIZONTAL);
        apps.setGravity(Gravity.CENTER_VERTICAL);
        // 固定行高：卡片高度按内容自适应，权重行会被压成 0
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, dp(46));
        alp.topMargin = dp(8);
        card.addView(apps, alp);

        ArrayList<String> pkgs = favPackages();
        if (pkgs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("自由页还没有收藏应用\n在桌面收藏几个，这里就会同步");
            empty.setTextColor(0xFF7E93A2);
            empty.setTextSize(10.5f);
            empty.setLineSpacing(dp(3), 1f);
            apps.addView(empty);
        } else {
            for (int i = 0; i < Math.min(8, pkgs.size()); i++) {
                final String pkg = pkgs.get(i);
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        launch(pkg);
                    }
                });
                ImageView iv = new ImageView(this);
                try {
                    iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
                } catch (Throwable ignore) {
                }
                cell.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
                TextView label = new TextView(this);
                String name = pkg;
                try {
                    name = String.valueOf(getPackageManager()
                            .getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
                } catch (Throwable ignore) {
                }
                label.setText(name.length() > 4 ? name.substring(0, 4) : name);
                label.setTextColor(0xFFB9D2E2);
                label.setTextSize(8.5f);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(1);
                cell.addView(label);
                LinearLayout.LayoutParams clpl = new LinearLayout.LayoutParams(0, -2, 1f);
                apps.addView(cell, clpl);
            }
        }

        TextView hint = new TextView(this);
        hint.setText("长按顶条拖动 · 点 ◉ 收成小球 · 点图标直接开应用");
        hint.setTextColor(withAlpha(0xFF04121A, 0xCC));
        hint.setTextSize(9);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(4);
        card.addView(hint, hlp);

        return card;
    }

    private String timeText() {
        return new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date());
    }

    private String dateText() {
        return new SimpleDateFormat("M 月 d 日 · EEEE", Locale.CHINA).format(new Date());
    }

    private ArrayList<String> favPackages() {
        ArrayList<String> out = new ArrayList<String>();
        try {
            Set<String> favs = prefs.getStringSet("favorites", new HashSet<String>());
            Set<String> sh = prefs.getStringSet("shortcuts", new HashSet<String>());
            for (String s : favs) if (s != null && s.indexOf('/') < 0) out.add(s);
            for (String s : sh) if (s != null && s.indexOf('/') < 0 && !out.contains(s)) out.add(s);
        } catch (Throwable ignore) {
        }
        return out;
    }

    private void launch(String pkg) {
        try {
            Intent it = getPackageManager().getLaunchIntentForPackage(pkg);
            if (it == null) return;
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(it);
        } catch (Throwable ignore) {
        }
    }

    private void drag(View v, final boolean isBall) {
        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;
            long downAt;

            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = lp.x;
                        startY = lp.y;
                        moved = false;
                        downAt = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int nx = startX + (int) (e.getRawX() - downX);
                        int ny = startY + (int) (e.getRawY() - downY);
                        if (Math.abs(e.getRawX() - downX) > dp(6) || Math.abs(e.getRawY() - downY) > dp(6))
                            moved = true;
                        lp.x = nx;
                        lp.y = ny;
                        try {
                            wm.updateViewLayout(root, lp);
                        } catch (Throwable ignore) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        clampPos();
                        try {
                            wm.updateViewLayout(root, lp);
                        } catch (Throwable ignore) {
                        }
                        prefs.edit().putInt("pip_page_x", lp.x).putInt("pip_page_y", lp.y).apply();
                        // 小球：没拖动就当作点击，展开成卡片
                        if (isBall && !moved && System.currentTimeMillis() - downAt < 500) {
                            mini = false;
                            prefs.edit().putBoolean("pip_page_min", false).apply();
                            rebuild();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
    }

    // ================= 通知 / 权限 =================

    private void makeChannel() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL, "星屿第二页画中画",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("第二页自由画布的常驻悬浮窗");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        } catch (Throwable ignore) {
        }
    }

    private Notification buildNotification() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 21, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        int icon = android.R.drawable.ic_menu_info_details;
        try {
            int appIcon = getApplicationInfo().icon;
            if (appIcon != 0) icon = appIcon;
        } catch (Throwable ignore) {
        }
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(icon)
                .setContentTitle("星屿画中画 · 第二页")
                .setContentText("时间 / 日期 / 收藏应用常驻浮窗，点 ◉ 可收成小球")
                .setOngoing(true)
                .setContentIntent(pi)
                .setShowWhen(false);
        try {
            return b.build();
        } catch (Throwable t) {
            return new Notification();
        }
    }

    private void notifyOverlayNeeded() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            makeChannel();
            Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(this, 22, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_menu_info_details)
                    .setContentTitle("画中画需要「悬浮窗」权限")
                    .setContentText("点这里开启「显示在其他应用上层」，回来再开一次")
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(NID + 1, n);
        } catch (Throwable ignore) {
        }
        prefs.edit().putBoolean("pip_page_on", false).apply();
    }

    public static void start(Context c) {
        try {
            Intent it = new Intent(c, PagePipService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) c.startForegroundService(it);
            else c.startService(it);
        } catch (Throwable ignore) {
        }
    }

    public static void stop(Context c) {
        try {
            c.stopService(new Intent(c, PagePipService.class));
        } catch (Throwable ignore) {
        }
    }

    private static int withAlpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }
}
