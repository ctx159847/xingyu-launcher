package com.bai.handheldreplica;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 星屿桌面 · 电竞风主界面（完全重写）
 *
 * 设计取向：给游戏佬看的「战术终端」——切角面板、霓虹切角按钮、六边形图标底座、
 * 皮肤氛围层（星轨 / 极光 / 电路 / 熔岩 / 故障）、进场动效与按压反馈。
 *
 * 对外 API 与旧版保持一致，MainActivity 无需改动。
 */
public class HomeView extends View {

    static final String PREFS = "handheld_replica_prefs";

    // ================= 状态 =================
    private final Activity act;
    private SharedPreferences prefs;
    private final Handler handler = new Handler();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface mono = Typeface.create("monospace", Typeface.BOLD);
    private final Typeface sansBold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD);

    private HomeSkin skin = HomeSkin.get(0);
    private int themeIndex;
    private Bitmap wallpaper;       // 当前皮肤底图
    private Bitmap customWall;      // 相册壁纸
    private int rootState;
    private boolean rootOk;

    private String greeting = "玩家已上线，今晚排位不红温！";
    private String note = "";
    private String selectedPkg = "";
    private int meritCount;

    /** 玩家档案：名称 + 头像 */
    private String profileName = "玩家 壹号";
    private Bitmap profileAvatar;

    /** 桌面页：0 = 战术主页，1.. = 自由布局页 */
    private int deskPage;
    private int deskPageCount = 2;
    private static final int SLOT_COUNT = 6;
    private final List<String> pageSlots = new ArrayList<String>();

    /** 自由布局页上的元素（应用快捷方式 / 内置小组件） */
    static class FreeItem {
        String type;   // "a" = 应用快捷方式, "w" = 内置小组件
        String payload;
        float x, y, w, h;  // 设计坐标（1600x900 基准）
    }

    private final List<FreeItem> freeItems = new ArrayList<FreeItem>();
    private FreeItem dragItem;
    private float dragOffX, dragOffY;
    private boolean resizing;
    private float itemDownX, itemDownY;
    private boolean itemMoved;
    private boolean editMode;

    /** 网格样式：0 = 图标格子，1 = 堆叠卡片 */
    private int gridStyle;
    private int cardPos;
    private float cardDrag;
    private float cardAnim;
    private int cardAnimDir;
    private long cardAnimStart;

    private boolean showClock = true, showNote = true, showPerf = true, showAi = true, showMeme = true;

    // ================= 桌面宠物小人 =================
    private boolean petOn = true;
    private float petX = 880, petY = 838;   // 脚下中心点（设计坐标）
    private float petScale = 1f;
    private int petAct;                     // 0 待机 1 招手 2 跳 3 说话 4 左右晃
    private long petActAt;
    private String petLine;
    private long petLineAt;
    private long petNextIdleAt;
    private Bitmap petBmp;
    private int petBmpIdx = -1;
    private boolean petDrag;
    private float petDragOffX, petDragOffY;
    private boolean petMoved;
    private DevInfo petDev;
    private long petDevAt;
    private long petLastBatteryWarn;
    private boolean petPress;               // 按住时的压扁反馈
    private long petPressAt, petReleaseAt;  // 按压起点 / 松手回弹起点
    private long petTapAt;                  // 轻点涟漪起点
    private boolean petMusic = true;        // 音乐跟唱开关
    private String petSongKey = "";
    private String petLyric;                // 当前这句歌词
    private int petLyricIdx = -1;
    private long petLyricAt;
    private final Paint petPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final PetRig petRig = new PetRig();
    private long petTalkPingSeen;

    private final List<AppEntry> allApps = new ArrayList<AppEntry>();
    private final List<AppEntry> gridApps = new ArrayList<AppEntry>();
    private final List<AppEntry> dockApps = new ArrayList<AppEntry>();
    private final List<String> tokens = new ArrayList<String>();
    /** 自定义图标缓存（pkg -> drawable） */
    private final java.util.Map<String, Drawable> iconOverride = new java.util.HashMap<String, Drawable>();

    private int page;
    private static final int PER_PAGE = 8;
    private static final int DOCK_MAX = 5;

    // 触控
    private final List<Hit> hits = new ArrayList<Hit>();
    private float downX, downY;
    private float pressX, pressY;
    private long downAt;
    private int pressIndex = -1;
    private Hit pressedHit;
    private boolean swiping;
    private boolean longFired;
    private String draggingHostedId;
    private boolean deckTouch;
    private float dragAnchorX, dragAnchorY;

    private final Runnable longPress = new Runnable() {
        public void run() {
            if (swiping || pressIndex < 0) return;
            longFired = true;
            Hit h = hits.get(pressIndex);
            if (h.kind == Hit.PET) {
                if (petMoved) {
                    pressIndex = -1;
                    pressedHit = null;
                    return;
                }
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                showPetMenu();
            } else if (h.kind == Hit.APP && h.pkg != null) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                showAppMenu(h.pkg);
            } else if (h.kind == Hit.SLOT_APP) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                showSlotAppMenu(h.arg, h.pkg);
            } else if (h.kind == Hit.SLOT_EMPTY) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                int slot = 0;
                try { slot = Integer.parseInt(h.pkg); } catch (Throwable ignore) {}
                showSlotMenu(slot);
            } else if (h.kind == Hit.FREE_ITEM) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                if (h.pkg != null && h.pkg.startsWith("g:")) {
                    showHostedMenu(h.pkg.substring(2));
                } else if (deskPage > 0) {
                    editMode = true;
                    setHostedWidgetsVisible(false);
                    showFreeMenu(h.arg);
                }
            } else if (h.kind == Hit.FREE_BLANK) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                showAddPanel();
            } else {
                showMenu();
            }
            pressIndex = -1;
            pressedHit = null;
            invalidate();
        }
    };

    // 动画
    private long attachAt;
    private float pageAnim;      // 翻页动画 0..1
    private int pageAnimDir;
    private long pageAnimStart;
    private float cpuLoad, ramUsed;
    private long lastCpuSampleAt;
    private long lastCpuTotal, lastCpuIdle;
    private int batteryPct = 100;
    private float batteryTemp;
    private boolean charging;
    private float powerW;         // 整机瞬时功耗（W，绝对值）
    private float chargeW;        // 充电输入功率（W）
    private float currentA;       // 电池电流（A，负为放电）
    private float voltageV;       // 电池电压（V）
    private boolean powerValid;
    private long lastPowerAt;

    private final Runnable ticker = new Runnable() {
        public void run() {
            invalidate();
            handler.postDelayed(this, 33);
        }
    };

    private final BroadcastReceiver batteryRx = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            batteryPct = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100);
            batteryTemp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) / 10f;
            int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            invalidate();
        }
    };

    public HomeView(Activity activity) {
        super(activity);
        this.act = activity;
        setFocusable(true);
        load();
        attachAt = SystemClock.uptimeMillis();
        try {
            act.registerReceiver(batteryRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (Throwable ignore) {
        }
        // 一次性迁移：早期版本「自动隐藏状态栏与系统栏」默认开着，切到三键模式后
        // 会把导航栏连同三键一起藏掉，表现为「手势也没有、三键也没有」。
        // 现在导航栏已由 SystemBarsV2 保证永不隐藏，这个键只负责状态栏；
        // 1.32.9 曾把它写成 false，这里复位成默认的沉浸状态，视觉回到原样。
        try {
            SharedPreferences sp = act.getSharedPreferences("handheld_replica_prefs", Context.MODE_PRIVATE);
            if (!sp.getBoolean("bars_policy_v3", false)) {
                sp.edit().putBoolean("auto_hide_system_bars", true)
                        .putBoolean("bars_policy_v3", true).apply();
                SystemBarsV2.apply(act.getWindow());
            }
        } catch (Throwable ignore) {
        }
    }

    // ================= 对外 API（与旧版一致） =================

    private final Runnable takeOverTask = new Runnable() {
        public void run() {
            try {
                HomeSwitcher.takeOver(act);
            } catch (Throwable ignore) {
            }
        }
    };

    public void onResumeHome() {
        load();
        attachAt = SystemClock.uptimeMillis();
        invalidate();
        // 每次回到桌面都确认一下默认主屏幕身份（从原桌面点图标进来时靠这里接管）
        try {
            handler.removeCallbacks(takeOverTask);
            handler.postDelayed(takeOverTask, 800);
        } catch (Throwable ignore) {
        }
    }

    public void reloadWorkspace() {
        load();
        invalidate();
    }

    public void setCustomWallpaper(Bitmap bmp) {
        customWall = bmp;
        invalidate();
    }

    public void setRootState(int state) {
        rootState = state;
        rootOk = state != 0;
        invalidate();
    }

    public void toast(String msg) {
        if (TextUtils.isEmpty(msg)) return;
        android.widget.Toast.makeText(act, msg, android.widget.Toast.LENGTH_SHORT).show();
    }

    public List workspaceTokens() {
        return new ArrayList<String>(tokens);
    }

    // 供原生小部件定位（保持接口可用；布局与自绘一致）
    public float hostedWidgetX(String token) {
        RectF r = slotFor(token);
        return r == null ? getWidth() + 4000 : r.left;
    }

    public float hostedWidgetTop(String token) {
        RectF r = slotFor(token);
        return r == null ? getHeight() + 4000 : r.top;
    }

    public float hostedWidgetWidth(String token) {
        RectF r = slotFor(token);
        return r == null ? 1 : r.width();
    }

    public float hostedWidgetHeight(String token) {
        RectF r = slotFor(token);
        return r == null ? 1 : r.height();
    }

    // ================= 数据 =================

    private void load() {
        prefs = act.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        themeIndex = prefs.getInt("gamer_theme", 0);
        skin = HomeSkin.get(themeIndex);
        try {
            greeting = GreetingGen.refreshIfDue(act);
        } catch (Throwable t) {
            greeting = prefs.getString("top_greeting", "玩家已上线，今晚排位不红温！");
        }
        note = prefs.getString("note_text", "先定一个小目标：\n今晚一定早睡\n（才怪，嘿嘿）");
        selectedPkg = prefs.getString("selected_package", "");
        meritCount = prefs.getInt("merit_count", 0);
        showClock = prefs.getBoolean("widget_clock", true);
        showNote = prefs.getBoolean("widget_note", true);
        showPerf = prefs.getBoolean("widget_perf", true);
        showAi = prefs.getBoolean("widget_ai", true);
        showMeme = prefs.getBoolean("widget_meme", true);
        petOn = prefs.getBoolean("pet_on", true);
        petX = prefs.getFloat("pet_x", 880f);
        petY = prefs.getFloat("pet_y", 838f);
        petScale = prefs.getFloat("pet_scale", 1f);
        petMusic = prefs.getBoolean("pet_music", true);
        final long demoStamp = prefs.getLong("pet_demo_at", 0L);
        if (demoStamp > 0 && System.currentTimeMillis() - demoStamp < 8000L && MusicWatcher.lrcL.length == 0) {
            MusicWatcher.testFetch("\u8d77\u98ce\u4e86", "\u4e70\u8fa7\u6912\u4e5f\u7528\u5238");
        }

        profileName = prefs.getString("profile_name", "玩家 壹号");
        deskPageCount = Math.max(1, Math.min(4, prefs.getInt("desk_page_count", 2)));
        deskPage = Math.max(0, Math.min(deskPageCount - 1, prefs.getInt("desk_page", 0)));
        gridStyle = prefs.getInt("grid_style", 0);
        loadProfileAvatar();
        pageSlots.clear();
        for (int i = 0; i < SLOT_COUNT; i++) {
            pageSlots.add(prefs.getString("page_" + deskPage + "_slot" + i, ""));
        }
        loadFreeItems();

        tokens.clear();
        String order = prefs.getString("workspace_order_v2", "w:clock|w:note|w:perf|w:ai|w:meme");
        if (!TextUtils.isEmpty(order)) {
            for (String s : order.split("\\|")) {
                if (!TextUtils.isEmpty(s) && !tokens.contains(s.trim())) tokens.add(s.trim());
            }
        }

        loadWallpaper();
        loadApps();
    }

    private void loadProfileAvatar() {
        try {
            File f = new File(act.getFilesDir(), "profile_avatar.png");
            if (f.exists()) {
                Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (b != null) {
                    profileAvatar = b;
                    return;
                }
            }
        } catch (Throwable ignore) {
        }
        profileAvatar = null;
    }

    // ================= 自由布局页数据 =================

    private static final RectF CANVAS = new RectF(34, 110, 1566, 712);

    private void loadFreeItems() {
        freeItems.clear();
        String s = prefs.getString("page_" + deskPage + "_free", "");
        if (!TextUtils.isEmpty(s)) {
            for (String part : s.split(";")) {
                if (TextUtils.isEmpty(part)) continue;
                String[] f = part.split("\\|", 6);
                if (f.length < 6) continue;
                try {
                    FreeItem it = new FreeItem();
                    it.type = f[0];
                    it.x = Float.parseFloat(f[1]);
                    it.y = Float.parseFloat(f[2]);
                    it.w = Float.parseFloat(f[3]);
                    it.h = Float.parseFloat(f[4]);
                    it.payload = f[5];
                    freeItems.add(it);
                } catch (Throwable ignore) {
                }
            }
        } else {
            migrateSlots();
        }
        ensureHostedPlacement();
    }

    /** 旧版 6 格快捷方式自动搬成自由布局 */
    private void migrateSlots() {
        if (prefs.getBoolean("page_" + deskPage + "_migrated", false)) return;
        boolean any = false;
        for (int i = 0; i < pageSlots.size() && i < SLOT_COUNT; i++) {
            String pkg = pageSlots.get(i);
            if (pkg == null || pkg.length() == 0) continue;
            any = true;
            FreeItem it = new FreeItem();
            it.type = "a";
            it.payload = pkg;
            it.w = 300;
            it.h = 210;
            it.x = 60 + (i % 3) * 330;
            it.y = 130 + (i / 3) * 240;
            freeItems.add(it);
        }
        prefs.edit().putBoolean("page_" + deskPage + "_migrated", true).apply();
        if (any) saveFreeItems();
    }

    private void saveFreeItems() {
        StringBuilder sb = new StringBuilder();
        for (FreeItem it : freeItems) {
            if (sb.length() > 0) sb.append(';');
            sb.append(it.type).append('|').append(Math.round(it.x)).append('|')
                    .append(Math.round(it.y)).append('|').append(Math.round(it.w)).append('|')
                    .append(Math.round(it.h)).append('|').append(it.payload);
        }
        prefs.edit().putString("page_" + deskPage + "_free", sb.toString()).apply();
    }

    /** 给每个系统小组件分配所属页与默认位置（首次出现时） */
    private void ensureHostedPlacement() {
        int seq = 0;
        for (String t : tokens) {
            if (!t.startsWith("g:")) continue;
            String id = t.substring(2);
            if (!prefs.contains("gpos_" + id)) {
                float x = 60 + (seq % 2) * 560;
                float y = 130 + (seq / 2) * 320;
                prefs.edit().putString("gpage_" + id, String.valueOf(Math.max(1, deskPage)))
                        .putString("gpos_" + id, Math.round(x) + "," + Math.round(y) + ",480,290").apply();
            }
            seq++;
        }
    }

    private RectF hostedRect(String id) {
        String page = prefs.getString("gpage_" + id, "1");
        int pg = 1;
        try { pg = Integer.parseInt(page); } catch (Throwable ignore) {}
        if (pg != deskPage) return null;
        String pos = prefs.getString("gpos_" + id, "");
        if (TextUtils.isEmpty(pos)) return null;
        String[] f = pos.split(",");
        if (f.length < 4) return null;
        try {
            float x = Float.parseFloat(f[0]), y = Float.parseFloat(f[1]);
            float w = Float.parseFloat(f[2]), h = Float.parseFloat(f[3]);
            return new RectF(X(x), Y(y), X(x + w), Y(y + h));
        } catch (Throwable t) {
            return null;
        }
    }

    private void saveHostedRect(String id, RectF r) {
        float x = r.left / Math.max(1f, sx), y = r.top / Math.max(1f, sy);
        float w = r.width() / Math.max(1f, sx), h = r.height() / Math.max(1f, sy);
        prefs.edit().putString("gpos_" + id, Math.round(x) + "," + Math.round(y) + ","
                + Math.round(w) + "," + Math.round(h)).apply();
    }

    private void loadWallpaper() {
        if (customWall != null && !customWall.isRecycled()) return;
        File f = new File(act.getFilesDir(), "custom_wallpaper.png");
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b != null) {
                customWall = b;
                return;
            }
        }
        String[] names = {"default_wallpaper", "theme_aurora", "theme_gold", "theme_magma", "theme_lumen", "theme_sakura", "theme_deepseek"};
        String res = names[themeIndex < 0 || themeIndex >= names.length ? 0 : themeIndex];
        try {
            int id = getResources().getIdentifier(res, "drawable", act.getPackageName());
            Drawable d = id != 0 ? getResources().getDrawable(id, null) : null;
            wallpaper = d instanceof BitmapDrawable ? ((BitmapDrawable) d).getBitmap() : null;
        } catch (Throwable t) {
            wallpaper = null;
        }
    }

    private void loadApps() {
        allApps.clear();
        iconOverride.clear();
        PackageManager pm = act.getPackageManager();
        Set<String> favs = prefs.getStringSet("favorites", new HashSet<String>());
        Set<String> mids = prefs.getStringSet("shortcuts", new HashSet<String>());

        List<String> pkgs = new ArrayList<String>();
        for (String s : tokens) if (s.startsWith("a:")) pkgs.add(s.substring(2));
        for (String s : favs) if (!pkgs.contains(s)) pkgs.add(s);
        for (String s : mids) if (!pkgs.contains(s)) pkgs.add(s);

        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> rs = pm.queryIntentActivities(main, 0);
        java.util.Map<String, ResolveInfo> map = new java.util.HashMap<String, ResolveInfo>();
        for (ResolveInfo ri : rs) map.put(ri.activityInfo.packageName, ri);

        for (String p : pkgs) {
            ResolveInfo ri = map.get(p);
            if (ri == null) continue;
            AppEntry e = new AppEntry(p, ri.loadLabel(pm).toString(), ri.loadIcon(pm));
            allApps.add(e);
        }
        // 后备：没有任何配置时给出可启动应用
        if (allApps.isEmpty()) {
            Collections.sort(rs, new Comparator<ResolveInfo>() {
                public int compare(ResolveInfo a, ResolveInfo b) {
                    return a.loadLabel(act.getPackageManager()).toString()
                            .compareToIgnoreCase(b.loadLabel(act.getPackageManager()).toString());
                }
            });
            for (int i = 0; i < rs.size() && allApps.size() < 16; i++) {
                ResolveInfo ri = rs.get(i);
                if (ri.activityInfo.packageName.equals(act.getPackageName())) continue;
                allApps.add(new AppEntry(ri.activityInfo.packageName,
                        ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
            }
        }

        dockApps.clear();
        for (int i = 0; i < allApps.size() && dockApps.size() < DOCK_MAX; i++) dockApps.add(allApps.get(i));

        gridApps.clear();
        for (AppEntry e : allApps) if (favs.contains(e.pkg)) gridApps.add(e);
        if (gridApps.isEmpty()) gridApps.addAll(allApps);
        if (selectedPkg == null || selectedPkg.length() == 0) {
            if (!gridApps.isEmpty()) selectedPkg = gridApps.get(0).pkg;
        }
    }

    private AppEntry findApp(String pkg) {
        for (AppEntry e : allApps) if (e.pkg.equals(pkg)) return e;
        return null;
    }

    // ================= 自定义图标 / 名称 =================

    /** 自定义名称优先，其次系统名称 */
    private String labelOf(AppEntry e) {
        if (e == null) return "";
        String v = prefs.getString("label_ov_" + e.pkg, "");
        return (v == null || v.length() == 0) ? e.name : v;
    }

    /** 自定义图标优先，其次系统图标 */
    private Drawable iconOf(AppEntry e) {
        if (e == null) return null;
        Drawable cached = iconOverride.get(e.pkg);
        if (cached != null) return cached;
        String path = prefs.getString("icon_ov_" + e.pkg, "");
        if (path != null && path.length() > 0) {
            try {
                Bitmap bmp = BitmapFactory.decodeFile(path);
                if (bmp != null) {
                    BitmapDrawable bd = new BitmapDrawable(act.getResources(), bmp);
                    iconOverride.put(e.pkg, bd);
                    return bd;
                }
            } catch (Throwable ignore) {
            }
        }
        return e.icon;
    }

    // ================= 尺寸换算（以 1600x900 为设计基准） =================

    private float sx, sy, ss;

    private void metrics() {
        sx = getWidth() / 1600f;
        sy = getHeight() / 900f;
        ss = (sx + sy) / 2f;
    }

    private float X(float v) { return v * sx; }
    private float Y(float v) { return v * sy; }
    private float S(float v) { return v * ss; }

    // 各卡片区域（设计坐标）
    private static final RectF R_AVATAR = new RectF(34, 22, 360, 104);
    private static final RectF R_GREET = new RectF(380, 30, 1160, 96);
    private static final RectF R_CLOCK = new RectF(1180, 16, 1566, 108);
    private static final RectF R_LEFT_A = new RectF(34, 124, 380, 366);   // 便签
    private static final RectF R_LEFT_B = new RectF(34, 382, 380, 560);   // 收藏统计
    private static final RectF R_LEFT_C = new RectF(34, 576, 380, 700);   // 功德木鱼
    private static final RectF R_HERO = new RectF(400, 124, 1140, 322);   // 主推游戏
    private static final RectF R_GRID = new RectF(400, 124, 1140, 714);   // 战术网格（已并入原主推卡区）
    private static final RectF R_STATUS = new RectF(1160, 124, 1566, 452);// 战绩/状态
    private static final RectF R_QUICK = new RectF(1160, 468, 1566, 596);// 快捷战术
    private static final RectF R_AI = new RectF(1160, 612, 1566, 714);   // AI 卡
    private static final RectF R_DOCKBAR = new RectF(34, 730, 1566, 866);
    // 空白页：左侧快捷方式区（3x2），右侧原生小组件区（2x2）
    private static final RectF R_SHORTCUTS = new RectF(34, 124, 1000, 712);
    private static final RectF R_WIDGET_BAY = new RectF(1020, 124, 1566, 712);
    private static final RectF R_PAGE_HEAD = new RectF(34, 24, 900, 96);
    private static final RectF R_PAGE_HOME = new RectF(936, 28, 1116, 92);
    private static final RectF R_PAGE_ADDW = new RectF(1304, 28, 1566, 92);

    private RectF sc(RectF r) {
        return new RectF(X(r.left), Y(r.top), X(r.right), Y(r.bottom));
    }

    private RectF slotFor(String token) {
        if (token == null) return null;
        RectF r = null;
        if ("w:note".equals(token)) r = R_LEFT_A;
        else if ("w:clock".equals(token)) r = R_CLOCK;
        else if ("w:perf".equals(token)) r = R_STATUS;
        else if ("w:ai".equals(token)) r = R_AI;
        else if ("w:meme".equals(token)) r = R_LEFT_C;
        else if (token.startsWith("g:")) {
            // 系统小组件：按所属页 + 自由坐标摆放，不在本页就丢到屏幕外
            return hostedRect(token.substring(2));
        }
        else if (token.startsWith("w:")) r = R_LEFT_B;
        else if (token.startsWith("a:")) r = R_GRID;
        return r == null ? null : sc(r);
    }

    // ================= 绘制 =================

    @Override
    protected void onDraw(Canvas c) {
        metrics();
        hits.clear();
        long now = SystemClock.uptimeMillis();
        float w = getWidth(), h = getHeight();

        drawBackground(c, w, h, now);
        drawCyberGrid(c, w, h, now);
        skin.drawAtmosphere(c, w, h, now);

        // 顶部微微压暗，让 HUD 更清晰
        paint.setShader(new LinearGradient(0, 0, 0, Y(640), 0x8C000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, Y(640), paint);
        paint.setShader(null);

        if (deskPage <= 0) {
            drawAvatar(c, now);
            drawGreeting(c, now);
            drawClock(c, now);
            drawGrid(c, now);
            if (showPerf) drawStatus(c, now);
            drawQuick(c, now);
            if (showAi) drawAiCard(c, now);
            if (showNote) drawNote(c, now);
            drawCollect(c, now);
            if (showMeme) drawMeme(c, now);
        } else {
            drawFreePage(c, now);
        }
        setHostedWidgetsVisible(deskPage > 0 && !editMode);
        drawDock(c, now);
        drawPet(c, now);
        drawPipCard(c, now);
        drawLaunchFx(c, now);

        drawScanline(c, w, h, now);
        drawCornerMarks(c, w, h);
        drawFocusRing(c, now);
        // 只有真需要动的东西才续帧（30fps），静态画面停帧省电
        boolean animating = petOn || launchFxAt > 0 || cardDrag != 0 || meritTapAt > 0
                || pressIndex >= 0 || pipLive;
        if (padHint()) animating = true;
        if (animating) postInvalidateDelayed(40);
        // 静止也留 1 秒心跳：时钟、CPU 与功耗读数靠它刷新
        else postInvalidateDelayed(1000);
    }

    /** 外设热插拔提示：接上/断开时给一句反馈（首次扫描静默，避免一进桌面就弹） */
    private boolean padHintSilentDone;
    private boolean padHint() {
        if (!padHintSilentDone) {
            padHintSilentDone = true;
            InputRig.justChanged = false;
            lastPeriph = InputRig.padOn ? InputRig.padName : (InputRig.kbOn ? InputRig.kbName : "");
            return false;
        }
        if (InputRig.justChanged) {
            InputRig.justChanged = false;
            String cur = InputRig.padOn ? InputRig.padName : (InputRig.kbOn ? InputRig.kbName : "");
            if (!cur.equals(lastPeriph)) {
                lastPeriph = cur;
                if (InputRig.padOn) {
                    if (petOn) petSay("手柄接上了，" + InputRig.padName + "。A 确认，摇杆选。", 2);
                    else toast("手柄已接入 · " + InputRig.padName);
                } else if (InputRig.kbOn) {
                    if (petOn) petSay("键盘接上了，" + InputRig.kbName + "。方向键加回车就能玩。", 1);
                    else toast("键盘已接入 · " + InputRig.kbName);
                } else if (lastPeriph != null) {
                    toast("外设已断开 · 回触屏操控");
                }
            }
            return true;
        }
        return focusIdx >= 0 || (keyFlash.length() > 0
                && SystemClock.uptimeMillis() - keyFlashAt < 900);
    }

    // ================= 桌面宠物小人 =================
    private static final String[] PET_DEMO_LRC = new String[]{
            "\u98ce\u628a\u4e91\u5439\u6210\u4e86\u6d77",
            "\u6211\u628a\u8033\u673a\u6234\u6b6a",
            "\u4f60\u6570\u7740\u62cd\u5b50\u8d70\u8fc7\u6765",
            "\u5c4f\u5e55\u4eae\u5f97\u50cf\u821e\u53f0",
            "\u4eca\u591c\u7684\u661f\u5149\u90fd\u5728\u62cd\u624b",
            "\u5531\u5b8c\u8fd9\u53e5\u5c31\u8d77\u98de",
            "\u8ddf\u7740\u6211\u4e00\u8d77\u6447"
    };

    private static final String[][] PET_IDLE = new String[][]{
            // 星岚：冷静毒舌陪练
            {"队长，手别停。", "参数我盯着，你专心打。", "这一屏挺干净，继续保持。", "电量够，脑子不够就来问我。"},
            // 小柠：元气陪玩
            {"老板老板！今天也要冲冲冲！！", "嘿嘿，我在旁边看着你哦！", "桌面好整齐，好开心！！", "要不要我陪你聊两句呀？"},
            // 金曜：傲娇大小姐
            {"哼，本小姐就在这儿站着。", "桌面乱成这样…算了，我替你记着。", "别磨蹭，正事要紧。", "不许把本小姐拖到角落去。"},
            // 阿焰：热血
            {"兄弟！干就完了！", "站这儿给你压阵，谁敢卡我揍谁！", "累了就歇会儿，别硬扛！", "冲！这波稳的！"},
            // 夜幽：中二
            {"凡人，吾在深渊边缘候着。", "夜色正好…你的屏幕还挺亮。", "别怕，因果我替你盯着。", "唤醒我，总有事要办吧。"},
            // 小柚：软糯小书虫（二次元主题角色）
            {"主人在呀…我、我在记东西。", "桌面好软好香，像棉花糖一样。", "今天也要把喜欢的都记下来哦。", "要我念一句给你听吗？就一句。"},
            // 大肥鱼：DeepSeek 同人鲸鱼娘，摸鱼干饭本命，肚子是软的
            {"（尾鳍一甩）主人，我在摸鱼…啊不是，我在待命。", "肚子是软的！不是肥的，先记住这条。", "白米饭什么时候吃？我先问一下。", "贴吧又刷到新梗了，主人听不听？"}
    };

    private String petName() {
        switch (Math.max(0, Math.min(6, themeIndex))) {
            case 1: return "小柠";
            case 2: return "金曜";
            case 3: return "阿焰";
            case 4: return "夜幽";
            case 5: return "小柚";
            case 6: return "大肥鱼";
            default: return "星岚";
        }
    }

    private Bitmap petBitmap() {
        int idx = Math.max(0, Math.min(6, themeIndex));
        if (petBmp != null && petBmpIdx == idx) return petBmp;
        try {
            int id = act.getResources().getIdentifier("pet_" + idx, "drawable", act.getPackageName());
            if (id == 0) return null;
            petBmp = android.graphics.BitmapFactory.decodeResource(act.getResources(), id);
            petBmpIdx = idx;
        } catch (Throwable t) {
            return null;
        }
        return petBmp;
    }

    private DevInfo dev() {
        long now = SystemClock.uptimeMillis();
        if (petDev == null || now - petDevAt > 60000L) {
            petDev = DevInfo.read(act);
            petDevAt = now;
        }
        return petDev;
    }

    void petSay(String line, int act) {
        if (!petOn || line == null) return;
        petLine = line;
        petLineAt = SystemClock.uptimeMillis();
        petAct = act;
        petActAt = petLineAt;
        invalidate();
    }

    private String petPick(int seed) {
        int i = Math.max(0, Math.min(6, themeIndex));
        String[] pool = PET_IDLE[i];
        int k = Math.abs((int) (SystemClock.uptimeMillis() / 1000L) + seed) % pool.length;
        return pool[k];
    }

    private void drawPet(Canvas c, long now) {
        if (!petOn) return;
        Bitmap bm = petBitmap();
        if (bm == null) return;

        float h = S(172) * petScale;
        float w = h * bm.getWidth() / (float) bm.getHeight();
        float cx = X(petX);
        float by = Y(petY);

        // 音乐跟唱：系统在放歌时进跟唱模式；也可以用「试唱」走本地演示
        long demoAt = prefs.getLong("pet_demo_at", 0L);
        long demoNow = demoAt > 0 ? (System.currentTimeMillis() - demoAt) : -1L;
        boolean demoOn = petMusic && demoNow >= 0 && demoNow < 90000L;
        boolean musicOn = petMusic && ((MusicWatcher.playing && MusicWatcher.title.length() > 0) || demoOn);
        if (musicOn) {
            if (demoOn) {
                if (!"demo".equals(petSongKey)) {
                    petSongKey = "demo";
                    petLyricIdx = -1;
                    petLyric = null;
                    petLine = "\uff08\u8bd5\u5531\uff09\u6b4c\u8bcd\u6211\u4e00\u53e5\u53e5\u5531\u7ed9\u4f60\u542c\u3002";
                    petLineAt = now;
                    petAct = 1;
                    petActAt = now;
                }
                String[] dp = MusicWatcher.lrcL.length > 2 ? MusicWatcher.lrcL : PET_DEMO_LRC;
                int li = MusicWatcher.lrcT.length > 2 ? MusicWatcher.lineIndex(demoNow) : (int) (demoNow / 4200L);
                if (li < 0) li = 0;
                if (li >= 0 && li < dp.length && li != petLyricIdx) {
                    petLyricIdx = li;
                    petLyric = dp[li];
                    petLyricAt = now;
                }
            } else {
                String mk = MusicWatcher.title + "|" + MusicWatcher.artist;
                if (!mk.equals(petSongKey)) {
                    petSongKey = mk;
                    petLyricIdx = -1;
                    petLyric = null;
                    petLine = "\u300a" + MusicWatcher.title + "\u300b\u2026\u8fd9\u4e2a\u6211\u4f1a\u3002";
                    petLineAt = now;
                    petAct = 1;
                    petActAt = now;
                }
                int li = MusicWatcher.lineIndex(MusicWatcher.posNow());
                if (li >= 0 && li != petLyricIdx) {
                    petLyricIdx = li;
                    petLyric = MusicWatcher.lrcL[li];
                    petLyricAt = now;
                }
            }
            petNextIdleAt = now + 8000;
        } else {
            if (petSongKey.length() > 0) {
                petSongKey = "";
                petLyric = null;
                petLyricIdx = -1;
                petLine = "\u4e0d\u5531\u4e86\uff0c\u6b47\u4f1a\u513f\u3002";
                petLineAt = now;
                petAct = 1;
                petActAt = now;
            }
            if (petNextIdleAt == 0) petNextIdleAt = now + 9000;
            long talkPing = prefs.getLong("pet_talk_ping", 0L);
            if (talkPing > petTalkPingSeen) {
                petTalkPingSeen = talkPing;
                petLine = petPick(1);
                petLineAt = now;
                petAct = 1;
                petActAt = now;
            }
            if (now > petNextIdleAt) {
                petNextIdleAt = now + 4600 + (long) (Math.random() * 6400);
                int r = (int) (Math.random() * 8);
                if (r == 0) {
                    petLine = petPick(3);
                    petLineAt = now;
                    petAct = 3;
                } else if (r == 1) {
                    petLine = petPick(0);
                    petLineAt = now;
                    petAct = 1;
                } else if (r == 2) {
                    petAct = 2;
                } else if (r == 3) {
                    petAct = 4;
                } else if (r == 4) {
                    petAct = 5;
                } else if (r == 5) {
                    petAct = 6;
                } else if (r == 6) {
                    petAct = 7;
                } else {
                    petAct = 9;
                }
                petActAt = now;
            }
        }

        // 电量告急主动提醒（每 5 分钟最多一次）
        DevInfo d = dev();
        if (d.batteryPct > 0 && d.batteryPct <= 20 && !d.charging()
                && now - petLastBatteryWarn > 300000L) {
            petLastBatteryWarn = now;
            petLine = "电量只剩 " + d.batteryPct + "% 了，去找根线吧。";
            petLineAt = now;
            petAct = 3;
            petActAt = now;
        }

        // 番茄钟到点：说话提醒（时间点由聊天里的「开个番茄钟」写进 prefs）
        long focusUntil = prefs.getLong("pet_focus_until", 0L);
        if (focusUntil > 0L && System.currentTimeMillis() > focusUntil) {
            prefs.edit().putLong("pet_focus_until", 0L).apply();
            petLine = "25 分钟到。站起来走两步，眼睛看看远处。";
            petLineAt = now;
            petAct = 1;
            petActAt = now;
        }

        // 常驻待机动作：呼吸浮动 + 轻微摇摆 + 重心左右踏脚
        float bob = (float) Math.sin(now / 660.0) * S(4.4f);
        float squash = 1f + 0.028f * (float) Math.sin(now / 660.0);
        float tilt = (float) Math.sin(now / 1650.0) * 3.0f;
        float stepX = (float) Math.sin(now / 520.0) * S(2.6f);
        float dx = stepX, dy = 0;
        float spinX = 1f;
        // 跟唱时再叠一层节拍摇摆
        if (musicOn) {
            float beat = (float) Math.sin(now / 190.0);
            tilt += beat * 6.5f;
            dx += beat * S(5f);
            bob += Math.abs(beat) * S(3f);
            squash += 0.035f * beat;
        }
        float press = 0f, overshoot = 0f;
        if (petPress) {
            press = Math.min(1f, (now - petPressAt) / 110f);
        } else if (petReleaseAt != 0) {
            float q = Math.min(1f, (now - petReleaseAt) / 300f);
            press = 1f - q;
            overshoot = (float) Math.sin(Math.PI * q) * 0.085f * (1f - q * 0.35f);
            if (q >= 1f) petReleaseAt = 0;
        }
        if (petAct == 2) {
            float p = Math.min(1f, (now - petActAt) / 720f);
            dy = -(float) Math.sin(Math.PI * p) * S(44);
            squash = 1f + 0.11f * (float) Math.sin(Math.PI * p);
            if (p >= 1f) petAct = 0;
        } else if (petAct == 1) {
            float p = Math.min(1f, (now - petActAt) / 1100f);
            tilt = (float) Math.sin(p * Math.PI * 5) * 6.5f;
            dy = -(float) Math.sin(p * Math.PI) * S(6);
            if (p >= 1f) petAct = 0;
        } else if (petAct == 4) {
            dx = (float) Math.sin((now - petActAt) / 190.0) * S(11);
            if (now - petActAt > 1700) petAct = 0;
        } else if (petAct == 3) {
            float p = Math.min(1f, (now - petActAt) / 900f);
            dy = -(float) Math.sin(Math.PI * p) * S(5);
            if (p >= 1f) petAct = 0;
        } else if (petAct == 5) {
            float p = Math.min(1f, (now - petActAt) / 950f);
            spinX = 0.18f + Math.abs((float) Math.cos(Math.PI * p)) * 0.82f;
            dy = -(float) Math.sin(Math.PI * p) * S(7);
            if (p >= 1f) petAct = 0;
        } else if (petAct == 6) {
            float p = Math.min(1f, (now - petActAt) / 1500f);
            dx = (float) Math.sin(p * Math.PI * 2) * S(36);
            bob += Math.abs((float) Math.sin(p * Math.PI * 4)) * S(6);
            if (p >= 1f) petAct = 0;
        } else if (petAct == 7) {
            float p = Math.min(1f, (now - petActAt) / 1250f);
            float s2 = (float) Math.sin(Math.PI * p);
            squash = 1f + 0.10f * s2;
            dy = -S(7) * s2;
            if (p >= 1f) petAct = 0;
        } else if (petAct == 8) {
            float p = Math.min(1f, (now - petActAt) / 820f);
            squash = 1f - 0.13f * (float) Math.sin(Math.PI * p);
            if (p >= 1f) petAct = 0;
        } else if (petAct == 9) {
            float p = Math.min(1f, (now - petActAt) / 900f);
            tilt = (float) Math.sin(p * Math.PI * 6) * 13f;
            if (p >= 1f) petAct = 0;
        }

        // 地面阴影
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x66000000);
        c.drawOval(new RectF(cx - w * 0.40f, by - S(7), cx + w * 0.40f, by + S(9)), paint);
        skin.drawGlow(c, cx, by - h * 0.35f, w * 0.9f, skin.primary, 26);

        // 本体用独立不透明画笔，避免共享 paint 的 shader / alpha 把小人染成半透明
        petPaint.setAlpha(255);
        petPaint.setShader(null);
        petPaint.setColorFilter(null);
        petPaint.setStyle(Paint.Style.FILL);

        c.save();
        c.translate(cx + dx, by + bob + dy + press * S(4.5f));
        c.rotate(tilt);
        float sx2 = 1f + 0.085f * press + 0.05f * overshoot;
        float sy2 = squash * (1f - 0.15f * press + overshoot);
        c.scale(sx2 * spinX, sy2);
        // 骨骼：立绘按 6×12 网格做蒙皮变形（呼吸/摇摆/点头/招手/裙摆），每个角色参数不同
        float beat = musicOn ? Math.min(1f, 0.55f + Math.abs((float) Math.sin(now / 220.0)) * 0.45f) : 0f;
        petRig.draw(c, bm, w / 2f, h, petPaint, now,
                Math.max(0, Math.min(6, themeIndex)), petAct, petActAt, press, beat);
        c.restore();

        // 触摸涟漪：脚下扩散双环
        long ripAt = Math.max(petTapAt, petPressAt);
        if (ripAt > 0 && now - ripAt < 780) {
            for (int k = 0; k < 2; k++) {
                float t = (now - ripAt - k * 170f) / 640f;
                if (t < 0 || t > 1) continue;
                float rx = w * 0.26f + w * 0.62f * t;
                float ry = rx * 0.32f;
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(S(2.6f) * (1f - t * 0.55f));
                paint.setColor(HomeSkin.withAlpha(skin.primary, (int) (200 * (1 - t) * (1 - t))));
                c.drawOval(new RectF(cx - rx, by - ry, cx + rx, by + ry), paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }


        float bubbleTop = by - h - S(12);
        // 气讲话泡：跟唱时优先显示当前这一句歌词，并且一直挂着
        String speech = (musicOn && petLyric != null) ? petLyric : petLine;
        boolean holdOn = musicOn && petLyric != null;
        long speechAt = holdOn ? petLyricAt : petLineAt;
        if (speech != null && speech.length() > 0 && (holdOn || now - speechAt < 4600)) {
            long e = now - speechAt;
            int al = holdOn ? 255 : (e < 180 ? (int) (255 * e / 180f) : (e > 4350 ? (int) (255 * (4600 - e) / 250f) : 255));
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(S(15));
            paint.setStyle(Paint.Style.FILL);
            float maxW = S(320);
            float lineH = S(20);
            float padY = S(13);
            java.util.ArrayList<String> rows = new java.util.ArrayList<String>();
            int cur = 0;
            int guard = 0;
            while (cur < speech.length() && guard++ < 4) {
                int fit = textPaint.breakText(speech.substring(cur), true, maxW - S(24), null);
                if (fit <= 0) fit = speech.length() - cur;
                if (rows.size() == 2) fit = speech.length() - cur;
                rows.add(speech.substring(cur, Math.min(speech.length(), cur + fit)));
                cur += fit;
            }
            float tw = 0;
            for (int i = 0; i < rows.size(); i++) tw = Math.max(tw, textPaint.measureText(rows.get(i)));
            float bw = Math.max(S(90), Math.min(maxW, tw + S(32)));
            float bh = padY * 2 + lineH * rows.size();
            float bx = Math.max(S(120), Math.min(S(1480), cx));
            float bTop = by - h - bh - S(14); bubbleTop = bTop;
            RectF bubble = new RectF(bx - bw / 2, bTop, bx + bw / 2, bTop + bh);
            paint.setColor(HomeSkin.withAlpha(skin.primary, al));
            c.drawRoundRect(bubble, S(12), S(12), paint);
            android.graphics.Path tail = new android.graphics.Path();
            tail.moveTo(bx - S(7), bubble.bottom - S(1));
            tail.lineTo(bx + S(7), bubble.bottom - S(1));
            tail.lineTo(bx, bubble.bottom + S(11));
            tail.close();
            c.drawPath(tail, paint);
            textPaint.setColor(HomeSkin.withAlpha(0xFF07131B, al));
            textPaint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < rows.size(); i++) {
                c.drawText(rows.get(i), bx, bubble.top + padY + lineH * (i + 0.82f), textPaint);
            }
            textPaint.setTextAlign(Paint.Align.LEFT);
        }


        // 跟唱时头顶飘音符（画在气泡之上，避免被遮挡）
        if (musicOn) {
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(S(19));
            textPaint.setTextAlign(Paint.Align.CENTER);
            for (int k = 0; k < 3; k++) {
                float t = ((now / 1000f) + k * 0.42f) % 1.0f;
                float fx = cx + (k == 0 ? -S(24) : (k == 1 ? S(24) : S(2))) + (float) Math.sin(now / 620f + k * 2.1f) * S(10);
                float fy = bubbleTop - S(10) - t * S(52);
                int fa = (int) (235 * (1f - t * 0.85f));
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                textPaint.setColor(HomeSkin.withAlpha(0xFFEFE6FF, fa));
                c.drawText(k == 1 ? "\u266b" : "\u266a", fx, fy, textPaint);
            }
            textPaint.setTextAlign(Paint.Align.LEFT);
        }
        hits.add(0, new Hit(new RectF(cx - w / 2, by - h, cx + w / 2, by), Hit.PET, null));
    }

    private void showPetMenu() {
        showListSheet("宠物 " + petName(), new String[]{
                "换个姿势 · 招手", "跳一下", "换到左下角", "换到右下角", "换到屏幕中间",
                petScale > 1.2f ? "缩小一点" : "放大一点", "先藏起来（设置里可开）"
        }, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface dlg, int idx) {
                switch (idx) {
                    case 0:
                        petAct = 1;
                        petActAt = SystemClock.uptimeMillis();
                        petSay(petPick(1), 1);
                        break;
                    case 1:
                        petAct = 2;
                        petActAt = SystemClock.uptimeMillis();
                        break;
                    case 2:
                        petX = 200; petY = 838; break;
                    case 3:
                        petX = 1400; petY = 838; break;
                    case 4:
                        petX = 880; petY = 760; break;
                    case 5:
                        petScale = petScale > 1.2f ? 1f : 1.45f; break;
                    case 6:
                        petOn = false;
                        prefs.edit().putBoolean("pet_on", false).apply();
                        toast("宠物先藏起来了，去「桌面设置」可再打开");
                        break;
                }
                prefs.edit().putFloat("pet_x", petX).putFloat("pet_y", petY)
                        .putFloat("pet_scale", petScale).apply();
                invalidate();
            }
        });
    }

    // 原生小组件层只在自建空白页显示
    private java.lang.reflect.Field hostedField;
    private java.lang.reflect.Method hostedPosMethod;
    private View hostedView;
    private int hostedPosWidth = -1;

    private void setHostedWidgetsVisible(boolean vis) {
        try {
            if (hostedView == null) {
                if (hostedField == null) {
                    hostedField = act.getClass().getDeclaredField("hostedLayer");
                    hostedField.setAccessible(true);
                }
                hostedView = (View) hostedField.get(act);
            }
            if (hostedView == null) return;
            if (!vis) {
                if (hostedView.getVisibility() != View.GONE) hostedView.setVisibility(View.GONE);
                return;
            }
            if (hostedView.getVisibility() != View.VISIBLE) hostedView.setVisibility(View.VISIBLE);
            // 重启后 Activity 首帧宽度为 0，原版 positionHostedWidgets 会把帧判成 GONE+1x1，
            // 这里在布局完成后再触发一次定位，让小组件回到格子里
            int wNow = getWidth();
            if (wNow > 0 && hostedPosWidth != wNow) {
                hostedPosWidth = wNow;
                if (hostedPosMethod == null) {
                    hostedPosMethod = act.getClass().getDeclaredMethod("positionHostedWidgets");
                    hostedPosMethod.setAccessible(true);
                }
                hostedPosMethod.invoke(act);
            }
        } catch (Throwable ignore) {
        }
    }

    private void drawBackground(Canvas c, float w, float h, long now) {
        Bitmap b = customWall != null && !customWall.isRecycled() ? customWall : wallpaper;
        if (b != null && !b.isRecycled()) {
            Rect src = new Rect();
            float bw = b.getWidth(), bh = b.getHeight();
            float scale = Math.max(w / bw, h / bh);
            float dw = bw * scale, dh = bh * scale;
            float dx = (w - dw) / 2f, dy = (h - dh) / 2f;
            c.drawBitmap(b, new Rect(0, 0, (int) bw, (int) bh), new RectF(dx, dy, dx + dw, dy + dh), paint);
            paint.setShader(null);
            paint.setColor(skin.round ? 0x1A000000 : 0x33000000);
            c.drawRect(0, 0, w, h, paint);
            // 皮肤染色
            if (skin.round) {
                paint.setShader(new LinearGradient(0, 0, w, h,
                        HomeSkin.withAlpha(skin.primary, 46), HomeSkin.withAlpha(skin.deepFill, 96), Shader.TileMode.CLAMP));
            } else {
                paint.setShader(new LinearGradient(0, 0, w, h,
                        HomeSkin.withAlpha(skin.secondary, 30), HomeSkin.withAlpha(0xFF000000, 96), Shader.TileMode.CLAMP));
            }
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        } else {
            if (skin.round) {
                paint.setShader(new LinearGradient(0, 0, w * 0.7f, h,
                        skin.deepFill, 0xFF3B1B2E, Shader.TileMode.CLAMP));
            } else {
                paint.setShader(new LinearGradient(0, 0, w, h, skin.deepFill, 0xFF04070C, Shader.TileMode.CLAMP));
            }
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }
        // 底部加强暗场，保证 dock 可读
        paint.setShader(new LinearGradient(0, h - Y(240), 0, h, 0x00000000,
                skin.round ? 0x8C3A1628 : 0xC0000000, Shader.TileMode.CLAMP));
        c.drawRect(0, h - Y(240), w, h, paint);
        paint.setShader(null);
    }

    private void drawScanline(Canvas c, float w, float h, long now) {
        if (skin.round) return;
        float y = (now % 7000L) / 7000f * h;
        paint.setShader(new LinearGradient(0, y - Y(60), 0, y + Y(60),
                0x00000000, HomeSkin.withAlpha(skin.primary, 12), Shader.TileMode.CLAMP));
        c.drawRect(0, y - Y(60), w, y + Y(60), paint);
        paint.setShader(null);
    }

    private void drawCornerMarks(Canvas c, float w, float h) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(2));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 110));
        float m = S(18), len = S(46);
        c.drawLine(m, m, m + len, m, paint);
        c.drawLine(m, m, m, m + len, paint);
        c.drawLine(w - m, m, w - m - len, m, paint);
        c.drawLine(w - m, m, w - m, m + len, paint);
        c.drawLine(m, h - m, m + len, h - m, paint);
        c.drawLine(m, h - m, m, h - m - len, paint);
        c.drawLine(w - m, h - m, w - m - len, h - m, paint);
        c.drawLine(w - m, h - m, w - m, h - m - len, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // ---- 玩家卡 ----
    private void drawAvatar(Canvas c, long now) {
        RectF r = sc(R_AVATAR);
        float cx = r.left + S(42), cy = r.centerY();
        float pulse = 1f + (float) Math.sin(now / 520f) * 0.04f;

        skin.drawGlow(c, cx, cy, S(64) * pulse, skin.primary, 70);
        Path hex = HomeSkin.hexPath(cx, cy, S(38));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x1EFFFFFF);
        c.drawPath(hex, paint);

        // 头像：自定义图片（圆形裁切）或默认玩家徽记
        boolean pic = profileAvatar != null && !profileAvatar.isRecycled();
        if (pic) {
            c.save();
            Path clip = new Path();
            clip.addCircle(cx, cy, S(31), Path.Direction.CW);
            c.clipPath(clip);
            RectF dst = new RectF(cx - S(31), cy - S(31), cx + S(31), cy + S(31));
            float bw = profileAvatar.getWidth(), bh = profileAvatar.getHeight();
            float side = Math.min(bw, bh);
            Rect src = new Rect((int) ((bw - side) / 2), (int) ((bh - side) / 2),
                    (int) ((bw + side) / 2), (int) ((bh + side) / 2));
            c.drawBitmap(profileAvatar, src, dst, paint);
            c.restore();
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(2.2f));
            paint.setColor(HomeSkin.withAlpha(skin.textMain, 210));
            Path chev = new Path();
            chev.moveTo(cx - S(20), cy - S(6));
            chev.lineTo(cx, cy - S(22));
            chev.lineTo(cx + S(20), cy - S(6));
            c.drawPath(chev, paint);
            Path chev2 = new Path();
            chev2.moveTo(cx - S(20), cy + S(8));
            chev2.lineTo(cx, cy - S(8));
            chev2.lineTo(cx + S(20), cy + S(8));
            c.drawPath(chev2, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(HomeSkin.withAlpha(skin.primary, 235));
            c.drawCircle(cx, cy + S(18), S(4.5f), paint);
        }

        // 外圈
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(2));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 220));
        c.drawPath(hex, paint);
        if (pic) {
            paint.setStrokeWidth(S(2.4f));
            paint.setColor(HomeSkin.withAlpha(skin.textMain, 190));
            c.drawCircle(cx, cy, S(31), paint);
        }
        paint.setStyle(Paint.Style.FILL);

        // 昵称 / 段位
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(30));
        textPaint.setColor(skin.textMain);
        c.drawText(profileName, r.left + S(94), r.top + S(40), textPaint);

        textPaint.setTextSize(S(19));
        textPaint.setTypeface(mono);
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 230));
        c.drawText(rootOk ? "ROOT · 已接管" : "GUEST · 未接管", r.left + S(94), r.top + S(68), textPaint);

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(17));
        textPaint.setColor(skin.textDim);
        c.drawText("赛季 · " + skin.name, r.left + S(94), r.top + S(92), textPaint);

        // 头像区可点（改名字 / 换头像）
        RectF tappable = new RectF(r.left, r.top, gearRect().left - S(4), r.bottom);
        hits.add(new Hit(tappable, Hit.PROFILE, null));

        // 右上角齿轮
        RectF gear = gearRect();
        drawGear(c, gear.centerX(), gear.centerY(), S(15));
        hits.add(new Hit(gear, Hit.SETTINGS, null));
    }

    private RectF gearRect() {
        return new RectF(X(R_AVATAR.right) - S(58), Y(R_AVATAR.top) + S(6), X(R_AVATAR.right) - S(10), Y(R_AVATAR.top) + S(54));
    }

    private void drawGear(Canvas c, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(2.4f));
        paint.setColor(HomeSkin.withAlpha(skin.textDim, 220));
        c.drawCircle(cx, cy, r * 0.55f, paint);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            float x1 = cx + (float) Math.cos(a) * r * 0.72f, y1 = cy + (float) Math.sin(a) * r * 0.72f;
            float x2 = cx + (float) Math.cos(a) * r, y2 = cy + (float) Math.sin(a) * r;
            c.drawLine(x1, y1, x2, y2, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    // ---- 问候条 ----
    private void drawGreeting(Canvas c, long now) {
        RectF r = sc(R_GREET);
        skin.drawRibbon(c, r.centerX(), r.centerY(), r.width() * 0.94f, r.height() * 0.66f);
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(30));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(skin.textMain);
        float maxW = r.width() * 0.66f;
        float tx = r.centerX() - S(46);
        if (textPaint.measureText(greeting) > maxW) {
            float t = S(30);
            while (t > S(17) && textPaint.measureText(greeting) > maxW) {
                t -= S(1);
                textPaint.setTextSize(t);
            }
        }
        c.drawText(greeting, tx, r.centerY() + S(10), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        // 两侧装饰点
        paint.setColor(HomeSkin.withAlpha(skin.primary, 180));
        for (int i = 0; i < 3; i++) {
            c.drawCircle(r.left + S(6) - i * S(12), r.centerY(), S(2.4f), paint);
            c.drawCircle(r.right - S(6) + i * S(12), r.centerY(), S(2.4f), paint);
        }

        // 右侧「换一句」按钮：问候语交给角色生成，点一下立刻换
        RectF re = new RectF(r.right - S(94), r.centerY() - S(13), r.right - S(10), r.centerY() + S(13));
        Path rp = HomeSkin.cutCornerRect(re.left, re.top, re.right, re.bottom, S(9));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(HomeSkin.withAlpha(skin.primary, 26));
        c.drawPath(rp, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.1f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 110));
        c.drawPath(rp, paint);
        paint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(12));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 220));
        c.drawText("↻ 换一句", re.centerX(), re.centerY() + S(4), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        hits.add(new Hit(re, Hit.GREET, null));
        hits.add(new Hit(r, Hit.GREET, null));
    }

    /** 手动换一句：优先让角色用 API 写，没配就本地模板 */
    private void refreshGreetingByUser() {
        greeting = GreetingGen.next(act);
        GreetingGen.markManual(act);
        invalidate();
        toast("换个说法：" + greeting);
        if (act.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("greet_by_ai", false)) {
            new Thread(new Runnable() {
                public void run() {
                    final String g = GreetingGen.byAi(act, GreetingGen.personaOf(act));
                    if (g != null && g.length() > 0) {
                        act.runOnUiThread(new Runnable() {
                            public void run() {
                                greeting = g;
                                act.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                        .edit().putString("top_greeting", g).apply();
                                invalidate();
                            }
                        });
                    }
                }
            }).start();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) {
            try {
                String g = GreetingGen.refreshIfDue(act);
                if (g != null && !g.equals(greeting)) {
                    greeting = g;
                    invalidate();
                }
            } catch (Throwable ignore) {
            }
        }
    }

    // ---- 时钟 / 电量 ----
    private void drawClock(Canvas c, long now) {
        RectF r = sc(R_CLOCK);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        String hh = String.format("%02d", cal.get(java.util.Calendar.HOUR_OF_DAY));
        String mm = String.format("%02d", cal.get(java.util.Calendar.MINUTE));
        String wd = weekName(cal.get(java.util.Calendar.DAY_OF_WEEK));

        if (showClock) {
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(54));
            textPaint.setColor(skin.textMain);
            textPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(hh + ":" + mm, r.right - S(96), r.top + S(58), textPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(17));
            textPaint.setColor(skin.textDim);
            c.drawText(wd + " · " + (cal.get(java.util.Calendar.MONTH) + 1) + "月"
                    + cal.get(java.util.Calendar.DAY_OF_MONTH) + "日", r.right - S(96), r.top + S(86), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        } else {
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(26));
            textPaint.setColor(skin.textDim);
            textPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(hh + ":" + mm, r.right - S(96), r.centerY() + S(9), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        float bx = r.right - S(40), by = r.centerY();
        skin.drawRing(c, bx, by, S(26), batteryPct / 100f, charging ? skin.hot : skin.primary, S(5));
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(15));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(skin.textMain);
        c.drawText(batteryPct + "", bx, by + S(5), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(14));
        textPaint.setColor(skin.textDim);
        c.drawText(String.format("%.1f°C", batteryTemp), bx - S(26), by + S(48), textPaint);
    }

    private String weekName(int d) {
        String[] n = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        return n[Math.max(0, Math.min(6, d - 1))];
    }

    // ---- 主推游戏 ----
    private void drawHero(Canvas c, long now) {
        RectF r = sc(R_HERO);
        skin.drawPanel(c, r, S(22), true);
        AppEntry e = findApp(selectedPkg);
        if (e == null && !allApps.isEmpty()) e = allApps.get(0);

        float cx = r.left + S(96), cy = r.centerY();
        if (e != null) {
            skin.drawGlow(c, cx, cy, S(90), skin.primary, 78);
            Path hex = HomeSkin.hexPath(cx, cy, S(70));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(HomeSkin.withAlpha(skin.primary, 40));
            c.drawPath(hex, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(2.5f));
            paint.setColor(HomeSkin.withAlpha(skin.primary, 210));
            c.drawPath(hex, paint);
            paint.setStyle(Paint.Style.FILL);
            if (e.icon != null) {
                e.icon.setBounds((int) (cx - S(44)), (int) (cy - S(44)), (int) (cx + S(44)), (int) (cy + S(44)));
                e.icon.draw(c);
            }
        }

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(15));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 220));
        c.drawText("● 主推作战 · FEATURED", r.left + S(186), r.top + S(48), textPaint);

        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(40));
        textPaint.setColor(skin.textMain);
        String name = e != null ? e.name : "未选择应用";
        if (name.length() > 12) name = name.substring(0, 12) + "…";
        c.drawText(name, r.left + S(186), r.top + S(96), textPaint);

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(17));
        textPaint.setColor(skin.textDim);
        c.drawText("长按图标可切换主推 · 点击右侧启动", r.left + S(186), r.top + S(128), textPaint);

        // 启动按钮
        RectF btn = launchRect();
        drawCutButton(c, btn, "启动 START", true);
        if (e != null) hits.add(new Hit(btn, Hit.LAUNCH, e.pkg));

        // 右侧能量槽
        RectF bar = new RectF(btn.left, r.top + S(150), btn.right, r.top + S(164));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 40));
        c.drawRoundRect(bar, S(7), S(7), paint);
        float prog = Math.min(1f, (prefs.getStringSet("favorites", new HashSet<String>()).size()
                + prefs.getStringSet("shortcuts", new HashSet<String>()).size()) / 12f);
        RectF fillBar = new RectF(bar.left, bar.top, bar.left + bar.width() * Math.max(0.06f, prog), bar.bottom);
        paint.setColor(HomeSkin.withAlpha(skin.secondary, 200));
        c.drawRoundRect(fillBar, S(7), S(7), paint);
        textPaint.setTextSize(S(13));
        textPaint.setColor(HomeSkin.withAlpha(skin.textDim, 230));
        c.drawText("战备等级 " + (int) (prog * 100) + "% · 主推可长按图标更换", bar.left, bar.bottom + S(20), textPaint);
    }

    private RectF launchRect() {
        RectF r = sc(R_HERO);
        return new RectF(r.right - S(238), r.bottom - S(112), r.right - S(30), r.bottom - S(54));
    }

    private void drawCutButton(Canvas c, RectF r, String label, boolean primary) {
        Path p = HomeSkin.cutCornerRect(r.left, r.top, r.right, r.bottom, S(12));
        Paint fill = tmpFill;
        fill.setAlpha(255);
        if (primary) {
            String gk = "cut" + (int) r.left + "_" + (int) r.top + "_" + (int) r.right;
            Shader gs = gradCache.get(gk);
            if (gs == null) {
                gs = new LinearGradient(r.left, r.top, r.right, r.bottom,
                        HomeSkin.withAlpha(skin.primary, 235), HomeSkin.withAlpha(skin.secondary, 235),
                        Shader.TileMode.CLAMP);
                gradCache.put(gk, gs);
            }
            fill.setShader(gs);
        } else {
            fill.setColor(0x1FFFFFFF);
        }
        c.drawPath(p, fill);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.6f));
        paint.setColor(primary ? HomeSkin.withAlpha(0xFFFFFFFF, 200) : HomeSkin.withAlpha(skin.primary, 160));
        c.drawPath(p, paint);
        paint.setStyle(Paint.Style.FILL);

        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(22));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(primary ? 0xFF06121A : skin.textMain);
        c.drawText(label, r.centerX(), r.centerY() + S(8), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    // ---- 战术网格 ----
    private void drawGrid(Canvas c, long now) {
        RectF r = sc(R_GRID);
        if (deckLayout() == 1) {
            drawWidgetDeck(c, now, r);
            return;
        }
        if (gridStyle == 1) {
            drawDeck(c, now, r);
            return;
        }
        int total = gridApps.size();
        int pages = Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;

        // 标题
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(22));
        textPaint.setColor(skin.textMain);
        c.drawText("战术网格", r.left, r.top + S(22), textPaint);
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(15));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 200));
        c.drawText("GRID " + (page + 1) + "/" + pages, r.left + S(112), r.top + S(22), textPaint);
        drawDeckChips(c, r, 0);

        float gx = r.left, gy = r.top + S(36);
        float gw = r.width(), gh = r.height() - S(36) - S(34);
        float gap = S(14);
        float tw = (gw - gap * 3) / 4f;
        float th = (gh - gap) / 2f;

        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            int col = i % 4, row = i / 4;
            RectF tile = new RectF(gx + col * (tw + gap), gy + row * (th + gap),
                    gx + col * (tw + gap) + tw, gy + row * (th + gap) + th);
            if (idx >= total) {
                drawEmptyTile(c, tile, i);
                hits.add(new Hit(tile, Hit.DRAWER, null));
                continue;
            }
            drawAppTile(c, tile, gridApps.get(idx), idx, now);
            hits.add(new Hit(tile, Hit.APP, gridApps.get(idx).pkg));
        }

        // 翻页箭头
        RectF prev = arrowRect(false), next = arrowRect(true);
        drawArrow(c, prev, false, page > 0);
        drawArrow(c, next, true, page < pages - 1);
        if (page > 0) hits.add(new Hit(prev, Hit.PREV, null));
        if (page < pages - 1) hits.add(new Hit(next, Hit.NEXT, null));
    }

    // ================= 卡片样式（堆叠 + 滑动切换） =================

    private final java.util.Map<String, Integer> posterColor = new java.util.HashMap<String, Integer>();

    // 绘制复用：卡片每帧都要重画，别每次都 new Paint / new Path / new Shader
    private final Paint tmpFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tmpPath = new Path();
    private final java.util.Map<String, Shader> gradCache = new java.util.HashMap<String, Shader>();

    /** 卡片渐变按「包名 + 选中态」缓存，卡片位置固定，皮肤换了才需要重建 */
    private Shader cardGradient(String key, boolean selected, RectF t) {
        String k = key + (selected ? "|s" : "|n");
        Shader s = gradCache.get(k);
        if (s == null) {
            // 卡面用主题色打底：同主题下整页卡片一个调子，不再跟着应用图标的黑白走
            s = new LinearGradient(0, t.top, 0, t.bottom,
                    selected ? HomeSkin.withAlpha(skin.primary, 110) : HomeSkin.withAlpha(skin.primary, 46),
                    selected ? HomeSkin.withAlpha(skin.secondary, 56) : HomeSkin.withAlpha(skin.deepFill, 168),
                    Shader.TileMode.CLAMP);
            gradCache.put(k, s);
        }
        return s;
    }

    private final java.util.Map<Integer, Integer> cardTone = new java.util.HashMap<Integer, Integer>();

    private static int mixArgb(int a, int b, float w) {
        float ia = 1f - w;
        int r = (int) (((a >> 16) & 0xFF) * ia + ((b >> 16) & 0xFF) * w);
        int g = (int) (((a >> 8) & 0xFF) * ia + ((b >> 8) & 0xFF) * w);
        int bl = (int) ((a & 0xFF) * ia + (b & 0xFF) * w);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** 卡片基色：主题色打底，只掺三成应用自身主色，保证整页色调统一 */
    private int cardToneOf(AppEntry e) {
        int app = posterColorOf(e);
        Integer key = Integer.valueOf(skin.primary * 31 + app);
        Integer c = cardTone.get(key);
        if (c != null) return c.intValue();
        int t = mixArgb(skin.primary, app, 0.30f);
        cardTone.put(key, Integer.valueOf(t));
        return t;
    }

    private int posterColorOf(AppEntry e) {
        if (e == null) return skin.primary;
        Integer cc = posterColor.get(e.pkg);
        if (cc != null) return cc;
        int col = skin.primary;
        try {
            Drawable d = iconOf(e);
            if (d != null) {
                Bitmap b = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
                Canvas cc2 = new Canvas(b);
                d.setBounds(0, 0, 40, 40);
                d.draw(cc2);
                long rs = 0, gs = 0, bs = 0;
                int n = 0;
                for (int y = 3; y < 40; y += 3) {
                    for (int x = 3; x < 40; x += 3) {
                        int p = b.getPixel(x, y);
                        if (((p >>> 24) & 0xFF) < 60) continue;
                        rs += (p >> 16) & 0xFF;
                        gs += (p >> 8) & 0xFF;
                        bs += p & 0xFF;
                        n++;
                    }
                }
                if (n > 0) {
                    int r0 = lift((int) (rs / n)), g0 = lift((int) (gs / n)), b0 = lift((int) (bs / n));
                    col = 0xFF000000 | (r0 << 16) | (g0 << 8) | b0;
                }
                b.recycle();
            }
        } catch (Throwable ignore) {
        }
        posterColor.put(e.pkg, col);
        return col;
    }

    private int lift(int v) {
        return Math.max(28, Math.min(255, (int) (v * 1.12f) + 26));
    }

    // ================= 布局二：组件台（小组件 + 快捷方式） =================
    private int deckLayout() {
        return prefs.getInt("deck_layout", 0) == 1 ? 1 : 0;
    }

    private boolean deckFlat() {
        return prefs.getInt("deck_flat", 0) == 1;
    }

    static class DeckItem {
        int kind;       // 0 内置组件, 1 快捷方式
        String key;
        String title;
        String sub;

        DeckItem(int kind, String key, String title, String sub) {
            this.kind = kind;
            this.key = key;
            this.title = title;
            this.sub = sub;
        }
    }

    private List<DeckItem> deckItems() {
        List<DeckItem> out = new ArrayList<DeckItem>();
        String[] keys = {"w:clock", "w:note", "w:perf", "w:ai", "w:meme"};
        String[] titles = {"时钟与电量", "今日便签", "性能 HUD", "星屿 AI", "赛博木鱼"};
        String[] subs = {"CLOCK · 组件", "NOTE · 组件", "PERF · 组件", "AI · 组件", "MEME · 组件"};
        boolean[] on = {showClock, showNote, showPerf, showAi, showMeme};
        for (int i = 0; i < keys.length; i++) {
            if (on[i]) out.add(new DeckItem(0, keys[i], titles[i], subs[i]));
        }
        Set<String> sh = prefs.getStringSet("shortcuts", new HashSet<String>());
        for (int i = 0; i < allApps.size(); i++) {
            AppEntry e = allApps.get(i);
            String nm = labelOf(e);
            if (nm.length() > 8) nm = nm.substring(0, 8);
            if (sh.contains(e.pkg)) out.add(new DeckItem(1, e.pkg, nm, "快捷方式"));
        }
        return out;
    }

    private AppEntry appByPkg(String pkg) {
        for (int i = 0; i < allApps.size(); i++) {
            if (allApps.get(i).pkg.equals(pkg)) return allApps.get(i);
        }
        return null;
    }

    private String glyphOf(String key) {
        if ("w:clock".equals(key)) return "◷";
        if ("w:note".equals(key)) return "✎";
        if ("w:perf".equals(key)) return "⚡";
        if ("w:ai".equals(key)) return "✦";
        if ("w:meme".equals(key)) return "◎";
        return "◇";
    }

    private void drawDeckChips(Canvas c, RectF r, int layout) {
        float chH = S(30);
        float y = r.top + S(6);
        float gap = S(7);
        float x = r.right;
        // 平铺 / 堆叠
        if (layout == 1) {
            boolean flat = deckFlat();
            float w = S(88);
            RectF rr = new RectF(x - w, y, x, y + chH);
            drawMiniChip(c, rr, flat ? "▦ 平铺" : "≡ 堆叠", true);
            hits.add(new Hit(rr, Hit.DECK_MODE, null));
            x -= w + gap;
        }
        // 布局二
        float w2 = S(96);
        RectF r2 = new RectF(x - w2, y, x, y + chH);
        drawMiniChip(c, r2, "② 组件台", layout == 1);
        hits.add(new Hit(r2, Hit.DECK_LAYOUT, "1"));
        x -= w2 + gap;
        // 布局一
        float w1 = S(82);
        RectF r1 = new RectF(x - w1, y, x, y + chH);
        drawMiniChip(c, r1, "① 卡组", layout == 0);
        hits.add(new Hit(r1, Hit.DECK_LAYOUT, "0"));
    }

    private void drawMiniChip(Canvas c, RectF r, String text, boolean on) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? HomeSkin.withAlpha(skin.primary, 0x33) : 0x18FFFFFF);
        c.drawRoundRect(r, S(9), S(9), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.2f));
        paint.setColor(on ? HomeSkin.withAlpha(skin.primary, 230) : 0x2EFFFFFF);
        c.drawRoundRect(r, S(9), S(9), paint);
        paint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(13));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(on ? skin.primary : 0xAAE6F1F8);
        c.drawText(text, r.centerX(), r.centerY() + S(5), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawWidgetDeck(Canvas c, long now, RectF r) {
        List<DeckItem> items = deckItems();
        boolean flat = deckFlat();

        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(22));
        textPaint.setColor(skin.textMain);
        c.drawText("组件台", r.left, r.top + S(22), textPaint);
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(15));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 200));
        c.drawText((flat ? "LAUNCHPAD · 平铺 " : "LAUNCHPAD · 堆叠 ")
                        + (items.size() == 0 ? 0 : (flat ? items.size() : cardPos + 1)) + "/" + items.size(),
                r.left + S(88), r.top + S(22), textPaint);
        drawDeckChips(c, r, 1);

        if (items.isEmpty()) {
            drawEmptyTile(c, new RectF(r.left + S(120), r.top + S(60), r.right - S(120), r.bottom - S(20)), 0);
            hits.add(new Hit(new RectF(r.left, r.top + S(44), r.right, r.bottom), Hit.DECK_LAYOUT, "0"));
            return;
        }
        if (flat) {
            drawWidgetGrid(c, items, r);
        } else {
            drawWidgetStack(c, items, r, now);
        }
    }

    private void drawWidgetGrid(Canvas c, List<DeckItem> items, RectF r) {
        float gx = r.left, gy = r.top + S(46);
        float gw = r.width(), gh = r.bottom - gy - S(6);
        float gap = S(14);
        int cols = 3, rows = 2;
        float tw = (gw - gap * (cols - 1)) / cols;
        float th = Math.min(S(158), (gh - gap * (rows - 1)) / rows);
        int cap = cols * rows;
        for (int i = 0; i < Math.min(cap, items.size()); i++) {
            DeckItem it = items.get(i);
            int col = i % cols, row = i / cols;
            RectF cell = new RectF(gx + col * (tw + gap), gy + row * (th + gap),
                    gx + col * (tw + gap) + tw, gy + row * (th + gap) + th);
            skin.drawPanel(c, cell, S(14), false);

            int accent = it.kind == 0 ? skin.primary : cardToneOf(appByPkg(it.key));
            // 左侧图标台
            float ih = th * 0.42f;
            RectF base = new RectF(cell.left + S(14), cell.centerY() - ih / 2,
                    cell.left + S(14) + ih, cell.centerY() + ih / 2);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(HomeSkin.withAlpha(accent, 0x22));
            c.drawRoundRect(base, S(12), S(12), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(1.2f));
            paint.setColor(HomeSkin.withAlpha(accent, 0x66));
            c.drawRoundRect(base, S(12), S(12), paint);
            paint.setStyle(Paint.Style.FILL);

            if (it.kind == 0) {
                textPaint.setTypeface(sansBold);
                textPaint.setTextSize(ih * 0.62f);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(accent);
                c.drawText(glyphOf(it.key), base.centerX(), base.centerY() + ih * 0.22f, textPaint);
                textPaint.setTextAlign(Paint.Align.LEFT);
            } else {
                AppEntry e = appByPkg(it.key);
                Drawable d = e == null ? null : iconOf(e);
                if (d != null) {
                    float ir = ih * 0.34f;
                    d.setBounds((int) (base.centerX() - ir), (int) (base.centerY() - ir),
                            (int) (base.centerX() + ir), (int) (base.centerY() + ir));
                    d.draw(c);
                }
            }

            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(S(17));
            textPaint.setColor(skin.textMain);
            c.drawText(it.title, base.right + S(12), cell.centerY() - S(2), textPaint);
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(11));
            textPaint.setColor(HomeSkin.withAlpha(skin.primary, 190));
            String sub = it.sub;
            if (sub.length() > 16) sub = sub.substring(0, 15) + "…";
            c.drawText(sub, base.right + S(12), cell.centerY() + S(16), textPaint);

            // 行内使用提示（跟在副标题下面，避免贴边）
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(11.5f));
            textPaint.setColor(0x77DCE9F2);
            c.drawText(it.kind == 0 ? "点击使用 ▸" : "点击启动 ▸", base.right + S(12),
                    cell.centerY() + S(34), textPaint);

            hits.add(new Hit(cell, Hit.DECK_ITEM, null, i));
        }
        // 超出部分提示
        if (items.size() > cap) {
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(12));
            textPaint.setColor(HomeSkin.withAlpha(skin.primary, 200));
            textPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText("还有 " + (items.size() - cap) + " 个 · 切堆叠能左右滑", r.right, r.bottom - S(2), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }
    }

    private void drawWidgetStack(Canvas c, List<DeckItem> items, RectF r, long now) {
        int total = items.size();
        if (cardPos >= total) cardPos = total - 1;
        if (cardPos < 0) cardPos = 0;

        float ch = Math.min(r.height() - S(88), S(478));
        float cw = ch * 0.66f;
        float cx = r.centerX(), cy = r.centerY() + S(6);

        float animT = 1f;
        if (cardAnimStart > 0) {
            long ae = now - cardAnimStart;
            animT = Math.min(1f, ae / 240f);
            if (ae > 320) cardAnimStart = 0;
        }
        float slide = cardDrag + cardAnimDir * cw * 0.30f * (1 - animT);

        int saveDeck = c.save();
        c.clipRect(r.left - S(6), r.top, r.right + S(6), r.bottom + S(10));
        int[] order = {1, -1, 0};
        for (int oi = 0; oi < order.length; oi++) {
            int k = order[oi];
            int idx = cardPos + k;
            if (idx < 0 || idx >= total) continue;
            float scale = k == 0 ? 1f : 0.80f;
            float dx = k * cw * 0.66f + slide * (k == 0 ? 1f : (k > 0 ? 0.45f : 0.65f));
            int alpha = k == 0 ? 255 : 120;
            drawWidgetCard(c, items.get(idx), cx + dx, cy, cw * scale, ch * scale, alpha, k);
        }
        c.restoreToCount(saveDeck);

        if (cardPos > 0) {
            RectF prev = arrowRect(false);
            drawArrow(c, prev, false, true);
            hits.add(new Hit(prev, Hit.PREV, null));
        }
        if (cardPos < total - 1) {
            RectF next = arrowRect(true);
            drawArrow(c, next, true, true);
            hits.add(new Hit(next, Hit.NEXT, null));
        }
        RectF front = new RectF(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2);
        deckFrontRect = front;
        if (cardDrag == 0 && cardAnimStart == 0) {
            hits.add(new Hit(front, Hit.DECK_ITEM, null, cardPos));
        }
    }

    private void drawWidgetCard(Canvas c, DeckItem it, float cx, float cy, float cw, float ch,
                                int alpha, int layer) {
        RectF card = new RectF(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2);
        float rad = S(24);
        AppEntry ce = it.kind == 0 ? null : appByPkg(it.key);
        int accent = ce == null ? skin.primary : cardToneOf(ce);

        int save = c.saveLayerAlpha(null, alpha);
        if (layer == 0) {
            paint.setColor(0x66000000);
            c.drawRoundRect(new RectF(card.left + S(6), card.top + S(12), card.right + S(6), card.bottom + S(12)),
                    rad, rad, paint);
        }
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(card.left, card.top, card.right, card.top + ch * 0.66f,
                HomeSkin.withAlpha(accent, 190), 0x0005090F, Shader.TileMode.CLAMP));
        paint.setColor(skin.round ? mixArgb(skin.deepFill, skin.textMain, 0.12f) : 0xF2070B11);
        c.drawRoundRect(card, rad, rad, paint);
        c.drawRoundRect(card, rad, rad, bg);
        bg.setShader(null);

        c.save();
        Path clip = new Path();
        clip.addRoundRect(card, rad, rad, Path.Direction.CW);
        c.clipPath(clip);
        paint.setColor(0x0AFFFFFF);
        for (int i = 0; i < 5; i++) {
            float y = card.top + ch * (0.18f + i * 0.16f);
            c.drawRect(card.left, y, card.right, y + ch * 0.06f, paint);
        }
        skin.drawGlow(c, card.right - cw * 0.18f, card.top + ch * 0.22f, cw * 0.42f, accent, layer == 0 ? 90 : 50);
        c.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(2));
        paint.setColor(layer == 0 ? HomeSkin.withAlpha(skin.primary, 225) : 0x33FFFFFF);
        c.drawRoundRect(card, rad, rad, paint);
        paint.setStyle(Paint.Style.FILL);

        // 中部图标台
        float ih = cw * 0.56f;
        RectF base = new RectF(card.centerX() - ih / 2, card.top + ch * 0.10f,
                card.centerX() + ih / 2, card.top + ch * 0.10f + ih);
        paint.setColor(0x1EFFFFFF);
        c.drawRoundRect(base, S(22), S(22), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.4f));
        paint.setColor(HomeSkin.withAlpha(accent, 0x77));
        c.drawRoundRect(base, S(22), S(22), paint);
        paint.setStyle(Paint.Style.FILL);

        if (it.kind == 0) {
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(ih * 0.52f);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(accent);
            c.drawText(glyphOf(it.key), base.centerX(), base.centerY() + ih * 0.18f, textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        } else {
            AppEntry e = appByPkg(it.key);
            Drawable d = e == null ? null : iconOf(e);
            if (d != null) {
                float ir = ih * 0.32f;
                d.setBounds((int) (base.centerX() - ir), (int) (base.centerY() - ir),
                        (int) (base.centerX() + ir), (int) (base.centerY() + ir));
                d.draw(c);
            }
        }

        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(30) * (cw / S(300)));
        textPaint.setColor(skin.textMain);
        textPaint.setTextAlign(Paint.Align.CENTER);
        String n = it.title;
        if (n.length() > 7) n = n.substring(0, 7) + "…";
        c.drawText(n, card.centerX(), card.top + ch * 0.66f, textPaint);

        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(11));
        textPaint.setColor(HomeSkin.withAlpha(accent, 210));
        String u = it.sub;
        if (u.length() > 22) u = u.substring(0, 21) + "…";
        c.drawText(u, card.centerX(), card.top + ch * 0.66f + S(16) + cw * 0.06f, textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        float by = card.bottom - S(52);
        paint.setColor(HomeSkin.withAlpha(skin.deepFill, 190));
        float bwHalf = cw * 0.32f;
        c.drawRoundRect(new RectF(card.centerX() - bwHalf, by, card.centerX() + bwHalf, by + S(36)), S(14), S(14), paint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(14));
        textPaint.setColor(HomeSkin.withAlpha(skin.textMain, 230));
        if (layer == 0) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(it.kind == 0 ? "点击使用" : "点击启动", card.centerX(), by + S(24), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        paint.setStrokeWidth(S(2.2f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, layer == 0 ? 210 : 90));
        float m = S(10), len = S(18);
        c.drawLine(card.left + m, card.top + m, card.left + m + len, card.top + m, paint);
        c.drawLine(card.left + m, card.top + m, card.left + m, card.top + m + len, paint);
        c.drawLine(card.right - m, card.bottom - m, card.right - m - len, card.bottom - m, paint);
        c.drawLine(card.right - m, card.bottom - m, card.right - m, card.bottom - m - len, paint);

        c.restoreToCount(save);
    }

    private void deckUse(int idx) {
        List<DeckItem> items = deckItems();
        if (idx < 0 || idx >= items.size()) return;
        DeckItem it = items.get(idx);
        if (it.kind == 1) {
            launch(it.key, true);
            return;
        }
        if ("w:note".equals(it.key)) {
            showNoteEditor();
        } else if ("w:ai".equals(it.key)) {
            start("com.bai.handheldreplica.AiChatActivity");
            petSay(petName() + " 在 AI 台等你。", 1);
        } else if ("w:perf".equals(it.key)) {
            start("com.bai.handheldreplica.SettingsActivity");
        } else if ("w:meme".equals(it.key)) {
            meritCount++;
            meritFloat = meritCount;
            meritTapAt = SystemClock.uptimeMillis();
            meritFloatAt = meritTapAt;
            prefs.edit().putInt("merit_count", meritCount).apply();
            playKnock();
            performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            toast("功德 +1 · 共 " + meritCount);
            invalidate();
        } else if ("w:clock".equals(it.key)) {
            DevInfo d = dev();
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA);
            toast(f.format(new java.util.Date()) + " · " + d.batteryPct + "% · "
                    + (d.charging() ? "充电中" : "放电中") + " · 内存 " + d.ramUsedPct() + "%");
        }
    }

    private void drawDeck(Canvas c, long now, RectF r) {
        int total = gridApps.size();
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(22));
        textPaint.setColor(skin.textMain);
        c.drawText(gridStyle == 1 ? "战术卡组" : "战术网格", r.left, r.top + S(22), textPaint);
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(15));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 200));
        c.drawText("CARD " + (total == 0 ? 0 : cardPos + 1) + "/" + total + " · 收藏制 · 左右滑动",
                r.left + S(134), r.top + S(22), textPaint);
        drawDeckChips(c, r, 0);

        if (total == 0) {
            boolean noApps = allApps.isEmpty();
            drawEmptyTile(c, new RectF(r.left + S(120), r.top + S(60), r.right - S(120), r.bottom - S(20)), 0, noApps);
            hits.add(new Hit(r, noApps ? Hit.SETTINGS : Hit.DRAWER, noApps ? "tab1" : null));
            return;
        }
        if (cardPos >= total) cardPos = total - 1;
        if (cardPos < 0) cardPos = 0;

        float ch = Math.min(r.height() - S(88), S(478));
        float cw = ch * 0.66f;
        float cx = r.centerX(), cy = r.centerY() + S(6);

        // 切换动画：新卡从滑动方向滑入
        float animT = 1f;
        if (cardAnimStart > 0) {
            long ae = now - cardAnimStart;
            animT = Math.min(1f, ae / 240f);
            if (ae > 320) cardAnimStart = 0;
        }
        float slide = cardDrag + cardAnimDir * cw * 0.30f * (1 - animT);

        int saveDeck = c.save();
        c.clipRect(r.left - S(6), r.top, r.right + S(6), r.bottom + S(10));
        int[] order = {1, -1, 0};
        for (int oi = 0; oi < order.length; oi++) {
            int k = order[oi];
            int idx = cardPos + k;
            if (idx < 0 || idx >= total) continue;
            float scale = k == 0 ? 1f : 0.80f;
            float dx = k * cw * 0.66f + slide * (k == 0 ? 1f : (k > 0 ? 0.45f : 0.65f));
            int alpha = k == 0 ? 255 : 120;
            drawDeckCard(c, gridApps.get(idx), cx + dx, cy, cw * scale, ch * scale, alpha, k, now);
            if (k != 0 && cardDrag == 0 && cardAnimStart == 0) {
                float hw = cw * scale / 2f, hh = ch * scale / 2f;
                hits.add(new Hit(new RectF(cx + dx - hw, cy - hh, cx + dx + hw, cy + hh),
                        Hit.APP, gridApps.get(idx).pkg));
            }
        }
        c.restoreToCount(saveDeck);

        if (cardPos > 0) {
            RectF prev = arrowRect(false);
            drawArrow(c, prev, false, true);
            hits.add(new Hit(prev, Hit.PREV, null));
        }
        if (cardPos < total - 1) {
            RectF next = arrowRect(true);
            drawArrow(c, next, true, true);
            hits.add(new Hit(next, Hit.NEXT, null));
        }



        RectF front = new RectF(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2);
        deckFrontRect = front;
        if (cardDrag == 0 && cardAnimStart == 0) hits.add(new Hit(front, Hit.APP, gridApps.get(cardPos).pkg));
    }

    private RectF deckFrontRect;

    private void drawDeckCard(Canvas c, AppEntry e, float cx, float cy, float cw, float ch,
                              int alpha, int layer, long now) {
        RectF card = new RectF(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2);
        float rad = S(24);
        int col = cardToneOf(e);

        int save = c.saveLayerAlpha(null, alpha);

        // 卡片阴影
        if (layer == 0) {
            paint.setColor(0x66000000);
            c.drawRoundRect(new RectF(card.left + S(6), card.top + S(12), card.right + S(6), card.bottom + S(12)),
                    rad, rad, paint);
        }

        // 海报底：主题色掺应用主色，跟着皮肤走
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(card.left, card.top, card.right, card.top + ch * 0.66f,
                HomeSkin.withAlpha(col, 190), 0x0005090F, Shader.TileMode.CLAMP));
        paint.setColor(skin.round ? mixArgb(skin.deepFill, skin.textMain, 0.12f) : 0xF2070B11);
        c.drawRoundRect(card, rad, rad, paint);
        c.drawRoundRect(card, rad, rad, bg);
        bg.setShader(null);

        // 海报纹理：斜向光带 + 顶部高光
        c.save();
        Path clip = new Path();
        clip.addRoundRect(card, rad, rad, Path.Direction.CW);
        c.clipPath(clip);
        paint.setShader(new LinearGradient(card.left, card.top, card.right, card.bottom,
                0x1CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(card, paint);
        paint.setShader(null);
        for (int i = 0; i < 5; i++) {
            float y = card.top + ch * (0.18f + i * 0.16f);
            paint.setColor(0x0AFFFFFF);
            c.drawRect(card.left, y, card.right, y + ch * 0.06f, paint);
        }
        // 主色光斑
        skin.drawGlow(c, card.right - cw * 0.18f, card.top + ch * 0.22f, cw * 0.42f, col, layer == 0 ? 90 : 50);
        c.restore();

        // 描边
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(2));
        paint.setColor(layer == 0 ? HomeSkin.withAlpha(skin.primary, 225) : 0x33FFFFFF);
        c.drawRoundRect(card, rad, rad, paint);
        paint.setStyle(Paint.Style.FILL);

        // 当前卡：自上而下循环扫描光（赛博质感）
        if (layer == 0) {
            float sy = card.top + ((now / 20f) % Math.max(S(40), ch));
            c.save();
            c.clipPath(clip);
            paint.setShader(new LinearGradient(0, sy - S(52), 0, sy + S(8),
                    new int[]{0x00000000, HomeSkin.withAlpha(0xFFDFF8FF, 56),
                            HomeSkin.withAlpha(skin.primary, 96), 0x00000000},
                    new float[]{0f, 0.55f, 0.9f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(card.left, sy - S(52), card.right, sy + S(8), paint);
            paint.setShader(null);
            c.restore();
        }

        // 图标（大）
        Drawable d = iconOf(e);
        if (d != null) {
            float ir = cw * 0.26f;
            float hs = ir * 0.94f;
            RectF base = new RectF(card.centerX() - hs, card.top + ch * 0.12f,
                    card.centerX() + hs, card.top + ch * 0.12f + hs * 2);
            paint.setColor(HomeSkin.withAlpha(skin.primary, 38));
            c.drawRoundRect(base, S(20), S(20), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(1.4f));
            paint.setColor(HomeSkin.withAlpha(skin.primary, 110));
            c.drawRoundRect(base, S(20), S(20), paint);
            paint.setStyle(Paint.Style.FILL);
            d.setBounds((int) (base.centerX() - ir * 0.76f), (int) (base.centerY() - ir * 0.76f),
                    (int) (base.centerX() + ir * 0.76f), (int) (base.centerY() + ir * 0.76f));
            d.draw(c);
        }

        // 名称
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(30) * (cw / S(300)));
        textPaint.setColor(skin.textMain);
        String n = labelOf(e);
        if (n.length() > 7) n = n.substring(0, 7) + "…";
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText(n, card.centerX(), card.top + ch * 0.66f, textPaint);

        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(11));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 210));
        String u = "UNIT · " + e.pkg;
        if (u.length() > 22) u = u.substring(0, 21) + "…";
        c.drawText(u, card.centerX(), card.top + ch * 0.66f + S(16) + cw * 0.06f, textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        // 底部信息条
        float by = card.bottom - S(52);
        paint.setColor(HomeSkin.withAlpha(skin.deepFill, 190));
        float bwHalf = cw * 0.32f;
        c.drawRoundRect(new RectF(card.centerX() - bwHalf, by, card.centerX() + bwHalf, by + S(36)), S(14), S(14), paint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(14));
        textPaint.setColor(HomeSkin.withAlpha(skin.textMain, 230));
        if (layer == 0) {
            boolean sel = e.pkg.equals(selectedPkg);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(sel ? "● 当前主推" : "点击启动",
                    card.centerX(), by + S(24), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        // 角落装饰
        paint.setStrokeWidth(S(2.2f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, layer == 0 ? 210 : 90));
        float m = S(10), len = S(18);
        c.drawLine(card.left + m, card.top + m, card.left + m + len, card.top + m, paint);
        c.drawLine(card.left + m, card.top + m, card.left + m, card.top + m + len, paint);
        c.drawLine(card.right - m, card.bottom - m, card.right - m - len, card.bottom - m, paint);
        c.drawLine(card.right - m, card.bottom - m, card.right - m, card.bottom - m - len, paint);

        c.restoreToCount(save);
    }

    private void deckSwipe(float dx) {
        List<DeckItem> wItems = null;
        int total;
        if (deckLayout() == 1) {
            wItems = deckItems();
            total = wItems.size();
        } else {
            total = gridApps.size();
        }
        if (total <= 1) return;
        if (dx < 0 && cardPos < total - 1) {
            cardPos++;
        } else if (dx > 0 && cardPos > 0) {
            cardPos--;
        } else {
            cardAnimStart = SystemClock.uptimeMillis();
            cardAnimDir = dx < 0 ? -1 : 1;
            return;
        }
        cardAnimStart = SystemClock.uptimeMillis();
        cardAnimDir = dx < 0 ? 1 : -1;
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        invalidate();
    }

    private RectF arrowRect(boolean right) {

        RectF g = sc(R_GRID);
        float w = S(42), h = S(30);
        float bottom = g.bottom - S(4);
        return right ? new RectF(g.right - w - S(4), bottom - h, g.right - S(4), bottom)
                : new RectF(g.left + S(4), bottom - h, g.left + S(4) + w, bottom);
    }

    private void drawArrow(Canvas c, RectF r, boolean right, boolean enabled) {
        Path p = HomeSkin.cutCornerRect(r.left, r.top, r.right, r.bottom, S(10));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(enabled ? 0x22FFFFFF : 0x0DFFFFFF);
        c.drawPath(p, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.4f));
        paint.setColor(enabled ? HomeSkin.withAlpha(skin.primary, 170) : 0x22FFFFFF);
        c.drawPath(p, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(enabled ? skin.textMain : HomeSkin.withAlpha(skin.textDim, 120));
        Path tri = new Path();
        float cx = r.centerX(), cy = r.centerY(), s = S(8);
        if (right) {
            tri.moveTo(cx - s, cy - s);
            tri.lineTo(cx + s, cy);
            tri.lineTo(cx - s, cy + s);
        } else {
            tri.moveTo(cx + s, cy - s);
            tri.lineTo(cx - s, cy);
            tri.lineTo(cx + s, cy + s);
        }
        tri.close();
        c.drawPath(tri, paint);
    }

    private void drawEmptyTile(Canvas c, RectF t, int i) {
        drawEmptyTile(c, t, i, false);
    }

    private void drawEmptyTile(Canvas c, RectF t, int i, boolean noApps) {
        float rad = S(22);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(HomeSkin.withAlpha(skin.primary, 14));
        c.drawRoundRect(t, rad, rad, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.4f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 86));
        c.drawRoundRect(t, rad, rad, paint);
        paint.setStyle(Paint.Style.FILL);
        float cy = t.centerY() - S(6);
        c.drawCircle(t.centerX(), cy, S(22), paint0(HomeSkin.withAlpha(skin.primary, 30)));
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(S(30));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 150));
        c.drawText(noApps ? "!" : "＋", t.centerX(), cy + S(11), textPaint);
        textPaint.setTextSize(S(16));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 150));
        c.drawText(noApps ? "读不到应用列表" : "空位", t.centerX(), cy + S(48), textPaint);
        if (noApps) {
            textPaint.setTextSize(S(13));
            textPaint.setColor(HomeSkin.withAlpha(skin.textDim, 230));
            c.drawText("点这里 →「桌面」页看权限与数量", t.centerX(), cy + S(78), textPaint);
            c.drawText("系统设置里允许本应用读取应用列表后即可恢复", t.centerX(), cy + S(100), textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    private Paint paint0(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    private void drawAppTile(Canvas c, RectF t, AppEntry e, int idx, long now) {
        boolean selected = e.pkg.equals(selectedPkg);
        float appear = Math.min(1f, Math.max(0f, (now - attachAt - idx * 26L) / 300f));
        boolean pressed = pressedHit != null && pressedHit.pkg != null && pressedHit.pkg.equals(e.pkg);
        float breathe = selected ? (float) Math.sin(now / 430f) * 0.008f : 0f;
        float scale = 0.9f + 0.1f * appear + (pressed ? -0.05f : 0f) + breathe;
        float cx = t.centerX(), cy = t.centerY();
        float rad = S(22);
        int alpha = (int) (255 * appear);

        c.save();
        c.scale(scale, scale, cx, cy);

        Path card = tmpPath;
        card.reset();
        card.addRoundRect(t, rad, rad, Path.Direction.CW);

        // 玻璃卡底（渐变走缓存，不再每帧新建）
        Paint fill = tmpFill;
        fill.setAlpha(255);
        fill.setShader(cardGradient(e.pkg, selected, t));
        fill.setAlpha(alpha);
        c.drawPath(card, fill);
        fill.setShader(null);

        // 顶部细线：软圆角皮肤是一条居中的短柔光，硬核皮肤保留横贯霓虹
        paint.setStyle(Paint.Style.STROKE);
        if (skin.round) {
            paint.setStrokeWidth(S(2.2f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(HomeSkin.withAlpha(skin.primary, (int) ((selected ? 210 : 90) * appear)));
            c.drawLine(cx - t.width() * 0.12f, t.top + S(10), cx + t.width() * 0.12f, t.top + S(10), paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        } else {
            paint.setStrokeWidth(S(2.8f));
            paint.setColor(HomeSkin.withAlpha(skin.primary, selected ? 235 : 110));
            paint.setAlpha((int) ((selected ? 235 : 110) * appear));
            float inset = S(30);
            c.drawLine(t.left + inset, t.top + S(8), t.right - inset, t.top + S(8), paint);
        }

        // 选中：外发光 + 四角准星（准星只给硬核皮肤）
        if (selected) {
            skin.drawGlow(c, cx, t.top + S(56), t.width() * 0.5f, skin.primary, 54);
            if (!skin.round) {
                paint.setStrokeWidth(S(2.6f));
                paint.setColor(HomeSkin.withAlpha(skin.primary, 225));
                float m = S(7), len = S(15);
                c.drawLine(t.left + m, t.top + m, t.left + m + len, t.top + m, paint);
                c.drawLine(t.left + m, t.top + m, t.left + m, t.top + m + len, paint);
                c.drawLine(t.right - m, t.bottom - m, t.right - m - len, t.bottom - m, paint);
                c.drawLine(t.right - m, t.bottom - m, t.right - m, t.bottom - m - len, paint);
            }
        }

        // 描边
        paint.setStrokeWidth(selected ? S(2.2f) : S(1.2f));
        paint.setColor(selected ? HomeSkin.withAlpha(skin.primary, 235) : 0x30FFFFFF);
        paint.setAlpha(alpha);
        c.drawPath(card, paint);

        // 按键扩散光环
        if (pressed) {
            long el = Math.max(0L, now - downAt);
            float rr = S(14) + el * 0.18f;
            int a = (int) Math.max(0, 130 - el / 4);
            c.save();
            c.clipPath(card);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(HomeSkin.withAlpha(skin.primary, a));
            c.drawCircle(pressX, pressY, rr, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(3));
            paint.setColor(HomeSkin.withAlpha(skin.textMain, a));
            c.drawCircle(pressX, pressY, rr, paint);
            c.restore();
            paint.setStyle(Paint.Style.STROKE);
        }

        // 图标底座：圆角方框
        float iy = t.top + t.height() * 0.40f;
        RectF base = new RectF(cx - S(32), iy - S(32), cx + S(32), iy + S(32));
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(base.left, base.top, base.right, base.bottom,
                0x33FFFFFF, 0x11FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(base, S(18), S(18), paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.4f));
        paint.setColor(HomeSkin.withAlpha(selected ? skin.primary : 0xFFFFFFFF, selected ? 180 : 70));
        c.drawRoundRect(base, S(18), S(18), paint);
        if (iconOf(e) != null) {
            Drawable d = iconOf(e);
            d.setBounds((int) (cx - S(23)), (int) (iy - S(23)), (int) (cx + S(23)), (int) (iy + S(23)));
            d.draw(c);
        }

        // 名称
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(19));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(selected ? skin.textMain : HomeSkin.withAlpha(skin.textMain, 225));
        textPaint.setAlpha(alpha);
        String n = labelOf(e);
        if (n.length() > 8) n = n.substring(0, 8) + "…";
        c.drawText(n, cx, t.bottom - S(20), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setAlpha(255);

        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        c.restore();
    }

    // ---- 状态面板 ----
    private void drawStatus(Canvas c, long now) {
        RectF r = sc(R_STATUS);
        skin.drawPanel(c, r, S(20), false);

        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(21));
        textPaint.setColor(skin.textMain);
        c.drawText("战术状态", r.left + S(22), r.top + S(36), textPaint);
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(13));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 180));
        c.drawText("SYSTEM MONITOR", r.left + S(22), r.top + S(56), textPaint);

        samplePerf();
        samplePower();

        // CPU 弧
        float gcx = r.centerX(), gcy = r.top + S(96), gr = S(40);
        skin.drawRing(c, gcx, gcy, gr, Math.min(1f, cpuLoad), skin.primary, S(7));
        skin.drawRing(c, gcx, gcy, gr - S(11), ramUsed, skin.secondary, S(5));
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(26));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(skin.textMain);
        c.drawText((int) (cpuLoad * 100) + "%", gcx, gcy + S(2), textPaint);
        textPaint.setTextSize(S(11));
        textPaint.setColor(skin.textDim);
        c.drawText("CPU 负载", gcx, gcy + gr + S(13), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        // 指标条（含功耗与充电攻略）
        float bx = r.left + S(22), bw = r.width() - S(44);
        String powerText = powerValid ? String.format("%.2fW", powerW) : "-- W";
        String chargeText = charging
                ? String.format("充电 %.2fW", chargeW > 0 ? chargeW : powerW)
                : "放电中 · 未接入电源";
        float[] values = {ramUsed, batteryPct / 100f, Math.min(1f, batteryTemp / 60f),
                powerValid ? Math.min(1f, powerW / 9f) : 0.03f,
                charging ? Math.min(1f, Math.max(0.05f, (chargeW > 0 ? chargeW : powerW) / 30f)) : 0.03f};
        String[][] rows = {
                {"内存占用", (int) (ramUsed * 100) + "%"},
                {"电量", batteryPct + "%"},
                {"温度", String.format("%.1f°C", batteryTemp)},
                {"功耗", powerText + (powerValid ? String.format("  %.0fmA", Math.abs(currentA) * 1000f) : "")},
                {"充电攻略", chargeText},
        };
        float y = r.top + S(168);
        float step = S(31);
        for (int i = 0; i < rows.length; i++) {
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(14));
            textPaint.setColor(skin.textDim);
            c.drawText(rows[i][0], bx, y, textPaint);
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(14));
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setColor(skin.textMain);
            c.drawText(rows[i][1], bx + bw, y, textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);

            RectF bar = new RectF(bx, y + S(5), bx + bw, y + S(11));
            paint.setColor(HomeSkin.withAlpha(skin.primary, 34));
            c.drawRoundRect(bar, S(4), S(4), paint);
            int col = i == 0 ? skin.primary : (i == 1 ? skin.secondary : (i == 3 ? skin.hot : (i == 4 ? skin.primary : skin.hot)));
            RectF fb = new RectF(bar.left, bar.top, bar.left + bar.width() * Math.max(0.03f, Math.min(1f, values[i])), bar.bottom);
            paint.setShader(new LinearGradient(bar.left, bar.top, bar.right, bar.top,
                    HomeSkin.withAlpha(col, 235), HomeSkin.withAlpha(col, 90), Shader.TileMode.CLAMP));
            c.drawRoundRect(fb, S(4), S(4), paint);
            paint.setShader(null);
            y += step;
        }

        hits.add(new Hit(r, Hit.NONE, null));
    }

    private void samplePerf() {
        long now = SystemClock.uptimeMillis();
        if (now - lastCpuSampleAt < 900) return;
        lastCpuSampleAt = now;
        try {
            String[] parts = readFirstLine("/proc/stat");
            if (parts != null && parts.length > 4) {
                long total = 0, idle = 0;
                for (int i = 1; i < parts.length; i++) {
                    long v = Long.parseLong(parts[i].trim());
                    total += v;
                    if (i == 4 || i == 5) idle += v;
                }
                if (lastCpuTotal > 0 && total > lastCpuTotal) {
                    long dt = total - lastCpuTotal, di = idle - lastCpuIdle;
                    float load = 1f - (float) di / Math.max(1, dt);
                    cpuLoad = Math.max(0.02f, Math.min(1f, load));
                }
                lastCpuTotal = total;
                lastCpuIdle = idle;
            }
        } catch (Throwable ignore) {
        }
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) act.getSystemService(Context.ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            ramUsed = 1f - (float) mi.availMem / Math.max(1f, mi.totalMem);
        } catch (Throwable ignore) {
        }
    }

    // 功耗 / 充电功率：读 sysfs 的电流电压，换算成功率
    private void samplePower() {
        long now = SystemClock.uptimeMillis();
        if (now - lastPowerAt < 1200) return;
        lastPowerAt = now;
        float cur = readNum(new String[]{
                "/sys/class/power_supply/battery/current_now",
                "/sys/class/power_supply/battery/current_avg",
                "/sys/class/power_supply/battery/batt_current_ua",
                "/sys/class/power_supply/battery/BatteryCurrentNow",
                "/sys/class/power_supply/bms/current_now"});
        float vol = readNum(new String[]{
                "/sys/class/power_supply/battery/voltage_now",
                "/sys/class/power_supply/battery/batt_voltage",
                "/sys/class/power_supply/battery/BatteryVoltageNow",
                "/sys/class/power_supply/bms/voltage_now"});
        if (Float.isNaN(vol)) {
            try {
                Intent st = act.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (st != null) {
                    int mv = st.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
                    if (mv > 0) vol = mv / 1000f;
                }
            } catch (Throwable ignore) {
            }
        }
        if (Float.isNaN(cur) || Float.isNaN(vol) || vol <= 0) {
            powerValid = false;
            return;
        }
        // 单位自适应：µA / mA、µV / mV
        currentA = Math.abs(cur) > 20000f ? cur / 1000000f : cur / 1000f;
        voltageV = vol > 100000f ? vol / 1000000f : (vol > 120f ? vol / 1000f : vol);
        powerW = Math.abs(currentA * voltageV);
        chargeW = (charging && currentA > 0.02f) ? currentA * voltageV : 0f;
        powerValid = true;
    }

    private float readNum(String[] paths) {
        for (String p : paths) {
            try {
                java.io.BufferedReader br = new java.io.BufferedReader(
                        new java.io.FileReader(new File(p)));
                String line = br.readLine();
                br.close();
                if (line == null) continue;
                line = line.trim();
                if (line.length() == 0) continue;
                return Float.parseFloat(line);
            } catch (Throwable ignore) {
            }
        }
        return Float.NaN;
    }

    private String[] readFirstLine(String path) {        try {
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(path));
            String line = br.readLine();
            br.close();
            if (line == null) return null;
            return line.split("\\s+");
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- 快捷战术 ----
    private void drawQuick(Canvas c, long now) {
        RectF r = sc(R_QUICK);
        skin.drawPanel(c, r, S(18), false);
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(19));
        textPaint.setColor(skin.textMain);
        c.drawText("快捷战术", r.left + S(20), r.top + S(32), textPaint);

        String[][] items = {{"应用抽屉", "DRAWER"}, {"星屿 AI", "AI"}, {"战绩中心", "RECORD"},
                {"怀旧街机", "ARCADE"}, {"桌面设置", "CONFIG"}, {"工作区", "EDIT"}};
        int[] kinds = {Hit.DRAWER, Hit.AI, Hit.GAMES, Hit.ARCADE, Hit.SETTINGS, Hit.EDIT};
        float gap = S(8);
        float bw = (r.width() - S(40) - gap * 2) / 3f;
        float y0 = r.top + S(42);
        float bh = (r.height() - S(42) - S(14) - gap) / 2f;
        for (int i = 0; i < 6; i++) {
            int row = i / 3, col = i % 3;
            RectF b = new RectF(r.left + S(20) + col * (bw + gap), y0 + row * (bh + gap),
                    r.left + S(20) + col * (bw + gap) + bw, y0 + row * (bh + gap) + bh);
            Path p = HomeSkin.cutCornerRect(b.left, b.top, b.right, b.bottom, S(10));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x18FFFFFF);
            c.drawPath(p, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(1.2f));
            paint.setColor(HomeSkin.withAlpha(skin.primary, 90));
            c.drawPath(p, paint);
            paint.setStyle(Paint.Style.FILL);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(14));
            textPaint.setColor(skin.textMain);
            c.drawText(items[i][0], b.centerX(), b.centerY() + S(1), textPaint);
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(10));
            textPaint.setColor(HomeSkin.withAlpha(skin.primary, 170));
            c.drawText(items[i][1], b.centerX(), b.centerY() + S(15), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
            hits.add(new Hit(b, kinds[i], null));
        }
    }

    // ================= 桌面画中画 · 无边框小组件 =================
    private boolean pipLive;
    private long pipLiveAt;

    /** 组件矩形：一个比例 16:9 的方块，位置由槽位定点，尺寸五档随便挑 */
    private RectF pipRect(Context ctx, int pos, int size) {
        int[] b = PipDeck.bounds(ctx, pos, size, getWidth(), getHeight());
        return new RectF(b[0], b[1], b[2], b[3]);
    }

    /**
     * 画中画在桌面上就是一个小组件：没有边框、没有按钮条、不许拖走。
     * 空位只留一层极淡的底和右下角一个改大小的手柄；挑应用走菜单。
     */
    private void drawPipCard(Canvas c, long now) {
        if (editMode || deskPage <= 0) return;
        final Context ctx = getContext();
        SharedPreferences sp = PipDeck.prefs(ctx);
        final String pkg = sp.getString(PipDeck.K_PKG, "");
        String label = sp.getString(PipDeck.K_LABEL, "");
        int pos = sp.getInt(PipDeck.K_POS, 3);
        int size = sp.getInt(PipDeck.K_SIZE, 1);
        boolean hasApp = pkg != null && pkg.length() > 0;
        boolean ok = PipDeck.channelOk();

        RectF win = pipRect(ctx, pos, size);

        // 每 5 秒对一次位：没画面就当空位，被拖走就拉回原位（位置钉死）
        if (ok && hasApp) {
            if (now - pipLiveAt > 5000) {
                pipLiveAt = now;
                final int wantPos = pos, wantSize = size;
                final int sw = getWidth(), sh = getHeight();
                new Thread(new Runnable() {
                    public void run() {
                        final boolean showNow = PipDeck.alive(ctx, pkg);
                        final int[] live = showNow ? PipDeck.liveBounds(ctx, pkg) : null;
                        final boolean isLive = live != null;
                        if (isLive) {
                            int[] want = PipDeck.bounds(ctx, wantPos, wantSize, sw, sh);
                            boolean off = Math.abs(live[0] - want[0]) > 6 || Math.abs(live[1] - want[1]) > 6
                                    || Math.abs(live[2] - want[2]) > 6 || Math.abs(live[3] - want[3]) > 6;
                            if (off) PipDeck.place(ctx, pkg, want[0], want[1], want[2], want[3]);
                        }
                        post(new Runnable() {
                            public void run() {
                                if (pipLive != isLive) {
                                    pipLive = isLive;
                                    invalidate();
                                }
                            }
                        });
                    }
                }).start();
            }
        } else {
            pipLive = false;
        }

        if (pipLive && hasApp) {
            // 运行中什么都不画：窗口本身就是这个组件，保持无边框
            // 只留低频率心跳，够 5 秒探活一次就行，不必每秒刷 8 次
            hits.add(new Hit(win, Hit.PIPDECK, null));
            postInvalidateDelayed(1000);
            return;
        }

        // 空位：一层几乎看不见的底 + 一句提示，点它进菜单挑应用
        float rad = S(18);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x0EFFFFFF);
        c.drawRoundRect(win, rad, rad, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.2f));
        paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{S(10), S(8)}, 0));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 66));
        float inset = S(3);
        c.drawRoundRect(new RectF(win.left + inset, win.top + inset, win.right - inset,
                win.bottom - inset), rad, rad, paint);
        paint.setPathEffect(null);

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(14));
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(HomeSkin.withAlpha(skin.textDim, 150));
        c.drawText(hasApp ? "画中画 · 没画面了，点我重放" : "画中画组件 · 点我挑应用",
                win.left + S(10), win.top + S(36), textPaint);
        paint.setStyle(Paint.Style.FILL);

        // 右下角改大小的手柄：点一下换下一档，位置不动
        RectF hd = new RectF(win.right - S(30), win.bottom - S(30), win.right - S(6), win.bottom - S(6));
        paint.setColor(0x1FFFFFFF);
        c.drawRoundRect(hd, S(8), S(8), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.4f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 150));
        c.drawRoundRect(hd, S(8), S(8), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(HomeSkin.withAlpha(skin.primary, 190));
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                c.drawCircle(hd.left + S(8) + i * S(7), hd.top + S(8) + j * S(7), S(1.5f), paint);
            }
        }

        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(10));
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(HomeSkin.withAlpha(skin.textDim, 130));
        c.drawText(PipDeck.SIZE_NAMES[Math.max(0, Math.min(4, size))], win.left + S(10),
                win.top + S(16), textPaint);

        // 组件排在命中队列最前：角色站着也挡不住点组件，手柄再压一层
        hits.add(0, new Hit(win, Hit.PIPDECK, null));
        hits.add(0, new Hit(hd, Hit.PIP_RESIZE, null));
        // 空位是静态的：一秒一次足够维持探活，不用每秒刷 5 次
        if (ok) postInvalidateDelayed(1000);
    }

    private void drawPipKey(Canvas c, RectF r, String label, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1));
        paint.setColor(HomeSkin.withAlpha(skin.panelEdge, 110));
        c.drawRoundRect(new RectF(r.left + S(2), r.top + S(3), r.right - S(2), r.bottom - S(3)),
                S(7), S(7), paint);
        paint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(12));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(color);
        c.drawText(label, r.centerX(), r.centerY() + S(4), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    // ---- AI 卡 ----
    private void drawAiCard(Canvas c, long now) {
        RectF r = sc(R_AI);
        skin.drawPanel(c, r, S(18), false);
        skin.drawGlow(c, r.left + S(50), r.centerY(), S(58), skin.primary, 40);
        Path hex = HomeSkin.hexPath(r.left + S(50), r.centerY(), S(28));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.6f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 200));
        c.drawPath(hex, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(HomeSkin.withAlpha(skin.primary, 220));
        c.drawCircle(r.left + S(50), r.centerY(), S(4.5f), paint);

        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(20));
        textPaint.setColor(skin.textMain);
        c.drawText("星屿 AI · 嘴替终端", r.left + S(92), r.top + S(34), textPaint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(14));
        textPaint.setColor(skin.textDim);
        c.drawText("点一下直接开聊 / 语音唤醒", r.left + S(92), r.top + S(56), textPaint);
        hits.add(new Hit(r, Hit.AI, null));
    }

    // ---- 便签 ----
    private void drawNote(Canvas c, long now) {
        RectF r = sc(R_LEFT_A);
        skin.drawPanel(c, r, S(18), false);
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(20));
        textPaint.setColor(skin.textMain);
        c.drawText("今日便签", r.left + S(20), r.top + S(34), textPaint);
        // 星标
        paint.setColor(HomeSkin.withAlpha(skin.hot, 230));
        Path star = new Path();
        float cx = r.right - S(32), cy = r.top + S(28), R = S(9);
        for (int i = 0; i < 5; i++) {
            double a = Math.toRadians(-90 + i * 72);
            float x = cx + (float) Math.cos(a) * R, y = cy + (float) Math.sin(a) * R;
            if (i == 0) star.moveTo(x, y); else star.lineTo(x, y);
            double b = Math.toRadians(-90 + i * 72 + 36);
            star.lineTo(cx + (float) Math.cos(b) * R * 0.45f, cy + (float) Math.sin(b) * R * 0.45f);
        }
        star.close();
        c.drawPath(star, paint);

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(19));
        textPaint.setColor(HomeSkin.withAlpha(skin.textMain, 225));
        String[] lines = note.split("\n");
        float y = r.top + S(76);
        for (int i = 0; i < lines.length && i < 6; i++) {
            String line = lines[i];
            if (line.length() > 14) line = line.substring(0, 14) + "…";
            c.drawText(line, r.left + S(20), y, textPaint);
            y += S(30);
        }
        // 右下角提示可编辑
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(11));
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 150));
        c.drawText("点我编辑 ✎", r.right - S(18), r.bottom - S(14), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        hits.add(new Hit(r, Hit.NOTE, null));
    }

    // ---- 收藏统计 ----
    private void drawCollect(Canvas c, long now) {
        RectF r = sc(R_LEFT_B);
        skin.drawPanel(c, r, S(18), false);
        Set<String> favSet = prefs.getStringSet("favorites", new HashSet<String>());
        List<AppEntry> favs = new ArrayList<AppEntry>();
        for (AppEntry e : allApps) {
            if (favSet.contains(e.pkg)) favs.add(e);
        }

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(15));
        textPaint.setColor(skin.textDim);
        c.drawText("收藏应用 · FAVORITES", r.left + S(20), r.top + S(28), textPaint);

        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(11));
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 205));
        c.drawText("已选 " + favs.size() + " · 点卡设置", r.right - S(20), r.top + S(28), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        // 4 列 x 2 行：收藏的应用（空位显示 ＋）
        int cols = 4;
        float gw = (r.width() - S(40)) / cols;
        float top = r.top + S(44);
        float cell = S(44);
        for (int i = 0; i < cols * 2; i++) {
            int cx0 = i % cols, cy0 = i / cols;
            float bx = r.left + S(20) + cx0 * gw + (gw - cell) / 2f;
            float by0 = top + cy0 * S(62);
            RectF cellR = new RectF(bx, by0, bx + cell, by0 + cell);
            if (i < favs.size()) {
                AppEntry e = favs.get(i);
                hits.add(new Hit(cellR, Hit.APP, e.pkg));
                paint.setColor(0x1FFFFFFF);
                c.drawRoundRect(cellR, S(12), S(12), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(S(1.2f));
                paint.setColor(HomeSkin.withAlpha(skin.primary, 140));
                c.drawRoundRect(cellR, S(12), S(12), paint);
                paint.setStyle(Paint.Style.FILL);
                Drawable d = iconOf(e);
                if (d != null) {
                    float ir = cell * 0.34f;
                    d.setBounds((int) (cellR.centerX() - ir), (int) (cellR.centerY() - ir),
                            (int) (cellR.centerX() + ir), (int) (cellR.centerY() + ir));
                    d.draw(c);
                }
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(S(1f));
                paint.setColor(0x33FFFFFF);
                c.drawRoundRect(cellR, S(12), S(12), paint);
                paint.setStyle(Paint.Style.FILL);
                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(S(16));
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(0x44FFFFFF);
                c.drawText("＋", cellR.centerX(), cellR.centerY() + S(6), textPaint);
                textPaint.setTextAlign(Paint.Align.LEFT);
                textPaint.setTextSize(S(15));
            }
        }
        hits.add(new Hit(r, Hit.FAV_SET, null));
    }

    private List<AppEntry> allLaunchable() {
        List<AppEntry> out = new ArrayList<AppEntry>();
        PackageManager pm = act.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> rs = pm.queryIntentActivities(main, 0);
        final Set<String> favs = prefs.getStringSet("favorites", new HashSet<String>());
        for (ResolveInfo ri : rs) {
            String p = ri.activityInfo.packageName;
            if (p.equals(act.getPackageName())) continue;
            boolean dup = false;
            for (AppEntry o : out) if (o.pkg.equals(p)) { dup = true; break; }
            if (dup) continue;
            out.add(new AppEntry(p, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
        }
        Collections.sort(out, new Comparator<AppEntry>() {
            public int compare(AppEntry a, AppEntry b) {
                boolean fa = favs.contains(a.pkg), fb = favs.contains(b.pkg);
                if (fa != fb) return fa ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    private void styleFavCell(android.widget.FrameLayout cell, TextView chk, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(on ? HomeSkin.withAlpha(skin.primary, 0x38) : 0x1AFFFFFF);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(on ? 2 : 1),
                on ? HomeSkin.withAlpha(skin.primary, 0xF0) : 0x33FFFFFF);
        cell.setBackground(bg);
        chk.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void showFavoritesEditor() {
        final Dialog d = newSheet();
        final Set<String> picked = new HashSet<String>(
                prefs.getStringSet("favorites", new HashSet<String>()));
        LinearLayout box = sheetBox("设置收藏应用 · 点图标加入或移出");
        final TextView ok = new TextView(act);
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        final List<AppEntry> apps = allLaunchable();
        int cols = 4;
        LinearLayout rowL = null;
        for (int i = 0; i < apps.size(); i++) {
            final AppEntry e = apps.get(i);
            if (i % cols == 0) {
                rowL = new LinearLayout(act);
                rowL.setOrientation(LinearLayout.HORIZONTAL);
                col.addView(rowL);
            }
            final android.widget.FrameLayout cell = new android.widget.FrameLayout(act);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(84), 1f);
            clp.setMargins(dp(3), dp(3), dp(3), dp(3));
            cell.setLayoutParams(clp);

            android.widget.ImageView iv = new android.widget.ImageView(act);
            iv.setImageDrawable(e.icon);
            android.widget.FrameLayout.LayoutParams ilp = new android.widget.FrameLayout.LayoutParams(dp(36), dp(36),
                    android.view.Gravity.CENTER_HORIZONTAL);
            ilp.topMargin = dp(10);
            iv.setLayoutParams(ilp);
            cell.addView(iv);

            TextView nt = new TextView(act);
            String nm = labelOf(e);
            if (nm.length() > 6) nm = nm.substring(0, 6);
            nt.setText(nm);
            nt.setTextSize(10);
            nt.setGravity(android.view.Gravity.CENTER);
            nt.setSingleLine(true);
            nt.setTextColor(0xFFDCE9F2);
            android.widget.FrameLayout.LayoutParams nlp = new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
            nlp.bottomMargin = dp(8);
            nt.setLayoutParams(nlp);
            cell.addView(nt);

            final TextView chk = new TextView(act);
            chk.setText("✓");
            chk.setTextSize(11);
            chk.setTypeface(sansBold);
            chk.setTextColor(skin.primary);
            android.widget.FrameLayout.LayoutParams klp = new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.Gravity.END | android.view.Gravity.TOP);
            klp.topMargin = dp(4);
            klp.rightMargin = dp(4);
            chk.setLayoutParams(klp);
            cell.addView(chk);

            styleFavCell(cell, chk, picked.contains(e.pkg));
            cell.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (picked.contains(e.pkg)) picked.remove(e.pkg);
                    else picked.add(e.pkg);
                    styleFavCell(cell, chk, picked.contains(e.pkg));
                    ok.setText("完成 · 已选 " + picked.size() + " 个");
                }
            });
            rowL.addView(cell);
        }
        sv.addView(col);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(340));
        slp.bottomMargin = dp(10);
        box.addView(sv, slp);

        ok.setText("完成 · 已选 " + picked.size() + " 个");
        ok.setTextSize(14);
        ok.setTypeface(sansBold);
        ok.setTextColor(0xFF03110C);
        ok.setGravity(android.view.Gravity.CENTER);
        ok.setPadding(0, dp(12), 0, dp(12));
        GradientDrawable og = new GradientDrawable();
        og.setColor(skin.primary);
        og.setCornerRadius(dp(10));
        ok.setBackground(og);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putStringSet("favorites", picked).apply();
                loadApps();
                cardPos = 0;
                toast("收藏已更新：" + picked.size() + " 个");
                d.dismiss();
                invalidate();
            }
        });
        box.addView(ok);

        d.setContentView(box);
        d.show();
    }

    // ---- 功德木鱼（重做：木质鱼身 + 敲击动效） ----
    private long meritTapAt;
    private int meritFloat;        // 正在飘起的功德值
    private long meritFloatAt;
    private android.media.ToneGenerator toneGen;

    private void playKnock() {
        try {
            if (toneGen == null) {
                toneGen = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 70);
            }
            toneGen.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 55);
        } catch (Throwable ignore) {
        }
    }

    private void drawMeme(Canvas c, long now) {
        RectF r = sc(R_LEFT_C);
        skin.drawPanel(c, r, S(18), false);

        long e = meritTapAt == 0 ? 9999L : now - meritTapAt;
        float bump = e < 420 ? (float) Math.sin(Math.PI * (e / 420f)) : 0f;
        float cx = r.left + S(54), cy = r.centerY() + S(2);
        float bw = S(60) * (1f + 0.12f * bump), bh = S(44) * (1f + 0.10f * bump);

        // 光环
        if (bump > 0) {
            skin.drawGlow(c, cx, cy, S(70) + S(40) * bump, skin.hot, (int) (70 * (1 - e / 420f)) + 20);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(2.4f));
            paint.setColor(HomeSkin.withAlpha(skin.hot, (int) Math.max(0, 190 - e / 2)));
            c.drawCircle(cx, cy, S(40) + e * 0.12f, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        // 木鱼鱼身：暖木渐变 + 高光 + 侧影
        Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
        body.setShader(new android.graphics.RadialGradient(cx - bw * 0.25f, cy - bh * 0.45f, bw * 1.25f,
                new int[]{0xFFFFD9A0, HomeSkin.withAlpha(skin.hot, 245), 0xFF6E3A18},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        RectF oval = new RectF(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
        c.drawOval(oval, body);
        body.setShader(null);

        // 底部阴影
        paint.setColor(0x66000000);
        c.drawOval(new RectF(cx - bw * 0.42f, cy + bh * 0.22f, cx + bw * 0.42f, cy + bh * 0.52f), paint);

        // 鱼口（右上缺角）
        paint.setColor(0x8A2A1206);
        c.drawOval(new RectF(cx + bw * 0.18f, cy - bh * 0.26f, cx + bw * 0.54f, cy + bh * 0.06f), paint);
        // 鱼眼
        paint.setColor(0xEEFFF3DC);
        c.drawCircle(cx + bw * 0.02f, cy - bh * 0.12f, S(3.6f), paint);
        paint.setColor(0xFF2A1508);
        c.drawCircle(cx + bw * 0.02f, cy - bh * 0.12f, S(1.8f), paint);

        // 木纹弧
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.6f));
        paint.setColor(0x55FFF0D2);
        c.drawArc(new RectF(cx - bw * 0.34f, cy - bh * 0.30f, cx + bw * 0.16f, cy + bh * 0.26f), 210, 120, false, paint);
        paint.setColor(0x33FFE0B4);
        c.drawArc(new RectF(cx - bw * 0.40f, cy - bh * 0.20f, cx + bw * 0.24f, cy + bh * 0.34f), 205, 110, false, paint);
        // 底部木鱼唇线
        paint.setStrokeWidth(S(2.2f));
        paint.setColor(0x662A1206);
        c.drawArc(new RectF(cx - bw * 0.30f, cy + bh * 0.10f, cx + bw * 0.26f, cy + bh * 0.46f), 200, 140, false, paint);
        paint.setStyle(Paint.Style.FILL);

        // 木槌：敲下时旋转
        float ma = (float) Math.toRadians(-38 + (e < 420 ? 42 * Math.sin(Math.PI * Math.min(1f, e / 260f)) : 0));
        float mx = cx + S(2), my = cy - bh * 0.98f;
        c.save();
        c.rotate((float) Math.toDegrees(ma) + 38, mx, my);
        paint.setColor(0xFF8B5A2B);
        c.drawRoundRect(new RectF(mx - S(2), my - S(2), mx + S(24), my + S(5)), S(4), S(4), paint);
        paint.setColor(0xFFFFD9A0);
        c.drawCircle(mx + S(24), my + S(1), S(6.5f), paint);
        paint.setColor(0x88FFFFFF);
        c.drawCircle(mx + S(22), my - S(1), S(2.4f), paint);
        c.restore();

        // 右侧文字
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(19));
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(skin.textMain);
        c.drawText(skin.round ? "功德木鱼" : "赛博功德", r.left + S(104), r.top + S(38), textPaint);

        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(30) + S(6) * bump);
        textPaint.setColor(skin.hot);
        c.drawText("+" + meritCount, r.left + S(104), r.top + S(78), textPaint);

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(S(13));
        textPaint.setColor(skin.textDim);
        c.drawText(bump > 0 ? "功德 +1 · 敲得响" : "点一下 +1 功德", r.left + S(104), r.top + S(102), textPaint);

        // 飘字
        if (meritFloatAt > 0) {
            long fe = now - meritFloatAt;
            if (fe < 900) {
                textPaint.setTypeface(mono);
                textPaint.setTextSize(S(20));
                textPaint.setTextAlign(Paint.Align.CENTER);
                int al = (int) Math.max(0, 255 * (1 - fe / 900f));
                textPaint.setColor(HomeSkin.withAlpha(skin.hot, al));
                c.drawText("功德 +1", cx, cy - S(40) - fe * 0.05f, textPaint);
                textPaint.setTextAlign(Paint.Align.LEFT);
            }
        }

        hits.add(new Hit(r, Hit.MERIT, null));
    }

    // ---- 底栏 ----
    private void drawDock(Canvas c, long now) {
        RectF bar = sc(R_DOCKBAR);
        skin.drawPanel(c, bar, S(22), true);

        // 抽屉按钮
        RectF drawer = new RectF(bar.left + S(18), bar.centerY() - S(34), bar.left + S(306), bar.centerY() + S(34));
        drawCutButton(c, drawer, "应用抽屉 · 全部", true);
        hits.add(new Hit(drawer, Hit.DRAWER, null));

        // 一键切回系统桌面（原来藏在长按菜单里，这里必须显眼）
        RectF sys = new RectF(bar.left + S(316), bar.centerY() - S(34), bar.left + S(524), bar.centerY() + S(34));
        drawCutButton(c, sys, "切换桌面", false);
        // 小角标：提示这是切换系统桌面的键
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.4f));
        paint.setColor(HomeSkin.withAlpha(skin.secondary, 230));
        float ax = sys.right - S(26), ay = sys.centerY();
        c.drawLine(ax - S(8), ay, ax + S(6), ay, paint);
        c.drawLine(ax + S(6), ay, ax + S(1), ay - S(5), paint);
        c.drawLine(ax + S(6), ay, ax + S(1), ay + S(5), paint);
        textPaint.setTypeface(mono);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setTextSize(S(8));
        textPaint.setColor(HomeSkin.withAlpha(skin.secondary, 165));
        c.drawText("SYSTEM HOME", sys.right - S(12), sys.bottom - S(9), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        hits.add(new Hit(sys, Hit.SYSTEM_HOME, null));

        // 坞位已按需求移除：主页下方不再放应用图标
        float total = 0;
        float startX = sys.right + S(30);
        // 桌面页切换（页数在设置里可改）
        if (deskPageCount > 1) {
            float navLeft = bar.right - S(472);
            RectF nav = new RectF(navLeft, bar.centerY() - S(30), navLeft + S(150), bar.centerY() + S(30));
            drawCutButton(c, nav, "页 " + (deskPage + 1) + "/" + deskPageCount + " ›", deskPage > 0);
            hits.add(new Hit(nav, Hit.PAGENAV, null));
            if (deskPageCount < 4) {
                RectF addp = new RectF(nav.right + S(10), nav.top, nav.right + S(58), nav.bottom);
                drawCutButton(c, addp, "＋", false);
                hits.add(new Hit(addp, Hit.PAGENAV_ADD, null));
            }
        }

        // 主题切换标记
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(13));
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 190));
        c.drawText("SKIN · " + skin.tag, bar.right - S(24), bar.centerY() + S(4), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        hits.add(new Hit(new RectF(bar.right - S(190), bar.top, bar.right - S(10), bar.bottom), Hit.SKIN, null));

        // 外设状态：手柄 / 键盘接入情况
        String periph = InputRig.summary();
        if (periph.length() > 24) periph = periph.substring(0, 23) + "…";
        boolean periphOn = InputRig.padOn || InputRig.kbOn;
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(10));
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(HomeSkin.withAlpha(periphOn ? skin.secondary : skin.textDim, periphOn ? 235 : 150));
        c.drawText((periphOn ? "◈ " : "◇ ") + periph, bar.right - S(24), bar.centerY() + S(28), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    // ================= 自建空白页 =================

    private void goDesk(int target) {
        int t = Math.max(0, Math.min(deskPageCount - 1, target));
        if (t == deskPage) return;
        deskPage = t;
        prefs.edit().putInt("desk_page", deskPage).apply();
        hostedPosWidth = -1; // 翻页后重新按当前页布局原生小组件
        editMode = false;
        dragItem = null;
        resizing = false;
        draggingHostedId = null;
        pageSlots.clear();
        for (int i = 0; i < SLOT_COUNT; i++) {
            pageSlots.add(prefs.getString("page_" + deskPage + "_slot" + i, ""));
        }
        loadFreeItems();
        invalidate();
        toast(deskPage == 0 ? "回到战术主页" : "第 " + (deskPage + 1) + " 页");
    }

    private RectF spareSlotRect(int i) {
        float gap = S(20);
        float cw = (X(R_SHORTCUTS.right) - X(R_SHORTCUTS.left) - gap * 2) / 3f;
        float ch = (Y(R_SHORTCUTS.bottom) - Y(R_SHORTCUTS.top) - gap) / 2f;
        int col = i % 3, row = i / 3;
        float l = X(R_SHORTCUTS.left) + col * (cw + gap);
        float tp = Y(R_SHORTCUTS.top) + row * (ch + gap);
        return new RectF(l, tp, l + cw, tp + ch);
    }

    // ================= 自由布局页（第 2 页起，无固定格子） =================

    private static final RectF R_PAGE_EDIT = new RectF(1132, 28, 1300, 92);
    private static final RectF R_PAGE_PIP = new RectF(1312, 28, 1444, 92);
    private static final RectF R_PAGE_ADD = new RectF(1456, 28, 1566, 92);

    private RectF handleRect(RectF t) {
        float s = S(26);
        return new RectF(t.right - s, t.bottom - s, t.right, t.bottom);
    }

    private void drawFreePage(Canvas c, long now) {
        RectF head = sc(R_PAGE_HEAD);
        textPaint.setTypeface(sansBold);
        textPaint.setTextSize(S(30));
        textPaint.setColor(skin.textMain);
        c.drawText("作战页 " + (deskPage + 1), head.left, head.centerY() + S(4), textPaint);
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(13));
        textPaint.setColor(HomeSkin.withAlpha(skin.primary, 200));
        c.drawText(editMode ? "FREE CANVAS · 拖动摆放 · 右下角拖拽改大小"
                : "FREE CANVAS · 长按空白处添加 · 长按元素编辑", head.left + S(190), head.centerY() + S(2), textPaint);

        RectF home = sc(R_PAGE_HOME);
        drawCutButton(c, home, "‹ 主页", false);
        hits.add(new Hit(home, Hit.PAGE_HOME, null));

        RectF eb = sc(R_PAGE_EDIT);
        drawCutButton(c, eb, editMode ? "✓ 完成" : "编辑布局", editMode);
        hits.add(new Hit(eb, Hit.PAGE_EDIT, null));

        RectF pb = sc(R_PAGE_PIP);
        drawCutButton(c, pb, "画中画", false);
        hits.add(new Hit(pb, Hit.PIPDECK, null));

        RectF ab = sc(R_PAGE_ADD);
        drawCutButton(c, ab, "＋ 添加", false);
        hits.add(new Hit(ab, Hit.PAGE_ADD, null));

        // 画布底纹
        RectF canvas = new RectF(X(CANVAS.left), Y(CANVAS.top), X(CANVAS.right), Y(CANVAS.bottom));
        if (editMode) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x08FFFFFF);
            c.drawRoundRect(canvas, S(20), S(20), paint);
            paint.setColor(0x14FFFFFF);
            float step = S(60);
            for (float x = canvas.left + step; x < canvas.right; x += step) {
                for (float y = canvas.top + step; y < canvas.bottom; y += step) {
                    c.drawCircle(x, y, S(1.6f), paint);
                }
            }
        }

        if (freeItems.isEmpty() && !hasHostedOnPage()) {
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(20));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(0x66FFFFFF);
            c.drawText("这一页还是空的", canvas.centerX(), canvas.centerY() - S(10), textPaint);
            textPaint.setTextSize(S(16));
            c.drawText("长按这里或点右上「＋ 添加」放快捷方式 / 小组件", canvas.centerX(), canvas.centerY() + S(26), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        for (int i = 0; i < freeItems.size(); i++) {
            drawFreeItem(c, freeItems.get(i), i, now);
        }

        // 系统小组件占位（编辑模式下真实的组件层会被隐藏）
        if (editMode) {
            for (String t : tokens) {
                if (!t.startsWith("g:")) continue;
                String id = t.substring(2);
                RectF hr = hostedRect(id);
                if (hr == null) continue;
                drawHostedPlaceholder(c, hr, id);
                hits.add(new Hit(hr, Hit.FREE_ITEM, "g:" + id, -2));
                hits.add(new Hit(handleRect(hr), Hit.FREE_RESIZE, "g:" + id, -2));
            }
        }

        // 空白区域：长按添加
        if (!editMode) {
            hits.add(new Hit(canvas, Hit.FREE_BLANK, null));
        }
    }

    private boolean hasHostedOnPage() {
        for (String t : tokens) {
            if (!t.startsWith("g:")) continue;
            if (hostedRect(t.substring(2)) != null) return true;
        }
        return false;
    }

    private void drawHostedPlaceholder(Canvas c, RectF r, String id) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x14FFFFFF);
        c.drawRoundRect(r, S(18), S(18), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.8f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 150));
        c.drawRoundRect(r, S(18), S(18), paint);
        paint.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(14));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(HomeSkin.withAlpha(skin.textMain, 200));
        c.drawText("系统小组件 #" + id, r.centerX(), r.centerY() + S(5), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        drawHandle(c, r);
    }

    private void drawHandle(Canvas c, RectF r) {
        RectF h = handleRect(r);
        paint.setColor(HomeSkin.withAlpha(skin.primary, 220));
        Path p = new Path();
        float m = S(5);
        p.moveTo(h.left + m, h.bottom - m);
        p.lineTo(h.right - m, h.top + m);
        p.lineTo(h.right - m, h.bottom - m);
        p.close();
        c.drawPath(p, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.4f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, 200));
        c.drawRoundRect(h, S(6), S(6), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawFreeItem(Canvas c, FreeItem it, int idx, long now) {
        RectF t = new RectF(X(it.x), Y(it.y), X(it.x + it.w), Y(it.y + it.h));
        boolean press = pressedHit != null && pressedHit.pkg != null
                && pressedHit.pkg.equals("free:" + idx);
        if ("a".equals(it.type)) {
            AppEntry e = findApp(it.payload);
            if (e == null) return;
            drawFreeAppTile(c, t, e, idx, now, press);
        } else {
            drawCanvasWidget(c, it.payload, t, now, press);
        }
        hits.add(new Hit(t, Hit.FREE_ITEM, "free:" + idx, idx));
        if (editMode) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(1.6f));
            paint.setColor(HomeSkin.withAlpha(skin.primary, 150));
            c.drawRoundRect(t, S(18), S(18), paint);
            paint.setStyle(Paint.Style.FILL);
            drawHandle(c, t);
            hits.add(new Hit(handleRect(t), Hit.FREE_RESIZE, "free:" + idx, idx));
        }
    }

    private void drawFreeAppTile(Canvas c, RectF t, AppEntry e, int idx, long now, boolean press) {
        float cx = t.centerX(), cy = t.centerY();
        float rad = skin.round ? S(24) : S(22);
        c.save();
        if (press) c.scale(0.97f, 0.97f, cx, cy);
        Path card = tmpPath;
        card.reset();
        card.addRoundRect(t, rad, rad, Path.Direction.CW);
        Paint fill = tmpFill;
        fill.setAlpha(255);
        // 卡面跟着皮肤走：软圆角皮肤用奶白粉紫渐变，硬核皮肤保留冷白玻璃
        String gk = "free" + idx + (skin.round ? "|r" : "|n");
        Shader sh = gradCache.get(gk);
        if (sh == null) {
            sh = skin.round
                    ? new LinearGradient(0, t.top, 0, t.bottom,
                            HomeSkin.withAlpha(skin.primary, 80), HomeSkin.withAlpha(skin.deepFill, 215),
                            Shader.TileMode.CLAMP)
                    : new LinearGradient(0, t.top, 0, t.bottom,
                            HomeSkin.withAlpha(skin.primary, 52), HomeSkin.withAlpha(skin.deepFill, 205),
                            Shader.TileMode.CLAMP);
            gradCache.put(gk, sh);
        }
        fill.setShader(sh);
        c.drawPath(card, fill);
        fill.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1.2f));
        paint.setColor(skin.round ? HomeSkin.withAlpha(skin.primary, 92) : HomeSkin.withAlpha(skin.primary, 60));
        c.drawPath(card, paint);
        paint.setStyle(Paint.Style.FILL);

        float ir = Math.min(t.width(), t.height()) * 0.26f;
        float iy = t.top + t.height() * 0.38f;
        paint.setColor(skin.round ? HomeSkin.withAlpha(skin.primary, 46) : 0x33FFFFFF);
        c.drawRoundRect(new RectF(cx - ir, iy - ir, cx + ir, iy + ir),
                skin.round ? S(18) : S(16), skin.round ? S(18) : S(16), paint);
        Drawable d = iconOf(e);
        if (d != null) {
            float s = ir * 0.72f;
            d.setBounds((int) (cx - s), (int) (iy - s), (int) (cx + s), (int) (iy + s));
            d.draw(c);
        }
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(Math.max(S(12), Math.min(S(19), t.height() * 0.11f)));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(skin.textMain);
        String n = labelOf(e);
        if (n.length() > 10) n = n.substring(0, 10) + "…";
        c.drawText(n, cx, t.bottom - S(18), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        c.restore();
    }

    private void drawCanvasWidget(Canvas c, String type, RectF t, long now, boolean press) {
        skin.drawPanel(c, t, S(18), false);
        float pad = S(18);
        if ("clock".equals(type)) {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            String hh = String.format("%02d", cal.get(java.util.Calendar.HOUR_OF_DAY));
            String mm = String.format("%02d", cal.get(java.util.Calendar.MINUTE));
            textPaint.setTypeface(mono);
            textPaint.setTextSize(Math.min(t.height() * 0.46f, S(78)));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(skin.textMain);
            c.drawText(hh + ":" + mm, t.centerX(), t.centerY() + textPaint.getTextSize() * 0.32f, textPaint);
            textPaint.setTextSize(S(13));
            textPaint.setColor(skin.textDim);
            c.drawText(weekName(cal.get(java.util.Calendar.DAY_OF_WEEK)) + " · 电量 " + batteryPct + "%",
                    t.centerX(), t.bottom - S(12), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        } else if ("note".equals(type)) {
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(S(17));
            textPaint.setColor(skin.textMain);
            c.drawText("今日便签", t.left + pad, t.top + S(28), textPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(15));
            textPaint.setColor(HomeSkin.withAlpha(skin.textMain, 220));
            String[] lines = note.split("\n");
            float y = t.top + S(58);
            int maxLines = Math.max(1, (int) ((t.height() - S(70)) / S(26)));
            for (int i = 0; i < lines.length && i < maxLines; i++) {
                String line = lines[i];
                if (line.length() > 16) line = line.substring(0, 16) + "…";
                c.drawText(line, t.left + pad, y, textPaint);
                y += S(26);
            }
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(10));
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setColor(HomeSkin.withAlpha(skin.primary, 150));
            c.drawText("✎ 点击编辑", t.right - S(12), t.bottom - S(10), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        } else if ("status".equals(type)) {
            samplePerf();
            samplePower();
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(S(16));
            textPaint.setColor(skin.textMain);
            c.drawText("实时状态", t.left + pad, t.top + S(26), textPaint);
            float y = t.top + S(54);
            String[][] rows = {
                    {"CPU", (int) (cpuLoad * 100) + "%"},
                    {"内存", (int) (ramUsed * 100) + "%"},
                    {"电量", batteryPct + "%"},
                    {"功耗", powerValid ? String.format("%.2fW", powerW) : "--"},
                    {"充电", charging ? String.format("%.1fW", chargeW > 0 ? chargeW : powerW) : "未充电"},
            };
            float bw = t.width() - pad * 2;
            for (int i = 0; i < rows.length && y < t.bottom - S(12); i++) {
                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(S(12));
                textPaint.setColor(skin.textDim);
                c.drawText(rows[i][0], t.left + pad, y, textPaint);
                textPaint.setTypeface(mono);
                textPaint.setTextAlign(Paint.Align.RIGHT);
                textPaint.setColor(skin.textMain);
                c.drawText(rows[i][1], t.right - pad, y, textPaint);
                textPaint.setTextAlign(Paint.Align.LEFT);
                y += S(24);
            }
        } else if ("ai".equals(type)) {
            skin.drawGlow(c, t.left + S(40), t.centerY(), S(50), skin.primary, 45);
            Path hex = HomeSkin.hexPath(t.left + S(40), t.centerY(), S(22));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(1.6f));
            paint.setColor(HomeSkin.withAlpha(skin.primary, 210));
            c.drawPath(hex, paint);
            paint.setStyle(Paint.Style.FILL);
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(S(18));
            textPaint.setColor(skin.textMain);
            c.drawText("星屿 AI", t.left + S(76), t.centerY() - S(4), textPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(12));
            textPaint.setColor(skin.textDim);
            c.drawText("点一下直接开聊", t.left + S(76), t.centerY() + S(18), textPaint);
        } else if ("muyu".equals(type)) {
            long e2 = meritTapAt == 0 ? 9999L : now - meritTapAt;
            float bump = e2 < 380 ? (float) Math.sin(Math.PI * (e2 / 380f)) : 0f;
            float cx = t.left + t.width() * 0.28f, cy = t.centerY();
            float bw2 = S(52) * (1 + 0.14f * bump), bh2 = S(38) * (1 + 0.12f * bump);
            Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
            body.setShader(new android.graphics.RadialGradient(cx - bw2 * 0.2f, cy - bh2 * 0.4f, bw2,
                    new int[]{0xFFFFD9A0, HomeSkin.withAlpha(skin.hot, 240), 0xFF6E3A18},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawOval(new RectF(cx - bw2 / 2, cy - bh2 / 2, cx + bw2 / 2, cy + bh2 / 2), body);
            body.setShader(null);
            paint.setColor(0x882A1206);
            c.drawOval(new RectF(cx + bw2 * 0.16f, cy - bh2 * 0.2f, cx + bw2 * 0.52f, cy + bh2 * 0.14f), paint);
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(S(16));
            textPaint.setColor(skin.textMain);
            c.drawText("功德 +" + meritCount, t.left + t.width() * 0.52f, t.centerY() + S(6), textPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(S(11));
            textPaint.setColor(skin.textDim);
            c.drawText("敲一下", t.left + t.width() * 0.52f, t.centerY() + S(24), textPaint);
        } else if ("quick".equals(type)) {
            String[] labels = {"抽屉", "AI", "设置", "编辑"};
            int[] kinds = {Hit.DRAWER, Hit.AI, Hit.SETTINGS, Hit.EDIT};
            float gap = S(8);
            float bw = (t.width() - pad * 2 - gap * 3) / 4f;
            for (int i = 0; i < 4; i++) {
                RectF b = new RectF(t.left + pad + i * (bw + gap), t.top + S(14),
                        t.left + pad + i * (bw + gap) + bw, t.bottom - S(14));
                paint.setColor(0x18FFFFFF);
                c.drawRoundRect(b, S(10), S(10), paint);
                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(S(13));
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(skin.textMain);
                c.drawText(labels[i], b.centerX(), b.centerY() + S(5), textPaint);
                textPaint.setTextAlign(Paint.Align.LEFT);
                hits.add(new Hit(b, kinds[i], null));
            }
        } else if ("greet".equals(type)) {
            textPaint.setTypeface(sansBold);
            textPaint.setTextSize(Math.min(S(24), t.height() * 0.3f));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(skin.textMain);
            c.drawText(greeting, t.centerX(), t.centerY() + S(8), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }
    }

    // ================= 图形化菜单 =================

    interface GridPick {
        void onPick(int i);
    }

    private void showGridMenu(String title, String[] labels, final GridPick cb) {
        final Dialog d = newSheet();
        LinearLayout box = sheetBox(title);
        LinearLayout row = null;
        for (int i = 0; i < labels.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.bottomMargin = dp(8);
                box.addView(row, rlp);
            }
            final int which = i;
            LinearLayout cell = new LinearLayout(act);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(android.view.Gravity.CENTER);
            cell.setPadding(dp(6), dp(10), dp(6), dp(10));
            GradientDrawable cg = new GradientDrawable();
            cg.setColor(0x33142030);
            cg.setCornerRadius(dp(12));
            cg.setStroke(dp(1), HomeSkin.withAlpha(skin.primary, 0x66));
            cell.setBackground(cg);
            SettingsActivity.GlyphView g = new SettingsActivity.GlyphView(act, i % 8, skin.primary);
            cell.addView(g, new LinearLayout.LayoutParams(dp(30), dp(30)));
            TextView tv = new TextView(act);
            tv.setText(labels[i]);
            tv.setTextSize(11);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setTextColor(skin.textMain);
            tv.setPadding(0, dp(6), 0, 0);
            cell.addView(tv);
            cell.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    cb.onPick(which);
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
            clp.leftMargin = dp(4);
            clp.rightMargin = dp(4);
            row.addView(cell, clp);
        }
        d.setContentView(box);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window dw = d.getWindow();
        if (dw != null) dw.setLayout(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void showAddPanel() {
        final String[] labels = {"应用快捷方式", "内置小组件", "系统小组件", "编辑便签", "卡片样式", "进入编辑"};
        showGridMenu("添加 · 第 " + (deskPage + 1) + " 页", labels, new GridPick() {
            public void onPick(int i) {
                switch (i) {
                    case 0: showFreeAppPicker(); break;
                    case 1: showFreeWidgetPicker(); break;
                    case 2: openSystemWidgetPicker(); break;
                    case 3: showNoteEditor(); break;
                    case 4: toggleGridStyle(); break;
                    default:
                        editMode = true;
                        setHostedWidgetsVisible(false);
                        invalidate();
                        break;
                }
            }
        });
    }

    private void showFreeAppPicker() {
        final List<AppEntry> list = new ArrayList<AppEntry>(allApps);
        if (list.isEmpty()) {
            toast("没有可用的应用");
            return;
        }
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = labelOf(list.get(i));
        showListSheet("挑一个应用放到画布", names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                FreeItem it = new FreeItem();
                it.type = "a";
                it.payload = list.get(which).pkg;
                it.w = 300;
                it.h = 210;
                placeFree(it);
                freeItems.add(it);
                saveFreeItems();
                toast("已添加：" + labelOf(list.get(which)));
                invalidate();
            }
        });
    }

    private void showFreeWidgetPicker() {
        final String[] labels = {"时钟", "便签", "实时状态", "星屿 AI", "木鱼", "快捷按钮", "问候语"};
        final String[] types = {"clock", "note", "status", "ai", "muyu", "quick", "greet"};
        showGridMenu("挑一个内置小组件", labels, new GridPick() {
            public void onPick(int i) {
                FreeItem it = new FreeItem();
                it.type = "w";
                it.payload = types[i];
                it.w = "quick".equals(types[i]) ? 420 : ("clock".equals(types[i]) ? 340 : 300);
                it.h = "quick".equals(types[i]) ? 140 : 200;
                placeFree(it);
                freeItems.add(it);
                saveFreeItems();
                toast("已添加：" + labels[i]);
                invalidate();
            }
        });
    }

    /** 找一个空位放下新元素 */
    private void placeFree(FreeItem it) {
        float x = CANVAS.left + 26, y = CANVAS.top + 20;
        for (int guard = 0; guard < 60; guard++) {
            boolean clash = false;
            for (FreeItem o : freeItems) {
                if (Math.abs(o.x - x) < 40 && Math.abs(o.y - y) < 40) {
                    clash = true;
                    break;
                }
            }
            if (!clash && clashHosted(x, y, it.w, it.h)) clash = true;
            if (!clash) break;
            x += 320;
            if (x + it.w > CANVAS.right - 20) {
                x = CANVAS.left + 26;
                y += 240;
                if (y + it.h > CANVAS.bottom - 10) y = CANVAS.top + 20;
            }
        }
        it.x = x;
        it.y = y;
    }

    private boolean clashHosted(float x, float y, float w, float h) {
        try {
            java.util.Map<String, ?> all = prefs.getAll();
            for (String k : all.keySet()) {
                if (!k.startsWith("gpos_")) continue;
                int id = Integer.parseInt(k.substring(5));
                if (prefs.getInt("gpage_" + id, -1) != deskPage) continue;
                String[] p = String.valueOf(all.get(k)).split(",");
                if (p.length < 4) continue;
                float hx = Float.parseFloat(p[0].trim()), hy = Float.parseFloat(p[1].trim());
                float hw = Float.parseFloat(p[2].trim()), hh = Float.parseFloat(p[3].trim());
                if (x < hx + hw && hx < x + w && y < hy + hh && hy < y + h) return true;
            }
        } catch (Throwable t) { }
        return false;
    }
    private void openSystemWidgetPicker() {
        try {
            Intent i = new Intent();
            i.setClassName(act.getPackageName(), "com.bai.handheldreplica.AppWidgetPickerActivity");
            act.startActivity(i);
            toast("选好的组件会放到第 " + (deskPage + 1) + " 页");
        } catch (Throwable t) {
            toast("组件选择器打不开");
        }
    }

    private void showFreeMenu(final int idx) {
        if (idx < 0 || idx >= freeItems.size()) return;
        final FreeItem it = freeItems.get(idx);
        boolean app = "a".equals(it.type);
        final String[] labels;
        if (app) {
            labels = new String[]{"换图标", "重命名", "放大", "缩小", "删除", "应用信息"};
        } else {
            labels = new String[]{"编辑内容", "放大", "缩小", "删除", "置顶", "换类型"};
        }
        showGridMenu((app ? labelOf(findApp(it.payload)) : widgetTitle(it.payload)),
                labels, new GridPick() {
                    public void onPick(int i) {
                        if ("a".equals(it.type)) {
                            String pkg = it.payload;
                            switch (i) {
                                case 0: pickIconFor(pkg); break;
                                case 1: showRenameDialog(pkg); break;
                                case 2: resizeItem(it, 1.25f); break;
                                case 3: resizeItem(it, 0.8f); break;
                                case 4: freeItems.remove(it); saveFreeItems(); toast("已删除"); invalidate(); break;
                                default:
                                    try {
                                        Intent ii = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                                        ii.setData(Uri.parse("package:" + pkg));
                                        act.startActivity(ii);
                                    } catch (Throwable t) {
                                        toast("打不开应用信息");
                                    }
                                    break;
                            }
                        } else {
                            switch (i) {
                                case 0:
                                    if ("note".equals(it.payload)) showNoteEditor();
                                    else if ("greet".equals(it.payload)) showGreetingEditor();
                                    else if ("muyu".equals(it.payload)) { perform(new Hit(null, Hit.MERIT, null)); }
                                    else toast("这个小组件没有文字内容");
                                    break;
                                case 1: resizeItem(it, 1.25f); break;
                                case 2: resizeItem(it, 0.8f); break;
                                case 3: freeItems.remove(it); saveFreeItems(); toast("已删除"); invalidate(); break;
                                case 4: {
                                    freeItems.remove(it);
                                    freeItems.add(0, it);
                                    saveFreeItems();
                                    invalidate();
                                    break;
                                }
                                default: showFreeWidgetPicker(); break;
                            }
                        }
                    }
                });
    }

    private String widgetTitle(String type) {
        if ("clock".equals(type)) return "时钟小组件";
        if ("note".equals(type)) return "便签小组件";
        if ("status".equals(type)) return "实时状态小组件";
        if ("ai".equals(type)) return "星屿 AI 小组件";
        if ("muyu".equals(type)) return "功德木鱼小组件";
        if ("quick".equals(type)) return "快捷按钮组";
        return "问候语小组件";
    }

    private void resizeItem(FreeItem it, float k) {
        it.w = Math.max(200, Math.min(1400, it.w * k));
        it.h = Math.max(120, Math.min(600, it.h * k));
        if (it.x + it.w > CANVAS.right - 10) it.x = Math.max(CANVAS.left, CANVAS.right - 10 - it.w);
        if (it.y + it.h > CANVAS.bottom - 10) it.y = Math.max(CANVAS.top, CANVAS.bottom - 10 - it.h);
        saveFreeItems();
        invalidate();
    }

    private void showHostedMenu(final String id) {
        final String[] labels = {"放大", "缩小", "重置位置", "移回本页", "说明", "隐藏"};
        showGridMenu("系统小组件 #" + id, labels, new GridPick() {
            public void onPick(int i) {
                RectF hr = hostedRectX(id);
                if (hr == null) hr = new RectF(X(60), Y(140), X(540), Y(430));
                switch (i) {
                    case 0: scaleHosted(id, 1.25f); break;
                    case 1: scaleHosted(id, 0.8f); break;
                    case 2: {
                        prefs.edit().putString("gpos_" + id, "60,140,480,290").apply();
                        refreshHosted();
                        break;
                    }
                    case 3: {
                        prefs.edit().putString("gpage_" + id, String.valueOf(Math.max(1, deskPage))).apply();
                        refreshHosted();
                        break;
                    }
                    case 4: toast("系统组件由「工作区编辑器」管理，这里只改位置和大小"); break;
                    default: break;
                }
            }
        });
    }

    private RectF hostedRectX(String id) {
        String pos = prefs.getString("gpos_" + id, "");
        String[] f = pos.split(",");
        if (f.length < 4) return null;
        try {
            float x = Float.parseFloat(f[0]), y = Float.parseFloat(f[1]);
            float w = Float.parseFloat(f[2]), h = Float.parseFloat(f[3]);
            return new RectF(X(x), Y(y), X(x + w), Y(y + h));
        } catch (Throwable t) {
            return null;
        }
    }

    private void scaleHosted(String id, float k) {
        String pos = prefs.getString("gpos_" + id, "");
        String[] f = pos.split(",");
        if (f.length < 4) return;
        try {
            float x = Float.parseFloat(f[0]), y = Float.parseFloat(f[1]);
            float w = Math.max(240, Math.min(1400, Float.parseFloat(f[2]) * k));
            float h = Math.max(120, Math.min(620, Float.parseFloat(f[3]) * k));
            if (x + w > CANVAS.right - 10) x = Math.max(CANVAS.left, CANVAS.right - 10 - w);
            if (y + h > CANVAS.bottom - 10) y = Math.max(CANVAS.top, CANVAS.bottom - 10 - h);
            prefs.edit().putString("gpos_" + id, Math.round(x) + "," + Math.round(y) + ","
                    + Math.round(w) + "," + Math.round(h)).apply();
            refreshHosted();
        } catch (Throwable ignore) {
        }
    }

    private void refreshHosted() {
        hostedPosWidth = -1;
        invalidate();
    }

    private void toggleGridStyle() {
        gridStyle = gridStyle == 1 ? 0 : 1;
        prefs.edit().putInt("grid_style", gridStyle).apply();
        toast(gridStyle == 1 ? "主页已切成卡片样式" : "主页已切成图标样式");
        invalidate();
    }

    /** 便签编辑 */
    private void showNoteEditor() {
        final Dialog d = newSheet();
        LinearLayout box = sheetBox("编辑今日便签");
        final EditText et = new EditText(act);
        et.setText(note);
        et.setTextSize(14);
        et.setTextColor(skin.textMain);
        et.setBackgroundColor(0x00000000);
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        et.setMinLines(5);
        et.setGravity(android.view.Gravity.TOP);
        et.setSelection(et.getText().length());
        GradientDrawable fg = new GradientDrawable();
        fg.setColor(0x99101822);
        fg.setCornerRadius(dp(9));
        fg.setStroke(dp(1), HomeSkin.withAlpha(skin.primary, 0x88));
        LinearLayout wrap = new LinearLayout(act);
        wrap.setBackground(fg);
        wrap.addView(et, new LinearLayout.LayoutParams(-1, dp(150)));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.bottomMargin = dp(10);
        box.addView(wrap, elp);
        TextView save = sheetRow("保存");
        save.setTextColor(0xFF06121B);
        GradientDrawable sg = new GradientDrawable();
        sg.setColor(skin.primary);
        sg.setCornerRadius(dp(9));
        save.setBackground(sg);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                note = et.getText().toString();
                prefs.edit().putString("note_text", note).apply();
                toast("便签已保存");
                invalidate();
                d.dismiss();
            }
        });
        box.addView(save);
        d.setContentView(box);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window dw = d.getWindow();
        if (dw != null) dw.setLayout(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void showGreetingEditor() {
        final Dialog d = newSheet();
        LinearLayout box = sheetBox("改顶部问候语");
        final EditText et = new EditText(act);
        et.setText(greeting);
        et.setSingleLine(true);
        et.setTextSize(14);
        et.setTextColor(skin.textMain);
        et.setBackgroundColor(0x00000000);
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable fg = new GradientDrawable();
        fg.setColor(0x99101822);
        fg.setCornerRadius(dp(9));
        fg.setStroke(dp(1), HomeSkin.withAlpha(skin.primary, 0x88));
        LinearLayout wrap = new LinearLayout(act);
        wrap.setBackground(fg);
        wrap.addView(et, new LinearLayout.LayoutParams(-1, dp(46)));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.bottomMargin = dp(10);
        box.addView(wrap, elp);
        TextView save = sheetRow("保存");
        save.setTextColor(0xFF06121B);
        GradientDrawable sg = new GradientDrawable();
        sg.setColor(skin.primary);
        sg.setCornerRadius(dp(9));
        save.setBackground(sg);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String s = et.getText().toString().trim();
                if (s.length() == 0) s = "玩家已上线，今晚排位不红温！";
                greeting = s;
                prefs.edit().putString("top_greeting", s).apply();
                invalidate();
                d.dismiss();
            }
        });
        box.addView(save);
        d.setContentView(box);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window dw = d.getWindow();
        if (dw != null) dw.setLayout(dp(340), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    // ================= 玩家档案 =================


    private void pickIconFor(String pkg) {
        try {
            act.startActivity(new Intent(act, IconPickActivity.class).putExtra("pkg", pkg));
        } catch (Throwable t) {
            toast("打不开图库");
        }
    }

    // ================= 皮肤风弹窗（与整机 UI 统一） =================

    private int dp(float v) {
        return (int) (v * act.getResources().getDisplayMetrics().density);
    }

    private Dialog newSheet() {
        Dialog d = new Dialog(act, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.68f;
            w.setAttributes(lp);
        }
        return d;
    }

    private LinearLayout sheetBox(String title) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0A1018);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), HomeSkin.withAlpha(skin.primary, 0x66));
        box.setBackground(bg);
        TextView t = new TextView(act);
        t.setText(title);
        t.setTextSize(16);
        t.setTypeface(sansBold);
        t.setTextColor(skin.textMain);
        t.setPadding(dp(2), 0, 0, dp(12));
        box.addView(t);
        return box;
    }

    private TextView sheetRow(String text) {
        TextView row = new TextView(act);
        row.setText(text);
        row.setTextSize(13);
        row.setTextColor(skin.textMain);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable rg = new GradientDrawable();
        rg.setColor(0x66142030);
        rg.setCornerRadius(dp(9));
        rg.setStroke(dp(1), HomeSkin.withAlpha(skin.panelEdge, 0x88));
        row.setBackground(rg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private void showListSheet(String title, String[] items, final DialogInterface.OnClickListener cb) {
        final Dialog d = newSheet();
        LinearLayout box = sheetBox(title);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView row = sheetRow(items[i]);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    cb.onClick(d, idx);
                }
            });
            box.addView(row);
        }
        d.setContentView(box);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window dw = d.getWindow();
        if (dw != null) dw.setLayout(dp(340), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void showProfileMenu() {
        final String[] items = {"改名字", "换头像（从图库选）", "恢复默认头像"};
        showListSheet("玩家档案 · " + profileName, items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                if (which == 0) showProfileRename();
                else if (which == 1) pickProfileAvatar();
                else {
                    File f = new File(act.getFilesDir(), "profile_avatar.png");
                    if (f.exists()) f.delete();
                    prefs.edit().remove("profile_avatar").apply();
                    profileAvatar = null;
                    toast("头像已恢复默认");
                    invalidate();
                }
            }
        });
    }

    private void pickProfileAvatar() {
        try {
            Intent i = new Intent(act, IconPickActivity.class);
            i.putExtra("target", "profile");
            act.startActivity(i);
        } catch (Throwable t) {
            toast("打不开图库");
        }
    }

    private void showProfileRename() {
        final Dialog d = newSheet();
        LinearLayout box = sheetBox("改名字（最多 12 字）");
        final EditText et = new EditText(act);
        et.setText(profileName);
        et.setSingleLine(true);
        et.setTextSize(14);
        et.setTextColor(skin.textMain);
        et.setBackgroundColor(0x00000000);
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        et.setSelection(et.getText().length());
        GradientDrawable fg = new GradientDrawable();
        fg.setColor(0x99101822);
        fg.setCornerRadius(dp(9));
        fg.setStroke(dp(1), HomeSkin.withAlpha(skin.primary, 0x88));
        LinearLayout wrapEt = new LinearLayout(act);
        wrapEt.setBackground(fg);
        wrapEt.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.bottomMargin = dp(10);
        box.addView(wrapEt, elp);

        TextView save = sheetRow("保存");
        save.setTextColor(0xFF06121B);
        GradientDrawable sg = new GradientDrawable();
        sg.setColor(skin.primary);
        sg.setCornerRadius(dp(9));
        save.setBackground(sg);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String s = et.getText().toString().trim();
                if (s.length() > 12) s = s.substring(0, 12);
                if (s.length() == 0) s = "玩家 壹号";
                profileName = s;
                prefs.edit().putString("profile_name", s).apply();
                toast("名字改好了");
                invalidate();
                d.dismiss();
            }
        });
        box.addView(save);
        TextView cancel = sheetRow("取消");
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });
        box.addView(cancel);
        d.setContentView(box);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window dw = d.getWindow();
        if (dw != null) dw.setLayout(dp(340), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    // ================= 空白页槽位菜单 =================
    private void showSlotMenu(final int slot) {
        final String[] items = {"添加应用快捷方式", "添加小组件", "清空这一格"};
        showListSheet("第 " + (deskPage + 1) + " 页 · 空位 " + (slot + 1), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                if (which == 0) showAppPicker(slot);
                else if (which == 1) {
                    try {
                        Intent i = new Intent();
                        i.setClassName(act.getPackageName(), "com.bai.handheldreplica.AppWidgetPickerActivity");
                        act.startActivity(i);
                        toast("选好的小组件会显示在本页右侧");
                    } catch (Throwable t) {
                        toast("组件选择器打不开");
                    }
                } else {
                    prefs.edit().remove("page_" + deskPage + "_slot" + slot).apply();
                    if (slot < pageSlots.size()) pageSlots.set(slot, "");
                    invalidate();
                }
            }
        });
    }

    private void showSlotAppMenu(final int slot, final String pkg) {
        AppEntry e = findApp(pkg);
        final String[] items = {"移除这个快捷方式", "更换图标", "重命名", "应用信息"};
        showListSheet(e == null ? pkg : labelOf(e), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                if (which == 0) {
                    prefs.edit().remove("page_" + deskPage + "_slot" + slot).apply();
                    if (slot < pageSlots.size()) pageSlots.set(slot, "");
                    invalidate();
                } else if (which == 1) {
                    pickIconFor(pkg);
                } else if (which == 2) {
                    showRenameDialog(pkg);
                } else {
                    try {
                        Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        i.setData(Uri.parse("package:" + pkg));
                        act.startActivity(i);
                    } catch (Throwable t) {
                        toast("打不开应用信息");
                    }
                }
            }
        });
    }

    private void showAppPicker(final int slot) {
        final List<AppEntry> list = new ArrayList<AppEntry>(allApps);
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = labelOf(list.get(i));
        showListSheet("挑一个应用放到这一格", names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                String pkg = list.get(which).pkg;
                prefs.edit().putString("page_" + deskPage + "_slot" + slot, pkg).apply();
                while (pageSlots.size() <= slot) pageSlots.add("");
                pageSlots.set(slot, pkg);
                toast("已添加：" + labelOf(list.get(which)));
                invalidate();
            }
        });
    }


    // ================= 交互 =================

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        float x = ev.getX(), y = ev.getY();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downX = x;
                downY = y;
                pressX = x;
                pressY = y;
                downAt = SystemClock.uptimeMillis();
                swiping = false;
                longFired = false;
                pressIndex = -1;
                pressedHit = null;
                dragItem = null;
                resizing = false;
                draggingHostedId = null;
                itemMoved = false;
                cardAnimStart = 0;
                for (int i = 0; i < hits.size(); i++) {
                    Hit h = hits.get(i);
                    if (h.rect.contains(x, y)) {
                        pressIndex = i;
                        pressedHit = h;
                        break;
                    }
                }
                // 卡片样式：横向拖动切卡
                RectF gridR = sc(R_GRID);
                deckTouch = deskPage <= 0 && gridR.contains(x, y) && y > gridR.top + S(52)
                        && ((deckLayout() == 0 && gridStyle == 1) || (deckLayout() == 1 && !deckFlat()));
                cardDrag = 0;

                // 自由布局页：抓住元素就能拖 / 右下角改大小
                if (deskPage > 0 && pressedHit != null
                        && (pressedHit.kind == Hit.FREE_ITEM || pressedHit.kind == Hit.FREE_RESIZE)) {
                    if (pressedHit.pkg != null && pressedHit.pkg.startsWith("g:")) {
                        String id = pressedHit.pkg.substring(2);
                        RectF hr = hostedRectX(id);
                        if (hr != null) {
                            draggingHostedId = id;
                            resizing = pressedHit.kind == Hit.FREE_RESIZE;
                            dragOffX = x - hr.left;
                            dragOffY = y - hr.top;
                            dragAnchorX = hr.left;
                            dragAnchorY = hr.top;
                        }
                    } else if (pressedHit.arg >= 0 && pressedHit.arg < freeItems.size()) {
                        dragItem = freeItems.get(pressedHit.arg);
                        resizing = pressedHit.kind == Hit.FREE_RESIZE;
                        dragOffX = x - X(dragItem.x);
                        dragOffY = y - Y(dragItem.y);
                        dragAnchorX = X(dragItem.x);
                        dragAnchorY = Y(dragItem.y);
                    }
                }
                // 宠物：按住就能拖着走
                petDrag = petOn && pressedHit != null && pressedHit.kind == Hit.PET;
                petMoved = false;
                if (petDrag) {
                    petPress = true;
                    petPressAt = SystemClock.uptimeMillis();
                    petTapAt = 0;
                    petDragOffX = x - X(petX);
                    petDragOffY = y - Y(petY);
                    handler.removeCallbacks(longPress);
                }
                handler.postDelayed(longPress, 900);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (petDrag) {
                    // 轻微抖动不算拖动，别一碰就把宠物拖走、也别顺手弹菜单
                    if (!petMoved && Math.abs(x - downX) < S(10) && Math.abs(y - downY) < S(10)) return true;
                    petMoved = true;
                    petPress = false;
                    handler.removeCallbacks(longPress);
                    petX = (x - petDragOffX) / Math.max(0.01f, sx);
                    petY = (y - petDragOffY) / Math.max(0.01f, sy);
                    petX = Math.max(80, Math.min(1520, petX));
                    petY = Math.max(200, Math.min(820, petY));
                    invalidate();
                    return true;
                }
                if (dragItem != null || draggingHostedId != null) {
                    itemMoved = true;
                    swiping = true;
                    handler.removeCallbacks(longPress);
                    if (resizing) {
                        float w = (x - dragAnchorX) / Math.max(0.01f, sx);
                        float h = (y - dragAnchorY) / Math.max(0.01f, sy);
                        w = Math.max(160, Math.min(1400, w));
                        h = Math.max(100, Math.min(640, h));
                        if (dragItem != null) {
                            dragItem.w = w;
                            dragItem.h = h;
                        } else {
                            String pos = prefs.getString("gpos_" + draggingHostedId, "");
                            String[] f = pos.split(",");
                            if (f.length >= 4) {
                                prefs.edit().putString("gpos_" + draggingHostedId, f[0] + "," + f[1] + ","
                                        + Math.round(w) + "," + Math.round(h)).apply();
                            }
                        }
                    } else {
                        float nx = (x - dragOffX) / Math.max(0.01f, sx);
                        float ny = (y - dragOffY) / Math.max(0.01f, sy);
                        if (dragItem != null) {
                            nx = Math.max(CANVAS.left, Math.min(CANVAS.right - dragItem.w - 6, nx));
                            ny = Math.max(CANVAS.top, Math.min(CANVAS.bottom - dragItem.h - 6, ny));
                            dragItem.x = nx;
                            dragItem.y = ny;
                        } else {
                            String pos = prefs.getString("gpos_" + draggingHostedId, "");
                            String[] f = pos.split(",");
                            if (f.length >= 4) {
                                float w = Float.parseFloat(f[2]), h = Float.parseFloat(f[3]);
                                nx = Math.max(CANVAS.left, Math.min(CANVAS.right - w - 6, nx));
                                ny = Math.max(CANVAS.top, Math.min(CANVAS.bottom - h - 6, ny));
                                prefs.edit().putString("gpos_" + draggingHostedId, Math.round(nx) + ","
                                        + Math.round(ny) + "," + Math.round(w) + "," + Math.round(h)).apply();
                            }
                        }
                    }
                    invalidate();
                    return true;
                }
                if (deckTouch) {
                    cardDrag = x - downX;
                    invalidate();
                    return true;
                }
                if (Math.abs(x - downX) > getWidth() * 0.06f) {
                    swiping = true;
                    handler.removeCallbacks(longPress);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(longPress);
                if (petDrag) {
                    petDrag = false;
                    petPress = false;
                    petReleaseAt = SystemClock.uptimeMillis();
                    if (petMoved) {
                        prefs.edit().putFloat("pet_x", petX).putFloat("pet_y", petY).apply();
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    } else {
                        // 轻点：跟你唠一句 + 换个姿势
                        DevInfo d = dev();
                        String[] touchPool = new String[]{
                                "嗯？有事说事。" + "（" + d.brief() + "）",
                                "在的！" + "（" + d.brief() + "）",
                                "哼，别乱戳本小姐。",
                                "戳我干嘛，上号去！",
                                "凡人，你唤醒了我。" + "（" + d.brief() + "）",
                                "唔…戳轻一点啦。",
                                "谁是大肥鱼啊！（尾鳍藏到身后）…叫就叫吧。",
                                "噗，别戳了，会漏水的。"};
                        int i = Math.max(0, Math.min(6, themeIndex));
                        String line;
                        if (i == 6) {
                            line = ((SystemClock.uptimeMillis() >> 11) & 1) == 0 ? touchPool[6] : touchPool[7];
                        } else if (i >= 5) {
                            line = touchPool[i];
                        } else if (i == 0 || i == 1 || i == 4) {
                            line = touchPool[i == 1 ? 1 : (i == 0 ? 0 : 4)];
                        } else if (i == 2) {
                            line = touchPool[2];
                        } else {
                            line = touchPool[3];
                        }
                        petTapAt = SystemClock.uptimeMillis();
                        petReleaseAt = 0;
                        playSoundEffect(android.view.SoundEffectConstants.CLICK);
                        petSay(line, 2);
                    }
                    pressIndex = -1;
                    pressedHit = null;
                    invalidate();
                    return true;
                }
                if (dragItem != null || draggingHostedId != null) {
                    if (dragItem != null) saveFreeItems();
                    if (draggingHostedId != null) refreshHosted();
                    boolean moved = itemMoved;
                    dragItem = null;
                    draggingHostedId = null;
                    resizing = false;
                    pressIndex = -1;
                    pressedHit = null;
                    if (moved) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    invalidate();
                    return true;
                }
                if (deckTouch) {
                    float dx = x - downX;
                    cardDrag = 0;
                    deckTouch = false;
                    if (Math.abs(dx) > getWidth() * 0.045f) {
                        deckSwipe(dx);
                    } else if (Math.abs(dx) < S(16) && Math.abs(y - downY) < S(16)) {
                        // 没滑动就是点卡片：照样把应用打开
                        int di = -1;
                        for (int i = 0; i < hits.size(); i++) {
                            RectF hr = hits.get(i).rect;
                            if (hr != null && hr.contains(x, y)) {
                                di = i;
                                break;
                            }
                        }
                        if (di >= 0 && !longFired) perform(hits.get(di));
                    }
                    pressIndex = -1;
                    pressedHit = null;
                    invalidate();
                    return true;
                }
                int idx = -1;
                for (int i = 0; i < hits.size(); i++) {
                    if (hits.get(i).rect.contains(x, y)) {
                        idx = i;
                        break;
                    }
                }
                if (swiping && !longFired) {
                    float dx = x - downX;
                    if (Math.abs(dx) > getWidth() * 0.08f) {
                        if (dx < 0) goDesk((deskPage + 1) % deskPageCount);
                        else goDesk((deskPage - 1 + deskPageCount) % deskPageCount);
                    }
                } else if (!longFired && idx >= 0) {
                    Hit h = hits.get(idx);
                    perform(h);
                }
                pressIndex = -1;
                pressedHit = null;
                dragItem = null;
                resizing = false;
                draggingHostedId = null;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                handler.removeCallbacks(longPress);
                pressIndex = -1;
                pressedHit = null;
                dragItem = null;
                resizing = false;
                draggingHostedId = null;
                deckTouch = false;
                cardDrag = 0;
                invalidate();
                return true;
            }
        }
        return super.onTouchEvent(ev);
    }

    private void perform(Hit h) {
        performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        switch (h.kind) {
            case Hit.APP:
                if (h.pkg != null) launch(h.pkg, false);
                break;
            case Hit.LAUNCH:
                launch(h.pkg, true);
                break;
            case Hit.PREV:
                if (page > 0) { page--; invalidate(); }
                break;
            case Hit.NEXT: {
                int pages = Math.max(1, (gridApps.size() + PER_PAGE - 1) / PER_PAGE);
                if (page < pages - 1) { page++; invalidate(); }
                break;
            }
            case Hit.DRAWER:
                start("com.bai.handheldreplica.AppDrawerActivity");
                break;
            case Hit.GREET: {
                // 换一句问候：AI 配了就让它写，没配就本地模板
                refreshGreetingByUser();
                break;
            }
            case Hit.GAMES:
                start("com.bai.handheldreplica.GameStatsActivity");
                break;
            case Hit.ARCADE:
                start("com.bai.handheldreplica.ArcadeActivity");
                break;
            case Hit.PIPDECK:
            case Hit.PIP_PICK:
                start("com.bai.handheldreplica.PipDeckActivity");
                break;
            case Hit.PIP_RESIZE: {
                // 组件大小五档随便换，位置仍旧不动
                final SharedPreferences sp = PipDeck.prefs(getContext());
                int size = (sp.getInt(PipDeck.K_SIZE, 1) + 1) % 5;
                int pos = sp.getInt(PipDeck.K_POS, 3);
                final String pkg = sp.getString(PipDeck.K_PKG, "");
                sp.edit().putInt(PipDeck.K_SIZE, size).apply();
                final int[] nb = PipDeck.bounds(getContext(), pos, size, getWidth(), getHeight());
                if (pkg != null && pkg.length() > 0) {
                    new Thread(new Runnable() {
                        public void run() {
                            PipDeck.place(getContext(), pkg, nb[0], nb[1], nb[2], nb[3]);
                        }
                    }).start();
                }
                toast("组件大小 · " + PipDeck.SIZE_NAMES[size]);
                invalidate();
                break;
            }
            case Hit.PIP_CLOSE: {
                final SharedPreferences sp = PipDeck.prefs(getContext());
                final String pkg = sp.getString(PipDeck.K_PKG, "");
                if (pkg != null && pkg.length() > 0) {
                    new Thread(new Runnable() {
                        public void run() {
                            PipDeck.close(getContext(), pkg);
                        }
                    }).start();
                    pipLive = false;
                    toast("已收掉 · " + sp.getString(PipDeck.K_LABEL, pkg));
                } else {
                    toast("这块还空着 · 点「挑应用」放进来");
                }
                break;
            }
            case Hit.AI:
                start("com.bai.handheldreplica.AiChatActivity");
                break;
            case Hit.SETTINGS:
                if ("tab1".equals(h.pkg)) {
                    toast("去「桌面」页看系统可启动应用数量；数量很小说明被系统限制了读取权限");
                    try {
                        Fx.tap(act);
                        act.startActivity(new Intent()
                                .setClassName(act.getPackageName(), "com.bai.handheldreplica.SettingsActivity")
                                .putExtra("tab", 1));
                    } catch (Throwable t) {
                        start("com.bai.handheldreplica.SettingsActivity");
                    }
                    break;
                }
                start("com.bai.handheldreplica.SettingsActivity");
                break;
            case Hit.EDIT:
                start("com.bai.handheldreplica.WorkspaceEditorActivity");
                break;
            case Hit.SKIN: {
                themeIndex = (themeIndex + 1) % HomeSkin.ALL.length;
                prefs.edit().putInt("gamer_theme", themeIndex).apply();
                skin = HomeSkin.get(themeIndex);
                gradCache.clear();
                posterColor.clear();
                customWall = null;
                loadWallpaper();
                toast("皮肤切换：" + skin.name);
                petBmp = null;
                petSay(petPick(2), 1);
                invalidate();
                break;
            }
            case Hit.SYSTEM_HOME: {
                toSystemHome();
                break;
            }
            case Hit.MERIT: {
                meritCount++;
                meritFloat = meritCount;
                meritTapAt = SystemClock.uptimeMillis();
                meritFloatAt = meritTapAt;
                prefs.edit().putInt("merit_count", meritCount).apply();
                performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                playKnock();
                if (meritCount % 5 == 0) petSay("功德 " + meritCount + " 了，再敲下去要上天。", 3);
                invalidate();
                break;
            }
            case Hit.NOTE:
                showNoteEditor();
                break;
            case Hit.FAV_SET:
                showFavoritesEditor();
                break;
            case Hit.PET:
                showPetMenu();
                break;
            case Hit.DECK_LAYOUT: {
                int target = "1".equals(h.pkg) ? 1 : 0;
                prefs.edit().putInt("deck_layout", target).apply();
                cardPos = 0;
                cardDrag = 0;
                cardAnimStart = 0;
                toast(target == 1 ? "布局二 · 组件台" : "布局一 · 应用卡组");
                petSay(target == 1 ? "组件台给你摆好了，常驻的那几块都在这页。" : "回卡组，继续翻你的收藏。", 1);
                invalidate();
                break;
            }
            case Hit.DECK_MODE: {
                boolean flat = !deckFlat();
                prefs.edit().putInt("deck_flat", flat ? 1 : 0).apply();
                cardPos = 0;
                toast(flat ? "组件台：平铺" : "组件台：堆叠");
                invalidate();
                break;
            }
            case Hit.DECK_ITEM:
                deckUse(h.arg);
                break;
            case Hit.PROFILE:
                showProfileMenu();
                break;
            case Hit.PAGENAV:
                goDesk((deskPage + 1) % deskPageCount);
                break;
            case Hit.PAGENAV_ADD: {
                if (deskPageCount >= 4) {
                    toast("最多 4 页");
                } else {
                    deskPageCount++;
                    prefs.edit().putInt("desk_page_count", deskPageCount).apply();
                    toast("新开第 " + deskPageCount + " 页");
                    goDesk(deskPageCount - 1);
                }
                break;
            }
            case Hit.PAGE_ADD:
                showAddPanel();
                break;
            case Hit.PAGE_EDIT:
                editMode = !editMode;
                dragItem = null;
                resizing = false;
                setHostedWidgetsVisible(deskPage > 0 && !editMode);
                toast(editMode ? "编辑模式：拖动摆放 / 右下角改大小" : "布局已保存");
                invalidate();
                break;
            case Hit.FREE_ITEM: {
                if (editMode) break;
                if (h.pkg != null && h.pkg.startsWith("g:")) break;
                int idx = h.arg;
                if (idx < 0 || idx >= freeItems.size()) break;
                FreeItem it = freeItems.get(idx);
                if ("a".equals(it.type)) {
                    launch(it.payload, false);
                } else {
                    String t = it.payload;
                    if ("note".equals(t)) showNoteEditor();
                    else if ("ai".equals(t)) start("com.bai.handheldreplica.AiChatActivity");
                    else if ("muyu".equals(t)) perform(new Hit(null, Hit.MERIT, null));
                    else if ("greet".equals(t)) showGreetingEditor();
                    else if ("clock".equals(t)) toast("当前时间已显示");
                    else if ("status".equals(t)) toast("实时性能采样已开启");
                }
                break;
            }
            case Hit.FREE_BLANK:
                toast("长按空白处可以添加元素");
                break;
            case Hit.PAGE_HOME:
                goDesk(0);
                break;
            case Hit.PAGE_ADDW: {
                try {
                    Intent i = new Intent();
                    i.setClassName(act.getPackageName(), "com.bai.handheldreplica.AppWidgetPickerActivity");
                    act.startActivity(i);
                } catch (Throwable t) {
                    toast("组件选择器打不开");
                }
                break;
            }
            case Hit.SLOT_EMPTY: {
                int slot = 0;
                try { slot = Integer.parseInt(h.pkg); } catch (Throwable ignore) {}
                showSlotMenu(slot);
                break;
            }
            default:
                break;
        }
    }

    /**
     * 一键切回原桌面：把原桌面重新设为默认主屏幕，然后跳过去。
     * 有 root 静默完成；没有 root 时打开系统「主屏幕应用」选择页等待一次确认。
     */
    private void toSystemHome() {
        try {
            HomeSwitcher.switchToOriginal(act);
        } catch (Throwable t) {
            toast("切换失败：" + t.getClass().getSimpleName());
        }
    }

    private void launch(String pkg, boolean force) {
        if (pkg == null || pkg.length() == 0) return;
        try {
            selectedPkg = pkg;
            prefs.edit().putString("selected_package", pkg).apply();
        } catch (Throwable ignore) {
        }
        try {
            final Intent i = act.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) {
                toast("应用不可直接启动：" + pkg);
                return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // 先给音效与启动动效，暖一小会儿再进应用，避免"啪一下就没了"
            Fx.launch(act);
            launchFxAt = SystemClock.uptimeMillis();
            // 直接启动：不再靠 postDelayed 兜一层，免得视图被回收时点卡片没反应
            try {
                act.startActivity(i);
                act.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            } catch (Throwable t) {
                toast("启动失败：" + t.getClass().getSimpleName());
            }
            // 宠物对用户的行为发表一句意见
            String nm = pkg;
            if (allApps != null) {
                for (AppEntry e : allApps) {
                    if (e.pkg.equals(pkg)) {
                        nm = labelOf(e);
                        break;
                    }
                }
            }
            int ti = Math.max(0, Math.min(6, themeIndex));
            String[] appLines = new String[]{
                    "「" + nm + "」开了，我在后台给你看着点。",
                    "「" + nm + "」启动！老板冲啊！！",
                    "哼，又开「" + nm + "」…行吧，本小姐陪你。",
                    "「" + nm + "」启动！干就完了！",
                    "「" + nm + "」的门已为你打开，凡人。",
                    "「" + nm + "」呀…我拿本子记一下。",
                    "「" + nm + "」走起～我先把手里的米饭放下。"};
            petSay(appLines[ti], 2);
        } catch (Throwable t) {
            toast("启动失败：" + t.getClass().getSimpleName());
        }
        invalidate();
    }

    private void start(String cls) {
        try {
            Fx.tap(act);
            act.startActivity(new Intent().setClassName(act.getPackageName(), cls));
        } catch (Throwable t) {
            toast("打不开：" + cls);
        }
    }

    // ================= 启动应用的闪光动效 =================
    private long launchFxAt;

    private void drawLaunchFx(Canvas c, long now) {
        if (launchFxAt == 0) return;
        float e = (now - launchFxAt) / 420f;
        if (e >= 1f) {
            launchFxAt = 0;
            return;
        }
        float w = getWidth(), h = getHeight();
        paint.setShader(null);
        // 1) 全屏白闪一下
        paint.setColor(HomeSkin.withAlpha(0xFFDFFFFF, (int) (64 * (1 - e))));
        c.drawRect(0, 0, w, h, paint);
        // 2) 一道横向能量扫过屏幕
        float sy = h * e;
        paint.setShader(new LinearGradient(0, sy - S(46), 0, sy + S(46),
                new int[]{0x00000000, HomeSkin.withAlpha(skin.hot, 0xAA), 0x00000000},
                null, Shader.TileMode.CLAMP));
        c.drawRect(0, sy - S(46), w, sy + S(46), paint);
        paint.setShader(null);
        // 3) 从中心扩散并淡出的光环
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(2.6f));
        paint.setColor(HomeSkin.withAlpha(skin.hot, (int) (190 * (1 - e))));
        c.drawCircle(w / 2f, h / 2f, S(110) + S(360) * e, paint);
        paint.setStyle(Paint.Style.FILL);
        postInvalidateDelayed(16);
    }

    // ================= 单个应用的自定义菜单 =================

    private void showAppMenu(final String pkg) {
        final AppEntry entry = findApp(pkg);
        final String[] items = {"设为主推作战", "更换图标 · 从图库选", "重命名", "恢复默认图标和名称", "查看应用信息"};

        final android.app.Dialog dlg = new android.app.Dialog(act);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) S(22);
        col.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xF00A141C);
        bg.setCornerRadius(S(18));
        bg.setStroke((int) S(1.6f), HomeSkin.withAlpha(skin.primary, 190));
        col.setBackground(bg);

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);

        Drawable d = iconOf(entry);
        if (d != null) {
            android.widget.ImageView iv = new android.widget.ImageView(act);
            iv.setImageDrawable(d);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams((int) S(46), (int) S(46));
            ilp.rightMargin = (int) S(12);
            head.addView(iv, ilp);
        }

        LinearLayout headText = new LinearLayout(act);
        headText.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(act);
        title.setText(labelOf(entry));
        title.setTextColor(skin.textMain);
        title.setTextSize(19);
        title.setTypeface(sansBold);
        headText.addView(title);
        TextView sub = new TextView(act);
        sub.setText("UNIT · " + pkg);
        sub.setTextColor(HomeSkin.withAlpha(skin.primary, 190));
        sub.setTextSize(9);
        sub.setTypeface(mono);
        headText.addView(sub);
        head.addView(headText, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(head);

        TextView gap = new TextView(act);
        gap.setText("");
        gap.setHeight((int) S(12));
        col.addView(gap);

        for (int i = 0; i < items.length; i++) {
            final int which = i;
            TextView row = new TextView(act);
            row.setText(items[i]);
            row.setTextColor(skin.textMain);
            row.setTextSize(16);
            row.setPadding((int) S(16), (int) S(12), (int) S(16), (int) S(12));
            android.graphics.drawable.GradientDrawable rb = new android.graphics.drawable.GradientDrawable();
            rb.setColor(0x14FFFFFF);
            rb.setCornerRadius(S(10));
            rb.setStroke((int) S(1f), 0x1FFFFFFF);
            row.setBackground(rb);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = (int) S(8);
            row.setLayoutParams(lp);
            row.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    dlg.dismiss();
                    switch (which) {
                        case 0: {
                            selectedPkg = pkg;
                            prefs.edit().putString("selected_package", pkg).apply();
                            toast("已设为主推：" + labelOf(entry));
                            invalidate();
                            break;
                        }
                        case 1: {
                            try {
                                act.startActivity(new Intent(act, IconPickActivity.class).putExtra("pkg", pkg));
                            } catch (Throwable t) {
                                toast("打不开图库");
                            }
                            break;
                        }
                        case 2:
                            showRenameDialog(pkg);
                            break;
                        case 3: {
                            prefs.edit().remove("icon_ov_" + pkg).remove("label_ov_" + pkg).apply();
                            iconOverride.remove(pkg);
                            toast("已恢复默认");
                            invalidate();
                            break;
                        }
                        default: {
                            try {
                                Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                                i.setData(android.net.Uri.parse("package:" + pkg));
                                act.startActivity(i);
                            } catch (Throwable t) {
                                toast("打不开应用信息");
                            }
                            break;
                        }
                    }
                }
            });
            col.addView(row);
        }

        dlg.setContentView(col);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            android.view.WindowManager.LayoutParams lp = dlg.getWindow().getAttributes();
            lp.width = (int) Math.min(getWidth() * 0.40f, S(500));
            dlg.getWindow().setAttributes(lp);
        }
        dlg.show();
    }

    private void showRenameDialog(final String pkg) {
        final AppEntry entry = findApp(pkg);
        final android.app.Dialog dlg = new android.app.Dialog(act);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) S(22);
        col.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xF00A141C);
        bg.setCornerRadius(S(18));
        bg.setStroke((int) S(1.6f), HomeSkin.withAlpha(skin.primary, 190));
        col.setBackground(bg);

        TextView title = new TextView(act);
        title.setText("重命名 · 作战单元");
        title.setTextColor(skin.textMain);
        title.setTextSize(18);
        title.setTypeface(sansBold);
        col.addView(title);

        TextView hint = new TextView(act);
        hint.setText("只改桌面上的显示名，不影响应用本身");
        hint.setTextColor(skin.textDim);
        hint.setTextSize(10);
        hint.setPadding(0, (int) S(4), 0, (int) S(12));
        col.addView(hint);

        final android.widget.EditText input = new android.widget.EditText(act);
        input.setSingleLine(true);
        input.setText(labelOf(entry));
        input.setSelection(input.getText().length());
        input.setTextColor(skin.textMain);
        input.setTextSize(17);
        input.setPadding((int) S(14), (int) S(10), (int) S(14), (int) S(10));
        android.graphics.drawable.GradientDrawable ib = new android.graphics.drawable.GradientDrawable();
        ib.setColor(0xFF0B1219);
        ib.setCornerRadius(S(10));
        ib.setStroke((int) S(1f), HomeSkin.withAlpha(skin.primary, 150));
        input.setBackground(ib);
        col.addView(input, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, (int) S(14), 0, 0);

        TextView cancel = new TextView(act);
        cancel.setText("取消");
        cancel.setTextSize(15);
        cancel.setGravity(android.view.Gravity.CENTER);
        cancel.setTextColor(skin.textMain);
        android.graphics.drawable.GradientDrawable cb = new android.graphics.drawable.GradientDrawable();
        cb.setColor(0x14FFFFFF);
        cb.setCornerRadius(S(10));
        cancel.setBackground(cb);
        cancel.setPadding(0, (int) S(10), 0, (int) S(10));
        cancel.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
        clp.rightMargin = (int) S(10);
        row.addView(cancel, clp);

        TextView save = new TextView(act);
        save.setText("保存");
        save.setTextSize(15);
        save.setGravity(android.view.Gravity.CENTER);
        save.setTypeface(sansBold);
        save.setTextColor(0xFF06121A);
        android.graphics.drawable.GradientDrawable sb = new android.graphics.drawable.GradientDrawable();
        sb.setColor(skin.primary);
        sb.setCornerRadius(S(10));
        save.setBackground(sb);
        save.setPadding(0, (int) S(10), 0, (int) S(10));
        save.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                String v2 = input.getText().toString().trim();
                if (v2.length() == 0) {
                    prefs.edit().remove("label_ov_" + pkg).apply();
                } else {
                    if (v2.length() > 16) v2 = v2.substring(0, 16);
                    prefs.edit().putString("label_ov_" + pkg, v2).apply();
                }
                dlg.dismiss();
                toast("名字改好了");
                invalidate();
            }
        });
        row.addView(save, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(row);

        dlg.setContentView(col);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            android.view.WindowManager.LayoutParams lp = dlg.getWindow().getAttributes();
            lp.width = (int) Math.min(getWidth() * 0.40f, S(500));
            dlg.getWindow().setAttributes(lp);
            dlg.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dlg.show();
    }

    private void showMenu() {
        final String[] items = {"桌面设置", "工作区布局编辑", "切换皮肤 · " + skin.name, "预览锁屏", "回到系统桌面"};
        final android.app.Dialog dlg = new android.app.Dialog(act);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) S(22);
        col.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xF00A141C);
        bg.setCornerRadius(S(18));
        bg.setStroke((int) S(1.6f), HomeSkin.withAlpha(skin.primary, 190));
        col.setBackground(bg);

        TextView title = new TextView(act);
        title.setText("星屿战术终端");
        title.setTextColor(skin.textMain);
        title.setTextSize(20);
        title.setTypeface(sansBold);
        title.setPadding(0, 0, 0, (int) S(10));
        col.addView(title);

        TextView sub = new TextView(act);
        sub.setText("LONG PRESS · 快捷指令");
        sub.setTextColor(HomeSkin.withAlpha(skin.primary, 200));
        sub.setTextSize(11);
        sub.setTypeface(mono);
        sub.setPadding(0, 0, 0, (int) S(14));
        col.addView(sub);

        for (int i = 0; i < items.length; i++) {
            final int which = i;
            TextView row = new TextView(act);
            row.setText(items[i]);
            row.setTextColor(skin.textMain);
            row.setTextSize(17);
            row.setPadding((int) S(16), (int) S(13), (int) S(16), (int) S(13));
            android.graphics.drawable.GradientDrawable rb = new android.graphics.drawable.GradientDrawable();
            rb.setColor(0x14FFFFFF);
            rb.setCornerRadius(S(10));
            rb.setStroke((int) S(1f), 0x1FFFFFFF);
            row.setBackground(rb);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = (int) S(8);
            row.setLayoutParams(lp);
            row.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    dlg.dismiss();
                    switch (which) {
                        case 0: start("com.bai.handheldreplica.SettingsActivity"); break;
                        case 1: start("com.bai.handheldreplica.WorkspaceEditorActivity"); break;
                        case 2: perform(new Hit(null, Hit.SKIN, null)); break;
                        case 3: start("com.bai.handheldreplica.LockScreenActivity"); break;
                        default:
                            toSystemHome();
                            break;
                    }
                }
            });
            col.addView(row);
        }

        dlg.setContentView(col);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            android.view.WindowManager.LayoutParams lp = dlg.getWindow().getAttributes();
            lp.width = (int) Math.min(getWidth() * 0.42f, S(520));
            dlg.getWindow().setAttributes(lp);
        }
        dlg.show();
    }

    // ================= 外设操控：手柄 / 键盘 / 摇杆 =================

    private int focusIdx = -1;
    private long focusAt = 0;
    private long keyFlashAt = 0;
    private String keyFlash = "";
    private long lastStickAt = 0;
    private String lastPeriph = "";

    private boolean padNavOn() {
        try {
            return prefs.getBoolean("pad_nav", true);
        } catch (Throwable t) {
            return true;
        }
    }

    private void flashKey(String label) {
        keyFlash = label;
        keyFlashAt = SystemClock.uptimeMillis();
        invalidate();
    }

    private ArrayList<Integer> focusables() {
        ArrayList<Integer> list = new ArrayList<Integer>();
        for (int i = 0; i < hits.size(); i++) {
            int k = hits.get(i).kind;
            RectF r = hits.get(i).rect;
            if (k == Hit.NONE || k == Hit.FREE_BLANK || r == null) continue;
            list.add(i);
        }
        return list;
    }

    private void moveFocus(int dx, int dy) {
        ArrayList<Integer> f = focusables();
        if (f.isEmpty()) return;
        boolean valid = focusIdx >= 0 && focusIdx < hits.size() && f.contains(focusIdx);
        if (!valid) {
            int first = f.get(0);
            for (int i = 0; i < f.size(); i++) {
                int k = hits.get(f.get(i)).kind;
                if (k == Hit.APP || k == Hit.LAUNCH || k == Hit.DECK_ITEM || k == Hit.DRAWER) {
                    first = f.get(i);
                    break;
                }
            }
            focusIdx = first;
            focusAt = SystemClock.uptimeMillis();
            playSoundEffect(android.view.SoundEffectConstants.CLICK);
            invalidate();
            return;
        }
        RectF cur = hits.get(focusIdx).rect;
        float cx0 = cur.centerX(), cy0 = cur.centerY();
        int best = -1;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < f.size(); i++) {
            int idx = f.get(i);
            if (idx == focusIdx) continue;
            RectF r = hits.get(idx).rect;
            float ddx = r.centerX() - cx0, ddy = r.centerY() - cy0;
            float along = dx != 0 ? ddx * dx : ddy * dy;
            if (along <= S(8)) continue;
            float side = Math.abs(dx != 0 ? ddy : ddx);
            float score = along + side * 2.4f;
            if (score < bestScore) {
                bestScore = score;
                best = idx;
            }
        }
        if (best >= 0) {
            focusIdx = best;
            focusAt = SystemClock.uptimeMillis();
            playSoundEffect(android.view.SoundEffectConstants.CLICK);
        }
        invalidate();
    }

    private void activateFocus() {
        if (focusIdx < 0 || focusIdx >= hits.size()) {
            ArrayList<Integer> f = focusables();
            if (f.isEmpty()) {
                flashKey("A · 抽屉");
                start("com.bai.handheldreplica.AppDrawerActivity");
                invalidate();
                return;
            }
            int first = f.get(0);
            for (int i = 0; i < f.size(); i++) {
                int k = hits.get(f.get(i)).kind;
                if (k == Hit.APP || k == Hit.LAUNCH || k == Hit.DECK_ITEM || k == Hit.DRAWER) {
                    first = f.get(i);
                    break;
                }
            }
            focusIdx = first;
        }
        Hit h = hits.get(focusIdx);
        flashKey("A · 确认");
        perform(h);
        invalidate();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (!padNavOn()) return super.onKeyDown(keyCode, e);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                moveFocus(0, -1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                moveFocus(0, 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                moveFocus(-1, 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                moveFocus(1, 0);
                return true;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                activateFocus();
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_DEL:
                flashKey("B · 退");
                if (focusIdx >= 0) {
                    focusIdx = -1;
                    invalidate();
                } else {
                    start("com.bai.handheldreplica.AppDrawerActivity");
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_PAGE_UP:
                flashKey("L1 · 上页");
                goDesk((deskPage - 1 + deskPageCount) % Math.max(1, deskPageCount));
                return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                flashKey("R1 · 下页");
                goDesk((deskPage + 1) % Math.max(1, deskPageCount));
                return true;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_MENU:
                flashKey("START · 抽屉");
                start("com.bai.handheldreplica.AppDrawerActivity");
                return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_BUTTON_Y:
                flashKey("Y · AI");
                start("com.bai.handheldreplica.AiChatActivity");
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
                flashKey("X · 设置");
                start("com.bai.handheldreplica.SettingsActivity");
                return true;
            case KeyEvent.KEYCODE_BUTTON_THUMBL:
            case KeyEvent.KEYCODE_TAB:
                flashKey("SKIN");
                perform(new Hit(new RectF(0, 0, 0, 0), Hit.SKIN, null));
                return true;
            case KeyEvent.KEYCODE_BUTTON_L2:
                flashKey("L2 · 木鱼");
                perform(new Hit(new RectF(0, 0, 0, 0), Hit.MERIT, null));
                return true;
            case KeyEvent.KEYCODE_BUTTON_R2:
                flashKey("R2 · 切桌面");
                toSystemHome();
                return true;
            default:
                break;
        }
        return super.onKeyDown(keyCode, e);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent e) {
        if (!padNavOn()) return super.onKeyUp(keyCode, e);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_BUTTON_Y:
                return true;
            default:
                break;
        }
        return super.onKeyUp(keyCode, e);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent ev) {
        if (!padNavOn()) return super.onGenericMotionEvent(ev);
        int src = ev.getSource();
        boolean stick = (src & InputDevice.SOURCE_JOYSTICK) != 0
                || (src & InputDevice.SOURCE_GAMEPAD) != 0;
        if (!stick || ev.getAction() != MotionEvent.ACTION_MOVE) {
            return super.onGenericMotionEvent(ev);
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastStickAt < 165) return true;
        float hx = ev.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hy = ev.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (Math.abs(hx) > 0.6f) {
            moveFocus(hx > 0 ? 1 : -1, 0);
            lastStickAt = now;
            return true;
        }
        if (Math.abs(hy) > 0.6f) {
            moveFocus(0, hy > 0 ? 1 : -1);
            lastStickAt = now;
            return true;
        }
        float ax = ev.getAxisValue(MotionEvent.AXIS_X);
        float ay = ev.getAxisValue(MotionEvent.AXIS_Y);
        if (Math.abs(ax) < 0.55f && Math.abs(ay) < 0.55f) return true;
        if (Math.abs(ax) >= Math.abs(ay)) moveFocus(ax > 0 ? 1 : -1, 0);
        else moveFocus(0, ay > 0 ? 1 : -1);
        lastStickAt = now;
        return true;
    }

    /** 焦点环：手柄/键盘导航时的霓虹高亮 */
    private void drawFocusRing(Canvas c, long now) {
        if (focusIdx < 0 || focusIdx >= hits.size()) return;
        if (now - focusAt > 9000) {
            focusIdx = -1;
            return;
        }
        RectF r = hits.get(focusIdx).rect;
        if (r == null || r.width() <= 0) return;
        RectF o = new RectF(r.left - S(6), r.top - S(6), r.right + S(6), r.bottom + S(6));
        float pulse = 0.5f + 0.5f * (float) Math.sin(now / 250f);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(2.4f));
        paint.setColor(HomeSkin.withAlpha(skin.primary, (int) (130 + 90 * pulse)));
        c.drawRoundRect(o, S(15), S(15), paint);
        float len = S(16);
        paint.setStrokeWidth(S(3.6f));
        paint.setColor(0xFFF2FBFF);
        c.drawLine(o.left, o.top, o.left + len, o.top, paint);
        c.drawLine(o.left, o.top, o.left, o.top + len, paint);
        c.drawLine(o.right, o.top, o.right - len, o.top, paint);
        c.drawLine(o.right, o.top, o.right, o.top + len, paint);
        c.drawLine(o.left, o.bottom, o.left + len, o.bottom, paint);
        c.drawLine(o.left, o.bottom, o.left, o.bottom - len, paint);
        c.drawLine(o.right, o.bottom, o.right - len, o.bottom, paint);
        c.drawLine(o.right, o.bottom, o.right, o.bottom - len, paint);
        paint.setStyle(Paint.Style.FILL);

        if (keyFlash.length() > 0 && now - keyFlashAt < 900) {
            textPaint.setTypeface(mono);
            textPaint.setTextSize(S(12));
            textPaint.setTextAlign(Paint.Align.LEFT);
            float tw = textPaint.measureText(keyFlash) + S(18);
            RectF chip = new RectF(o.left, o.top - S(24), o.left + tw, o.top - S(4));
            paint.setColor(HomeSkin.withAlpha(skin.primary, 235));
            c.drawRoundRect(chip, S(6), S(6), paint);
            textPaint.setColor(0xFF07131B);
            c.drawText(keyFlash, chip.left + S(9), chip.centerY() + S(4), textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    /** 背景：透视网格 + 数据流（赛博朋克底盘） */
    private void drawCyberGrid(Canvas c, float w, float h, long now) {
        if (skin.round) {
            // 樱花皮肤：不要网格、不要扫描光带、不要数据流，只留几道柔和弧线
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(S(1.2f));
            paint.setColor(HomeSkin.withAlpha(skin.secondary, 20));
            for (int i = 0; i < 3; i++) {
                float r = w * (0.32f + i * 0.16f);
                c.drawArc(new RectF(w * 0.16f - r, h * 1.02f - r, w * 0.16f + r, h * 1.02f + r),
                        -96, 88, false, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        float alpha = 44f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(S(1));
        paint.setColor(HomeSkin.withAlpha(skin.primary, (int) (alpha * 0.55f)));
        float gap = S(96);
        for (float x = 0; x <= w; x += gap) c.drawLine(x, 0, x, h, paint);
        for (float y = 0; y <= h; y += gap) c.drawLine(0, y, w, y, paint);
        // 横向扫光带
        float band = (now % 5200L) / 5200f;
        float by = band * h * 1.4f - h * 0.2f;
        paint.setShader(new LinearGradient(0, by - S(40), 0, by + S(40),
                new int[]{0x00000000, HomeSkin.withAlpha(skin.primary, (int) (alpha * 0.9f)), 0x00000000},
                null, Shader.TileMode.CLAMP));
        c.drawRect(0, by - S(40), w, by + S(40), paint);
        paint.setShader(null);
        // 竖直数据流
        textPaint.setTypeface(mono);
        textPaint.setTextSize(S(9));
        textPaint.setTextAlign(Paint.Align.LEFT);
        for (int i = 0; i < 6; i++) {
            float col = (w / 6f) * i + S(30);
            float off = ((now / 26f + i * 130f) % (h + S(200))) - S(100);
            textPaint.setColor(HomeSkin.withAlpha(skin.primary, (int) (alpha * 0.5f)));
            String hex = Integer.toHexString((int) ((now / 100 + i * 977) & 0xFFF)).toUpperCase();
            for (int k = 0; k < 4; k++) {
                c.drawText(hex + "·" + (k * 7 + i), col, off + k * S(15), textPaint);
            }
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.post(ticker);
        setFocusable(true);
        setFocusableInTouchMode(true);
        requestFocus();
        try {
            InputRig.init(act);
        } catch (Throwable ignore) {
        }
        try {
            new Thread(new Runnable() {
                public void run() {
                    try {
                        Priv.detect(act);
                    } catch (Throwable ignore) {
                    }
                }
            }).start();
        } catch (Throwable ignore) {
        }
        try {
            handler.removeCallbacks(takeOverTask);
            handler.postDelayed(takeOverTask, 900);
        } catch (Throwable ignore) {
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(longPress);
        handler.removeCallbacks(takeOverTask);
        try {
            act.unregisterReceiver(batteryRx);
        } catch (Throwable ignore) {
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        hits.clear();
    }

    // ================= 内部类 =================

    static class AppEntry {
        final String pkg;
        final String name;
        final Drawable icon;

        AppEntry(String pkg, String name, Drawable icon) {
            this.pkg = pkg;
            this.name = name;
            this.icon = icon;
        }
    }

    static class Hit {
        static final int NONE = 0, APP = 1, LAUNCH = 2, PREV = 3, NEXT = 4, DRAWER = 5,
                AI = 6, SETTINGS = 7, EDIT = 8, SKIN = 9, MERIT = 10, SYSTEM_HOME = 11,
                PROFILE = 12, PAGENAV = 13, PAGENAV_ADD = 14, SLOT_EMPTY = 15,
                PAGE_HOME = 16, PAGE_ADDW = 17, SLOT_APP = 18, NOTE = 19,
                FREE_ITEM = 20, FREE_RESIZE = 21, PAGE_ADD = 22, PAGE_EDIT = 23,
                FREE_BLANK = 24, FAV_SET = 25, PET = 26, DECK_LAYOUT = 27, DECK_MODE = 28,
                DECK_ITEM = 29, GREET = 30, GAMES = 31, ARCADE = 32, PIPDECK = 33,
                PIP_PICK = 34, PIP_MOVE = 35, PIP_CLOSE = 36, PIP_RESIZE = 37;
        final RectF rect;
        final int kind;
        final String pkg;
        final int arg;

        Hit(RectF rect, int kind, String pkg) {
            this(rect, kind, pkg, -1);
        }

        Hit(RectF rect, int kind, String pkg, int arg) {
            this.rect = rect;
            this.kind = kind;
            this.pkg = pkg;
            this.arg = arg;
        }
    }
}






































