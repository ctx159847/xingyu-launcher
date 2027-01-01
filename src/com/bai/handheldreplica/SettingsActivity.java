package com.bai.handheldreplica;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 星屿桌面 · 图形化分类设置中心
 * 六类分区：外观 / 桌面 / 手势与系统 / 性能 / AI 与语音 / 关于
 * 原设置页保留为「高级设置（原版）」入口。
 */
public class SettingsActivity extends Activity {

    private String appVer() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "1.19.0";
        }
    }


    static final String PREFS = "handheld_replica_prefs";
    static final int WALLPAPER_OPEN = 9001;

    private SharedPreferences prefs;
    private float density;

    // 主题强调色（与桌面主题一致）
    static final String[] THEME_NAME = {"深空默认", "Aurora 极光", "Gold 暗金", "Magma 熔岩", "Lumen 晨光", "Sakura 樱花", "大肥鱼"};
    static final int[] THEME_ACCENT = {0xFF58E0FF, 0xFF3FE0A0, 0xFFFFC24B, 0xFFFF6B4A, 0xFFFFA45C, 0xFFFF93BE, 0xFF4D8DFF};
    static final int[] THEME_ACCENT2 = {0xFF2E9BD8, 0xFF1F8F6A, 0xFFB8813A, 0xFFB23A26, 0xFFF79AC0, 0xFFC6A6FF, 0xFF2A4BC4};

    private int accent = 0xFF58E0FF;
    private int accent2 = 0xFF2E9BD8;

    private FrameLayout contentHost;
    private LinearLayout navColumn;
    private final List<View> navItems = new ArrayList<View>();
    private int currentTab = 0;

    private static final String[] TABS = {"外观", "桌面", "手势与系统", "性能", "AI 与语音", "关于", "外设 · 权限"};

    @Override
    protected void onCreate(android.os.Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;
        int theme = prefs.getInt("gamer_theme", 0);
        if (theme < 0 || theme >= THEME_ACCENT.length) theme = 0;
        accent = THEME_ACCENT[theme];
        accent2 = THEME_ACCENT2[theme];

        SystemBarsV2.apply(getWindow());

        build();
        int tab = 0;
        try {
            tab = getIntent().getIntExtra("tab", 0);
        } catch (Throwable t) {
            tab = 0;
        }
        if (tab < 0 || tab > 6) tab = 0;
        selectTab(tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 回到本页时刷新一次（主题 / 权限状态可能变化）
        selectTab(currentTab);
    }

    int dp(float v) {
        return (int) (v * density + 0.5f);
    }

    // ================= 框架 =================

    private void build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF070C14, 0xFF0C1622, 0xFF0A1220}));
        root.addView(new StarField(this), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(34), dp(18), dp(28), dp(10));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("星屿设置");
        title.setTextColor(0xFFEAF6FF);
        title.setTextSize(27);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        titles.addView(title);
        TextView sub = new TextView(this);
        sub.setText("分类图形化设置中心 · 星屿桌面 v" + appVer());
        sub.setTextColor(0xFF6F8697);
        sub.setTextSize(12);
        titles.addView(sub);
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView doneBtn = pillButton("完成", accent, 0xFF04212B, dp(88), dp(40));
        doneBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        top.addView(doneBtn);
        page.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // 主体：左侧分类 + 右侧内容
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setPadding(dp(24), 0, dp(24), dp(18));

        navColumn = new LinearLayout(this);
        navColumn.setOrientation(LinearLayout.VERTICAL);
        navColumn.setPadding(dp(6), dp(4), dp(6), dp(4));
        body.addView(navColumn, new LinearLayout.LayoutParams(dp(176), -1));

        contentHost = new FrameLayout(this);
        LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(0, -1, 1f);
        hostLp.leftMargin = dp(14);
        body.addView(contentHost, hostLp);

        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        for (int i = 0; i < TABS.length; i++) {
            navColumn.addView(buildNavItem(i));
        }

        setContentView(root);
    }

    private View buildNavItem(final int index) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(12), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        item.setLayoutParams(lp);
        item.setBackground(navBg(false));

        GlyphView g = new GlyphView(this, index, 0xFF8FA6B5);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(26), dp(26));
        glp.rightMargin = dp(12);
        item.addView(g, glp);

        TextView tv = new TextView(this);
        tv.setText(TABS[index]);
        tv.setTextSize(14);
        tv.setTextColor(0xFF9FB3C2);
        item.addView(tv);

        item.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                selectTab(index);
            }
        });
        navItems.add(item);
        return item;
    }

    private Drawable navBg(boolean active) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                active ? new int[]{(accent & 0x00FFFFFF) | 0x33000000, 0x00000000}
                        : new int[]{0x00000000, 0x00000000});
        d.setCornerRadius(dp(14));
        if (active) d.setStroke(dp(1), (accent & 0x00FFFFFF) | 0x66000000);
        return d;
    }

    private void selectTab(int index) {
        currentTab = index;
        for (int i = 0; i < navItems.size(); i++) {
            View item = navItems.get(i);
            boolean active = i == index;
            item.setBackground(navBg(active));
            LinearLayout row = (LinearLayout) item;
            View icon = row.getChildAt(0);
            if (icon instanceof GlyphView) ((GlyphView) icon).setColor(active ? accent : 0xFF8FA6B5);
            TextView tv = (TextView) row.getChildAt(1);
            tv.setTextColor(active ? 0xFFFFFFFF : 0xFF9FB3C2);
            tv.setTypeface(tv.getTypeface(), active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
        contentHost.removeAllViews();
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(4), 0, dp(8), dp(8));
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        contentHost.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        switch (index) {
            case 0: buildAppearance(col); break;
            case 1: buildDesktop(col); break;
            case 2: buildGesture(col); break;
            case 3: buildPerf(col); break;
            case 4: buildAi(col); break;
            case 5: buildAbout(col); break;
            default: buildDevice(col); break;
        }
    }

    // ================= 卡片与控件 =================

    private LinearLayout card(LinearLayout parent, int glyph, String title, String desc) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(15), dp(18), dp(15));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xE6172330, 0xE60E1721});
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0xFF203542);
        box.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        parent.addView(box, lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        GlyphView g = new GlyphView(this, glyph, accent);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(24), dp(24));
        glp.rightMargin = dp(10);
        head.addView(g, glp);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(0xFFF2FAFF);
        tv.setTextSize(18);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        head.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(head);

        if (desc != null) {
            TextView d = new TextView(this);
            d.setText(desc);
            d.setTextColor(0xFF7E93A2);
            d.setTextSize(11.5f);
            d.setPadding(0, dp(6), 0, dp(2));
            box.addView(d);
        }
        return box;
    }

    private void divider(LinearLayout box) {
        View v = new View(this);
        v.setBackgroundColor(0xFF17262F);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        box.addView(v, lp);
    }

    private View rowToggle(String title, String sub, boolean value, final BoolSetter setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFDCEBF4);
        t.setTextSize(14.5f);
        texts.addView(t);
        if (sub != null) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextColor(0xFF6E8493);
            s.setTextSize(10.5f);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        final ToggleView tg = new ToggleView(this, accent);
        tg.setChecked(value);
        tg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean nv = !tg.isChecked();
                tg.setChecked(nv);
                setter.set(nv);
            }
        });
        row.addView(tg, new LinearLayout.LayoutParams(dp(46), dp(26)));
        return row;
    }

    private View rowSlider(String title, final String unit, int max, int cur, final IntSetter setter) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(8), 0, dp(4));

        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFDCEBF4);
        t.setTextSize(14.5f);
        line.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView val = new TextView(this);
        val.setText(cur + unit);
        val.setTextColor(accent);
        val.setTextSize(13);
        val.setTypeface(val.getTypeface(), android.graphics.Typeface.BOLD);
        line.addView(val);
        col.addView(line);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgress(Math.max(0, Math.min(max, cur)));
        sb.setPadding(dp(2), dp(8), dp(2), dp(8));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                val.setText(p + unit);
                if (fromUser) setter.set(p);
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        col.addView(sb, new LinearLayout.LayoutParams(-1, -2));
        return col;
    }

    private View rowInput(String title, String hint, String value, final boolean secret, final StringSetter setter) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(8), 0, dp(6));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFDCEBF4);
        t.setTextSize(14.5f);
        col.addView(t);

        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(value == null ? "" : value);
        et.setTextColor(0xFFEAF6FF);
        et.setHintTextColor(0xFF51697A);
        et.setTextSize(13.5f);
        et.setSingleLine(true);
        et.setInputType(secret
                ? android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                : android.text.InputType.TYPE_CLASS_TEXT);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0B141C);
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), 0xFF22394A);
        et.setBackground(bg);
        et.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(7);
        col.addView(et, lp);
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                setter.set(s.toString());
            }
        });
        return col;
    }

    private LinearLayout buttonRow(boolean wrap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(wrap ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(8), 0, 0);
        return row;
    }

    private TextView actionButton(String label, boolean primary, final Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(9), dp(14), dp(9));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                primary ? new int[]{accent, accent2} : new int[]{0xFF17262F, 0xFF101B25});
        bg.setCornerRadius(dp(11));
        if (!primary) bg.setStroke(dp(1), 0xFF2A4354);
        tv.setBackground(bg);
        tv.setTextColor(primary ? 0xFF04212B : 0xFFCFE2EE);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onClick.run();
            }
        });
        return tv;
    }

    private TextView pillButton(String label, int color, int textColor, int w, int h) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(14);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(textColor);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{color, accent2});
        bg.setCornerRadius(h / 2f);
        tv.setBackground(bg);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setLayoutParams(new LinearLayout.LayoutParams(w, h));
        return tv;
    }

    // ================= ① 外观 =================

    private void buildAppearance(LinearLayout col) {
        LinearLayout themes = card(col, 7, "主题皮肤", "七套配色一起改桌面强调色、卡片和轨道光弧，点了立刻生效。");
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(chips);
        int cur = prefs.getInt("gamer_theme", 0);
        for (int i = 0; i < THEME_NAME.length; i++) {
            chips.addView(themeChip(i, i == cur));
        }
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(10);
        themes.addView(hs, hlp);

        LinearLayout wall = card(col, 6, "桌面壁纸", "壁纸可选相册里的图，也能滚回默认壁纸；文件存在应用私有目录，相册删了也不影响。");
        TextView status = new TextView(this);
        status.setText(wallpaperStatus());
        status.setTextColor(accent);
        status.setTextSize(12.5f);
        wall.addView(status);
        LinearLayout wr = buttonRow(false);
        TextView pick = actionButton("从相册选择壁纸", true, new Runnable() {
            public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("image/*");
                    startActivityForResult(i, WALLPAPER_OPEN);
                } catch (Exception e) {
                    toast("没有可用的相册或文件选择器");
                }
            }
        });
        wr.addView(pick);
        TextView reset = actionButton("恢复默认壁纸", false, new Runnable() {
            public void run() {
                File f = new File(getFilesDir(), "custom_wallpaper.png");
                if (f.exists()) f.delete();
                toast("已恢复星屿原创默认壁纸");
                selectTab(0);
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, -2);
        rlp.leftMargin = dp(10);
        wr.addView(reset, rlp);
        wall.addView(wr);

        LinearLayout anim = card(col, 1, "切换应用动画", "选中图标后新图标放大回弹、旧图标淡出，文字横向滑入。关闭后立即切换。");
        anim.addView(rowToggle("启用切换应用动画", null, prefs.getBoolean("anim_enabled", true), new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("anim_enabled", v).apply();
            }
        }));
        divider(anim);
        anim.addView(rowSlider("动画时长", " ms", 600, prefs.getInt("anim_duration_ms", 260), new IntSetter() {
            public void set(int v) {
                prefs.edit().putInt("anim_duration_ms", Math.max(100, v)).apply();
            }
        }));

        LinearLayout snd = card(col, 1, "切换音效", "界面音效是本应用合成的：点应用一声轻响，开应用一段上升音阶。");
        snd.addView(rowToggle("启用切换应用音效", null, prefs.getBoolean("sound_enabled", true), new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("sound_enabled", v).apply();
            }
        }));
        divider(snd);
        snd.addView(rowSlider("音效音量", " %", 100, (int) (prefs.getFloat("sound_volume", 0.9f) * 100), new IntSetter() {
            public void set(int v) {
                prefs.edit().putFloat("sound_volume", v / 100f).apply();
            }
        }));

        LinearLayout greet = card(col, 4, "顶部问候语", "显示在桌面最上方，点这句话就进星屿 AI。");
        greet.addView(rowInput("问候语文字", "例如：晚上好，星屿", prefs.getString("top_greeting", ""), false, new StringSetter() {
            public void set(String v) {
                prefs.edit().putString("top_greeting", v).apply();
            }
        }));
    }

    private View themeChip(final int index, boolean selected) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{THEME_ACCENT[index], THEME_ACCENT2[index]});
        bg.setCornerRadius(dp(12));
        if (selected) bg.setStroke(dp(2), 0xFFFFFFFF);
        box.setBackground(bg);

        TextView name = new TextView(this);
        name.setText(THEME_NAME[index]);
        name.setTextColor(0xFF06131A);
        name.setTextSize(10.5f);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        box.addView(name);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(104), dp(44));
        lp.rightMargin = dp(7);
        box.setLayoutParams(lp);
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt("gamer_theme", index).apply();
                int t = index;
                accent = THEME_ACCENT[t];
                accent2 = THEME_ACCENT2[t];
                toast("已切换主题：" + THEME_NAME[t]);
                selectTab(0);
            }
        });
        return box;
    }

    private String wallpaperStatus() {
        File f = new File(getFilesDir(), "custom_wallpaper.png");
        return f.exists() ? "当前：自定义相册壁纸（已保存）" : "当前：星屿原创默认壁纸";
    }

    // ================= ② 桌面 =================

    private void buildDesktop(LinearLayout col) {
        LinearLayout pages = card(col, 1, "桌面页数", "第 1 页是战术主页；第 2 页起是自由画布，可自由拖动摆放与改大小。这里决定总共开几页。");
        LinearLayout pr = buttonRow(false);
        final int curCount = Math.max(1, Math.min(4, prefs.getInt("desk_page_count", 2)));
        for (int i = 1; i <= 4; i++) {
            final int n = i;
            TextView b = actionButton(i == 1 ? "只要主页" : (i + " 页"), i == curCount, new Runnable() {
                public void run() {
                    prefs.edit().putInt("desk_page_count", n).apply();
                    int dp2 = prefs.getInt("desk_page", 0);
                    if (dp2 > n - 1) prefs.edit().putInt("desk_page", n - 1).apply();
                    toast(n == 1 ? "已设为只有第 1 页" : ("已启用 " + n + " 页"));
                    selectTab(1);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 1) lp.leftMargin = dp(8);
            pr.addView(b, lp);
        }
        pages.addView(pr);

        // 默认桌面接管
        LinearLayout homeCard = card(col, 1, "默认桌面 · 接管开关",
                "星屿平时就是普通应用；把系统默认主屏幕设成它，按 Home 才会回到这里。"
                        + "默认不再「一碰图标就抢回来」——切回原桌面就是切走，要回来点这里。");
        homeCard.addView(rowToggle("回到星屿时自动接管默认桌面",
                "关着的时候，切回原桌面再点星屿图标进来，默认主屏幕仍是原桌面",
                prefs.getBoolean("auto_home_takeover", false), new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putBoolean("auto_home_takeover", v).apply();
                        toast(v ? "已开 · 下次进星屿会接管默认桌面" : "已关 · 不再自动抢默认桌面");
                    }
                }));
        LinearLayout hbtn = buttonRow(false);
        hbtn.addView(actionButton("设为默认桌面", false, new Runnable() {
            public void run() {
                if (HomeSwitcher.isSelfHome(SettingsActivity.this)) {
                    toast("现在就是默认桌面");
                    return;
                }
                HomeSwitcher.forceTakeOver(SettingsActivity.this);
            }
        }), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView origName = new TextView(this);
        String oh = HomeSwitcher.originalHome(this);
        origName.setText("原桌面：" + (oh == null || oh.length() == 0 ? "未找到其他桌面" : oh)
                + "\n当前默认：" + HomeSwitcher.currentHome(this));
        origName.setTextColor(0xFF6E8493);
        origName.setTextSize(10.5f);
        origName.setPadding(0, dp(8), 0, dp(6));
        origName.setLineSpacing(dp(3), 1f);
        homeCard.addView(origName);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, -2, 1f);
        hlp.leftMargin = dp(8);
        hbtn.addView(actionButton("切回原桌面", false, new Runnable() {
            public void run() {
                HomeSwitcher.switchToOriginal(SettingsActivity.this);
                toast("已切回原桌面 · 之后不会再被自动抢回");
            }
        }), hlp);
        homeCard.addView(hbtn);

        // 桌面画中画
        LinearLayout deck = card(col, 3, "桌面画中画 · 固定槽位",
                "在桌面这层挖一块槽位，把别的应用 —— 地图、视频、挂机游戏 —— 开进去实时跑画面；"
                        + "窗口停在你选的位置，能换大小、一键铺满、收回或关掉。走的是系统自由窗口，要 ROOT 或 Shizuku 通道。");
        deck.addView(actionButton("打开桌面画中画", true, new Runnable() {
            public void run() {
                startActivity(new Intent(SettingsActivity.this, PipDeckActivity.class));
            }
        }));
        TextView deckNote = new TextView(this);
        deckNote.setText("现在通道：" + Priv.modeTag() + " · " + Priv.detail
                + "\n没通道也能进去挑应用，只是点下去开不起来；通道在「外设·权限」页打通。");
        deckNote.setTextColor(0xFF6E8493);
        deckNote.setTextSize(10.5f);
        deckNote.setPadding(0, dp(8), 0, 0);
        deckNote.setLineSpacing(dp(3), 1f);
        deck.addView(deckNote);

        // 第二页起 · 信息浮窗
        LinearLayout pip = card(col, 2, "信息浮窗 · 桌面信息卡（旧版画中画）",
                "把自由画布页（第 2 页起）上的常驻内容 —— 时间、日期、收藏应用 —— 做成一块可拖动的浮窗，"
                        + "在任何应用上层都能看到；点浮窗右上角 ◉ 收成小球，点小球恢复。");
        pip.addView(rowToggle("开启画中画悬浮窗", "需要「显示在其他应用上层」权限；位置可拖动，会自动记住",
                prefs.getBoolean("pip_page_on", false), new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putBoolean("pip_page_on", v).apply();
                        if (v) {
                            if (!canOverlay()) {
                                toast("先给「显示在其他应用上层」权限，再回来打开");
                                openOverlaySettings();
                                prefs.edit().putBoolean("pip_page_on", false).apply();
                                selectTab(1);
                                return;
                            }
                            PagePipService.start(SettingsActivity.this);
                            toast("画中画已开启 · 可拖动、可收成小球");
                        } else {
                            PagePipService.stop(SettingsActivity.this);
                            toast("画中画已关闭");
                        }
                    }
                }));
        LinearLayout pipRow = buttonRow(true);
        pipRow.addView(actionButton("悬浮窗权限", false, new Runnable() {
            public void run() {
                openOverlaySettings();
            }
        }));
        pipRow.addView(actionButton("立即显示一次", false, new Runnable() {
            public void run() {
                if (!canOverlay()) {
                    toast("先开「显示在其他应用上层」权限");
                    openOverlaySettings();
                    return;
                }
                PagePipService.start(SettingsActivity.this);
                toast("画中画已显示 · 回到桌面查看");
            }
        }));
        pip.addView(pipRow);
        TextView pipNote = new TextView(this);
        pipNote.setText("画中画只对第 2 页起的自由画布页生效 —— 那几页本来就是可自由摆放的组件区；"
                + "第 1 页是战术主页，保持全屏，不进画中画。");
        pipNote.setTextColor(0xFF6E8493);
        pipNote.setTextSize(10.5f);
        pipNote.setPadding(0, dp(8), 0, 0);
        pipNote.setLineSpacing(dp(3), 1f);
        pip.addView(pipNote);

        LinearLayout style = card(col, 5, "主页图标样式", "图标格子是把应用平铺成一格一格；卡片样式是一叠可左右滑动的海报卡，每个应用会用自己的图标配色生成海报底图。");
        style.addView(rowToggle("使用卡片（堆叠海报）样式", "关闭则回到图标格子；也可在桌面长按空白处随时切换",
                prefs.getInt("grid_style", 0) == 1, new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putInt("grid_style", v ? 1 : 0).apply();
                        toast(v ? "主页已切成卡片样式" : "主页已切成图标样式");
                    }
                }));

        LinearLayout pet = card(col, 4, "桌面宠物小人", "五个角色各有 Q 版小人站在桌面上。没人碰的时候自己演：招手、跳、晃两下，偶尔开口说句人设台词；点一下有压扁回弹和涟漪，按住能拖到任意位置。");
        pet.addView(rowToggle("显示桌面宠物", "关掉后桌面更干净，随时可再打开",
                prefs.getBoolean("pet_on", true), new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putBoolean("pet_on", v).apply();
                        toast(v ? "宠物已回到桌面" : "宠物先藏起来了");
                    }
                }));
        divider(pet);
        pet.addView(rowToggle("宠物用大一号", "需要更醒目的站桩时打开",
                prefs.getFloat("pet_scale", 1f) > 1.2f, new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putFloat("pet_scale", v ? 1.45f : 1f).apply();
                        toast(v ? "宠物放大一档" : "宠物回到标准大小");
                    }
                }));
        divider(pet);
        LinearLayout petRow = buttonRow(false);
        petRow.addView(actionButton("宠物回到默认位置", true, new Runnable() {
            public void run() {
                prefs.edit().putFloat("pet_x", 880f).putFloat("pet_y", 838f).apply();
                toast("宠物已站回底栏中间");
            }
        }));
        TextView petAsk = actionButton("让它说句话", false, new Runnable() {
            public void run() {
                prefs.edit().putLong("pet_talk_ping", System.currentTimeMillis()).apply();
                toast("回到桌面它就会开口");
            }
        });
        LinearLayout.LayoutParams plpx = new LinearLayout.LayoutParams(-2, -2);
        plpx.leftMargin = dp(10);
        petRow.addView(petAsk, plpx);
        pet.addView(petRow);

        LinearLayout music = card(col, 3, "音乐跟唱 \u00b7 \u8ddf\u7740\u5531", "\u68c0\u6d4b\u5230\u624b\u673a\u5728\u653e\u6b4c\uff0c\u5ba0\u7269\u4f1a\u8ddf\u7740\u8282\u62cd\u6447\uff1b\u80fd\u627e\u5230\u6b4c\u8bcd\u65f6\uff0c\u4f1a\u4e00\u53e5\u4e00\u53e5\u8ddf\u7740\u5531\uff0c\u5634\u4e0a\u540c\u6b65\u3002\u9700\u8981\u5148\u7ed9\u5b83\u300c\u901a\u77e5\u4f7f\u7528\u6743\u300d\u3002");
        music.addView(rowToggle("\u5f00\u542f\u97f3\u4e50\u8ddf\u5531", "\u5173\u6389\u540e\u5ba0\u7269\u5bf9\u97f3\u4e50\u4e0d\u518d\u6709\u53cd\u5e94",
                prefs.getBoolean("pet_music", true), new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putBoolean("pet_music", v).apply();
                    }
                }));
        divider(music);
        TextView mstate = new TextView(this);
        mstate.setText(musicStatus());
        mstate.setTextColor(accent);
        mstate.setTextSize(12);
        mstate.setPadding(0, dp(6), 0, dp(8));
        music.addView(mstate);
        LinearLayout mrow = buttonRow(false);
        mrow.addView(actionButton(MusicWatcher.enabled(this) ? "\u901a\u77e5\u4f7f\u7528\u6743\u5df2\u5f00" : "\u53bb\u5f00\u901a\u77e5\u4f7f\u7528\u6743", true, new Runnable() {
            public void run() {
                openNotifyAccess();
            }
        }));
        TextView mtest = actionButton("\u8bd5\u5531\uff08\u6f14\u793a\uff09", false, new Runnable() {
            public void run() {
                prefs.edit().putLong("pet_demo_at", System.currentTimeMillis()).apply();
                MusicWatcher.testFetch("\u8d77\u98ce\u4e86", "\u4e70\u8fa3\u6912\u4e5f\u7528\u5238");
                toast("\u56de\u684c\u9762\u770b\u5b83\u8ddf\u5531\uff1a\u6b4c\u8bcd\u80fd\u62c9\u5230\u5c31\u7528\u771f\u7684\uff0c\u62c9\u4e0d\u5230\u5c31\u5531\u5185\u7f6e\u6f14\u793a\u6b4c\u8bcd");
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, -2);
        mlp.leftMargin = dp(10);
        mrow.addView(mtest, mlp);
        music.addView(mrow);

        LinearLayout wg = card(col, 1, "桌面组件开关", "控制哪类卡片可以进入中间工作区；布局顺序与大小在编辑器里调整。");
        String[][] ws = {
                {"widget_clock", "时钟与电量卡片"},
                {"widget_note", "今日便签"},
                {"widget_perf", "性能 HUD 卡片"},
                {"widget_ai", "星屿 AI 卡片"},
                {"widget_meme", "赛博电子木鱼"},
        };
        for (int i = 0; i < ws.length; i++) {
            final String key = ws[i][0];
            if (i > 0) divider(wg);
            wg.addView(rowToggle(ws[i][1], null, prefs.getBoolean(key, true), new BoolSetter() {
                public void set(boolean v) {
                    prefs.edit().putBoolean(key, v).apply();
                }
            }));
        }
        LinearLayout wb = buttonRow(false);
        wb.addView(actionButton("打开工作区编辑器", true, new Runnable() {
            public void run() {
                startActivity(new Intent().setClassName(getPackageName(), "com.bai.handheldreplica.WorkspaceEditorActivity"));
            }
        }));
        TextView drawer = actionButton("打开应用抽屉", false, new Runnable() {
            public void run() {
                startActivity(new Intent().setClassName(getPackageName(), "com.bai.handheldreplica.AppDrawerActivity"));
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.leftMargin = dp(10);
        wb.addView(drawer, dlp);
        wg.addView(wb);

        LinearLayout fav = card(col, 1, "收藏与中间快捷方式", "勾选“收藏”进入左下角分组；勾选“中间”进入桌面中间工作区，数量不限。");
        TextView count = new TextView(this);
        Set<String> favSet = prefs.getStringSet("favorites", new HashSet<String>());
        Set<String> midSet = prefs.getStringSet("shortcuts", new HashSet<String>());
        count.setText("已收藏 " + favSet.size() + " 个 · 中间 " + midSet.size()
                + " 个 · 系统可启动应用 " + launcherCount() + " 个");
        count.setTextColor(accent);
        count.setTextSize(12);
        count.setPadding(0, dp(4), 0, dp(6));
        fav.addView(count);
        int lc = launcherCount();
        if (lc < 5) {
            TextView warn = new TextView(this);
            warn.setText("只读到 " + lc + " 个应用 —— 桌面大卡片会因此变少甚至空掉。"
                    + "这台机器可能限制了「读取已安装应用」：去系统设置 → 应用 → 星屿桌面 → 其他权限，"
                    + "把「应用列表 / 已安装应用」打开，再回桌面下拉刷新。");
            warn.setTextColor(0xFFFFA36C);
            warn.setTextSize(11);
            warn.setPadding(0, 0, 0, dp(6));
            fav.addView(warn);
        }
        fav.addView(appPickerList(favSet, midSet));
    }

    /** 当前能查到的可启动应用数量，用来判断「卡片变少/消失」是不是应用列表被系统限制了 */
    private int launcherCount() {
        try {
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            java.util.List<android.content.pm.ResolveInfo> rs = getPackageManager()
                    .queryIntentActivities(main, 0);
            return rs == null ? 0 : rs.size();
        } catch (Throwable t) {
            return 0;
        }
    }

    private View appPickerList(final Set<String> favSet, final Set<String> midSet) {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(true);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);

        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> rs = pm.queryIntentActivities(main, 0);
        Collections.sort(rs, new Comparator<ResolveInfo>() {
            public int compare(ResolveInfo a, ResolveInfo b) {
                return a.loadLabel(SettingsActivity.this.getPackageManager()).toString()
                        .compareToIgnoreCase(b.loadLabel(SettingsActivity.this.getPackageManager()).toString());
            }
        });
        int shown = 0;
        for (final ResolveInfo ri : rs) {
            if (shown >= 60) break;
            final String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(5), 0, dp(5));

            ImageView icon = new ImageView(this);
            try {
                icon.setImageDrawable(ri.loadIcon(pm));
            } catch (Exception ignore) { }
            row.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));

            TextView name = new TextView(this);
            name.setText(ri.loadLabel(pm));
            name.setTextColor(0xFFD6E6F0);
            name.setTextSize(12.5f);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1f);
            nlp.leftMargin = dp(9);
            row.addView(name, nlp);

            row.addView(setChip("收藏", favSet.contains(pkg), new ChipToggle() {
                public void onToggle(boolean on) {
                    Set<String> s = new HashSet<String>(prefs.getStringSet("favorites", new HashSet<String>()));
                    if (on) s.add(pkg); else s.remove(pkg);
                    prefs.edit().putStringSet("favorites", s).apply();
                    refreshFav(midSet);
                }
            }));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, -2);
            mlp.leftMargin = dp(8);
            row.addView(setChip("中间", midSet.contains(pkg), new ChipToggle() {
                public void onToggle(boolean on) {
                    Set<String> s = new HashSet<String>(prefs.getStringSet("shortcuts", new HashSet<String>()));
                    if (on) s.add(pkg); else s.remove(pkg);
                    prefs.edit().putStringSet("shortcuts", s).apply();
                }
            }), mlp);

            list.addView(row);
            shown++;
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(268));
        lp.topMargin = dp(4);
        sv.setLayoutParams(lp);
        return sv;
    }

    private void refreshFav(Set<String> midSet) { }

    private TextView setChip(String label, boolean on, final ChipToggle toggle) {
        final TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(11.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(10), dp(5), dp(10), dp(5));
        final boolean[] state = {on};
        applyChip(tv, state[0]);
        tv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                state[0] = !state[0];
                applyChip(tv, state[0]);
                toggle.onToggle(state[0]);
            }
        });
        return tv;
    }

    private void applyChip(TextView tv, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        if (on) {
            bg.setColor((accent & 0x00FFFFFF) | 0x33000000);
            bg.setStroke(dp(1), accent);
            tv.setTextColor(accent);
        } else {
            bg.setColor(0xFF101B25);
            bg.setStroke(dp(1), 0xFF24384A);
            tv.setTextColor(0xFF7E93A2);
        }
        tv.setBackground(bg);
    }

    // ================= ③ 手势与系统 =================

    private void buildGesture(LinearLayout col) {
        LinearLayout g = card(col, 2, "全面屏手势", "这个开关会真的切换系统导航方式（要 Shizuku 或 root 通道）；"
                + "HyperOS 的全面屏手势只认系统桌面，所以把星屿设成默认桌面后建议用三键。"
                + "星屿启动时不会再偷偷改系统导航，切换只发生在你点开关或按钮的这一刻。");
        boolean gestureOn = prefs.getBoolean("star_nav_gesture", true);
        g.addView(rowToggle("使用全面屏手势导航", "关闭则切回三键导航（第三方桌面下更稳）", gestureOn, new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("star_nav_gesture", v)
                        .putBoolean("auto_hide_system_bars", false).apply();
                callSystemBars(v);
                applyNav(v ? 2 : 0, v ? "gestural" : "threebutton", null, null);
                toast(v ? "正在切全面屏手势；回桌面后生效" : "正在切三键导航；回桌面看底部三键");
            }
        }));
        divider(g);
        g.addView(rowToggle("自动隐藏状态栏", "只影响顶部状态栏；底部导航栏永远保留，否则三键会被一起藏掉", prefs.getBoolean("auto_hide_system_bars", true), new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("auto_hide_system_bars", v).apply();
                SystemBarsV2.apply(getWindow());
            }
        }));

        LinearLayout nav = card(col, 2, "系统导航 · 三键/手势修复",
                "HyperOS / MIUI 的手势归属判断是硬编码的：全面屏手势只认系统桌面，"
                + "把星屿设成默认桌面后，系统会弹「非系统桌面无法使用全面屏手势」并把手势降级。"
                + "下面这条通道走系统自己的 overlay「独占启用」，改完会回读真实状态；"
                + "如果之前把导航栏切没了，用「恢复三键」把它救回来。");
        final TextView navNow = new TextView(this);
        navNow.setTextSize(12);
        navNow.setTextColor(accent);
        navNow.setPadding(0, dp(6), 0, dp(4));
        navNow.setText("当前系统导航：" + navModeName());
        nav.addView(navNow);

        final TextView navDiag = new TextView(this);
        navDiag.setTextSize(10);
        navDiag.setTextColor(0xFF8FA6B6);
        navDiag.setTypeface(android.graphics.Typeface.MONOSPACE);
        navDiag.setPadding(0, dp(2), 0, dp(8));
        navDiag.setText("点「诊断」看实际通道（id 那行）与 overlay 状态");
        nav.addView(navDiag);

        LinearLayout navBtns = buttonRow(false);
        navBtns.addView(actionButton("恢复三键（救援）", true, new Runnable() {
            public void run() {
                // 救援：先撤掉星屿自己对系统栏的接管，否则三键按钮会被"透明常驻/自动隐藏"吃掉
                prefs.edit().putBoolean("star_nav_gesture", false)
                        .putBoolean("auto_hide_system_bars", false).apply();
                SystemBarsV2.apply(getWindow());
                applyNav(0, "threebutton", navNow, navDiag);
            }
        }));
        TextView navG = actionButton("切回全面屏手势", false, new Runnable() {
            public void run() {
                prefs.edit().putBoolean("star_nav_gesture", true)
                        .putBoolean("auto_hide_system_bars", false).apply();
                SystemBarsV2.apply(getWindow());
                applyNav(2, "gestural", navNow, navDiag);
            }
        });
        LinearLayout.LayoutParams navGp = new LinearLayout.LayoutParams(-2, -2);
        navGp.leftMargin = dp(10);
        navBtns.addView(navG, navGp);
        TextView navDiagBtn = actionButton("诊断", false, new Runnable() {
            public void run() {
                applyNav(-1, null, navNow, navDiag);
            }
        });
        LinearLayout.LayoutParams navDp = new LinearLayout.LayoutParams(-2, -2);
        navDp.leftMargin = dp(10);
        navBtns.addView(navDiagBtn, navDp);
        TextView navOpen = actionButton("系统导航设置", false, new Runnable() {
            public void run() {
                openNavSettings();
            }
        });
        LinearLayout.LayoutParams navOp = new LinearLayout.LayoutParams(-2, -2);
        navOp.leftMargin = dp(10);
        navBtns.addView(navOpen, navOp);
        nav.addView(navBtns);

        LinearLayout lock = card(col, 2, "星屿锁屏接管", "亮屏时优先显示星屿原创锁屏，上滑解锁后回到系统；系统密码与指纹不受影响。");
        lock.addView(rowToggle("亮屏时启动星屿锁屏", "需要悬浮窗权限与后台弹出界面权限", prefs.getBoolean("custom_lock_enabled", false), new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("custom_lock_enabled", v).apply();
                if (v) startSvc("com.bai.handheldreplica.LockScreenService");
                else stopSvc("com.bai.handheldreplica.LockScreenService");
            }
        }));
        LinearLayout lb = buttonRow(false);
        lb.addView(actionButton("预览锁屏界面", false, new Runnable() {
            public void run() {
                startActivity(new Intent().setClassName(getPackageName(), "com.bai.handheldreplica.LockScreenActivity"));
            }
        }));
        lock.addView(lb);

        LinearLayout perm = card(col, 2, "权限与通道", "部分功能需要系统级权限，点击直达对应授权页面。");
        LinearLayout pr = buttonRow(false);
        pr.addView(actionButton("悬浮窗权限", false, new Runnable() {
            public void run() {
                openAppPerm("android.settings.action.MANAGE_OVERLAY_PERMISSION");
            }
        }));
        TextView noti = actionButton("通知权限", false, new Runnable() {
            public void run() {
                openAppPerm(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.leftMargin = dp(10);
        pr.addView(noti, plp);
        TextView mic = actionButton("麦克风权限", false, new Runnable() {
            public void run() {
                openAppPerm(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            }
        });
        LinearLayout.LayoutParams plp2 = new LinearLayout.LayoutParams(-2, -2);
        plp2.leftMargin = dp(10);
        pr.addView(mic, plp2);
        perm.addView(pr);
    }

    /** 是否有「显示在其他应用上层」权限（6.0 以下默认给） */
    private boolean canOverlay() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23) return Settings.canDrawOverlays(this);
        } catch (Throwable ignore) {
        }
        return true;
    }

    private void openOverlaySettings() {
        openAppPerm("android.settings.action.MANAGE_OVERLAY_PERMISSION");
    }

    private void callSystemBars(boolean gesture) {
        applyNav(gesture ? 2 : 0, gesture ? "gestural" : "threebutton", null, null);
    }

    /**
     * 改系统导航方式，并把真实结果回读到界面上。
     *
     * 关键点：不再手写「enable A + disable B」这种组合 —— 那样一旦有一条失败，
     * 同类别两个 overlay 会同时被禁用，导航栏直接消失，既没有手势也没有三键。
     * 改用 cmd overlay enable-exclusive --category <类别名>，它会在同一个类别里
     * 只启用一个、自动把其它关掉，且类别不存在时直接报错、不乱改状态。
     *
     * @param mode    目标 navigation_mode（0 三键 / 2 手势），传 -1 表示只诊断不动手
     * @param overlay 目标 overlay 类别后缀（threebutton / gestural），只诊断时可为 null
     */
    private void applyNav(final int mode, final String overlay,
                          final TextView navNow, final TextView navDiag) {
        new Thread(new Runnable() {
            public void run() {
                // 先把权限通道重新探一遍：Priv.mode 可能是启动时缓存的 NORMAL，
                // 明明有 root/Shizuku 也会被判成"没通道"，救援按钮就会被误跳到系统设置。
                try {
                    Priv.detect(SettingsActivity.this);
                } catch (Throwable ignore) {
                }
                StringBuilder log = new StringBuilder();
                log.append("通道：").append(Priv.modeTag()).append('\n');
                // 先确认这条通道是真的能执行命令：
                // 没 root、Shizuku 没启动或没授权时，下面所有命令都会静默失败，
                // 只在界面上看到"已执行"是最容易误判的情况。
                String uid = Priv.exec("id");
                final boolean channelOk = uid != null && uid.indexOf("uid=") >= 0;
                log.append("id → ").append(!channelOk
                        ? "(空：没有可用通道，命令一条都没执行)" : uid.trim()).append('\n');
                if (mode >= 0) {
                    String out1 = Priv.exec("settings put secure navigation_mode " + mode);
                    log.append("set navigation_mode=").append(mode).append(" → ")
                            .append(out1.length() == 0 ? "已执行" : out1.trim()).append('\n');
                    if (overlay != null) {
                        String cat = "com.android.internal.systemui.navbar." + overlay;
                        String out2 = Priv.exec("cmd overlay enable-exclusive --category " + cat);
                        log.append("enable-exclusive ").append(overlay).append(" → ")
                                .append(out2.length() == 0 ? "已执行" : out2.trim()).append('\n');
                    }
                }
                String nm = Priv.exec("settings get secure navigation_mode");
                log.append("回读 navigation_mode=").append(nm.trim().length() == 0 ? "(空)" : nm.trim())
                        .append('\n');
                String ov = Priv.exec("cmd overlay list --user 0");
                int shown = 0;
                if (ov.length() > 0) {
                    String[] lines = ov.split("\n");
                    for (int i = 0; i < lines.length && shown < 6; i++) {
                        String ln = lines[i];
                        if (ln == null) continue;
                        if (ln.indexOf("navbar") < 0) continue;
                        log.append(ln.trim()).append('\n');
                        shown++;
                    }
                    if (shown == 0) log.append("(没有 navbar overlay 行，可能被 ROM 改名)\n");
                } else {
                    log.append("(没有 ROOT / Shizuku 通道，读不到 overlay)\n");
                }
                final String text = log.toString().trim();
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (navDiag != null) navDiag.setText(text);
                        if (navNow != null) navNow.setText("当前系统导航：" + navModeName());
                        if (mode >= 0) {
                            if (!channelOk) {
                                // 没有可用通道时命令是空跑的，直接把人送到系统能改的地方，
                                // 别让用户以为"点了没反应"。
                                toast("没有 ROOT / Shizuku 通道，命令没真正执行——这就跳到系统导航方式页，手动切成三键即可");
                                openNavSettings();
                            } else {
                                toast("已切换，回桌面看底部导航栏；还是不对就看下面「诊断」里 id 那行");
                                // 切完直接把用户带回桌面，好当场看导航栏有没有出来
                                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                                        new Runnable() {
                                            public void run() {
                                                try {
                                                    startActivity(new Intent(Intent.ACTION_MAIN)
                                                            .addCategory(Intent.CATEGORY_HOME)
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                                                } catch (Throwable ignore) {
                                                }
                                            }
                                        }, 1200);
                            }
                        }
                    }
                });
            }
        }).start();
    }

    /** 当前系统导航方式（0 三键 / 1 两键 / 2 手势），读不到给 -1 */
    private int navModeNow() {
        try {
            return Settings.Secure.getInt(getContentResolver(), "navigation_mode", -1);
        } catch (Throwable t) {
            return -1;
        }
    }

    private String navModeName() {
        int m = navModeNow();
        if (m == 0) return "三键导航";
        if (m == 1) return "两键导航";
        if (m == 2) return "全面屏手势";
        return "读不到（可能被系统隐藏）";
    }

    /** 打开系统「系统导航方式」页：各家 ROM 路径不同，按可用性逐个试 */
    private void openNavSettings() {
        String[] actions = {
                "com.android.settings.action.NAVIGATION_SETTINGS",
                Settings.ACTION_DISPLAY_SETTINGS,
        };
        for (int i = 0; i < actions.length; i++) {
            try {
                Intent it = new Intent(actions[i]);
                startActivity(it);
                return;
            } catch (Throwable ignore) {
            }
        }
        String[][] cmp = {
                {"com.android.settings", "com.android.settings.Settings$NavigationSettingsActivity"},
                {"com.miui.securitycenter", "com.miui.securitycenter.MainActivity"},
                {"com.android.settings", "com.android.settings.Settings"},
        };
        for (int i = 0; i < cmp.length; i++) {
            try {
                Intent it = new Intent();
                it.setClassName(cmp[i][0], cmp[i][1]);
                startActivity(it);
                return;
            } catch (Throwable ignore) {
            }
        }
        toast("这台机器的导航设置页没找到，去系统设置里搜「导航方式」");
    }

    private void openAppPerm(String action) {
        try {
            Intent i = new Intent(action);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            toast("无法打开该权限页面");
        }
    }

    private void openNotifyAccess() {
        try {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (Exception e) {
            toast("系统里没有通知使用权页面，请到设置里手动找");
        }
    }

    private String musicStatus() {
        StringBuilder sb = new StringBuilder();
        sb.append(MusicWatcher.enabled(this) ? "通知使用权：已开" : "通知使用权：未开");
        String t = MusicWatcher.title;
        if (t != null && t.length() > 0) {
            sb.append(" \u00b7 \u6b63\u5728\u653e\uff1a").append(t);
            if (MusicWatcher.artist != null && MusicWatcher.artist.length() > 0) {
                sb.append(" - ").append(MusicWatcher.artist);
            }
            sb.append(MusicWatcher.playing ? "\uff08\u64ad\u653e\u4e2d\uff09" : "\uff08\u6682\u505c\uff09");
        } else {
            sb.append(" \u00b7 \u8fd8\u6ca1\u542c\u5230\u5728\u653e\u6b4c");
        }
        sb.append(" \u00b7 \u6b4c\u8bcd\uff1a").append(MusicWatcher.lrcState);
        return sb.toString();
    }

    // ================= ④ 性能 =================

    private void buildPerf(LinearLayout col) {
        LinearLayout p = card(col, 3, "性能 HUD 浮窗", "可拖动的实时性能浮窗：CPU/GPU 温度与频率、电池、FPS 与 60 秒曲线。");
        p.addView(rowToggle("启用性能浮窗", "需要悬浮窗权限，Root 可读取 KGSL 数据", prefs.getBoolean("perf_hud_enabled", false), new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("perf_hud_enabled", v).apply();
                if (v) startSvc("com.bai.handheldreplica.PerfHudService");
                else stopSvc("com.bai.handheldreplica.PerfHudService");
            }
        }));
        divider(p);
        final int style = prefs.getInt("perf_hud_style", 1);
        LinearLayout styles = new LinearLayout(this);
        styles.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"小号 · FPS 胶囊", "中号 · 竞速仪表", "大号 · 全量指挥"};
        String[] descs = {"实时 FPS + 迷你趋势线", "FPS 曲线 + CPU/GPU/电池/大核", "四张状态卡 + 功耗双卡"};
        for (int i = 0; i < 3; i++) {
            styles.addView(styleCard(i, style == i, names[i], descs[i]), new LinearLayout.LayoutParams(0, dp(96), 1f));
        }
        p.addView(styles);
        TextView note = new TextView(this);
        note.setText("提示：更换样式后浮窗会重建，无需重启桌面。");
        note.setTextColor(0xFF6E8493);
        note.setTextSize(11);
        note.setPadding(0, dp(8), 0, 0);
        p.addView(note);
    }

    private View styleCard(final int index, boolean selected, String name, String desc) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                selected ? new int[]{(accent & 0x00FFFFFF) | 0x44000000, 0xFF0E1822}
                        : new int[]{0xFF14212C, 0xFF0C141C});
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(selected ? 2 : 1), selected ? accent : 0xFF20343F);
        box.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        lp.rightMargin = dp(10);
        box.setLayoutParams(lp);

        TextView n = new TextView(this);
        n.setText(name);
        n.setTextColor(selected ? accent : 0xFFD3E5F0);
        n.setTextSize(12.5f);
        n.setTypeface(n.getTypeface(), android.graphics.Typeface.BOLD);
        box.addView(n);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(0xFF7E93A2);
        d.setTextSize(10.5f);
        d.setPadding(0, dp(5), 0, 0);
        box.addView(d);
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putInt("perf_hud_style", index).apply();
                stopSvc("com.bai.handheldreplica.PerfHudService");
                startSvc("com.bai.handheldreplica.PerfHudService");
                selectTab(3);
            }
        });
        return box;
    }

    // ================= ⑤ AI 与语音 =================

    private void buildAi(LinearLayout col) {
        LinearLayout api = card(col, 4, "AI 接口", "兼容 OpenAI /chat/completions 接口；Key 只保存在本机私有配置，不写入日志。");
        api.addView(rowInput("接口地址", "https://api.deepseek.com/v1/chat/completions", prefs.getString("ai_api_url", ""), false, new StringSetter() {
            public void set(String v) {
                prefs.edit().putString("ai_api_url", v).apply();
            }
        }));
        api.addView(rowInput("模型名", "deepseek-chat", prefs.getString("ai_api_model", ""), false, new StringSetter() {
            public void set(String v) {
                prefs.edit().putString("ai_api_model", v).apply();
            }
        }));
        api.addView(rowInput("API Key", "sk-...", prefs.getString("ai_api_key", ""), true, new StringSetter() {
            public void set(String v) {
                prefs.edit().putString("ai_api_key", v).apply();
            }
        }));
        divider(api);
        api.addView(rowToggle("Agent 模式", "允许 AI 打开应用、修改问候语、把应用加入中间快捷区；高风险工具需 Root", prefs.getBoolean("ai_agent_mode", false), new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("ai_agent_mode", v).apply();
            }
        }));
        LinearLayout ab = buttonRow(false);
        ab.addView(actionButton("打开 AI 控制台", true, new Runnable() {
            public void run() {
                startActivity(new Intent().setClassName(getPackageName(), "com.bai.handheldreplica.AiChatActivity"));
            }
        }));
        api.addView(ab);

        LinearLayout greet = card(col, 4, "首页问候语",
                "顶部横幅那句「玩家已上线…」由当前主题角色写：本地按时段、电量、战绩换句，"
                        + "接了 API 也能让角色自己写。桌面横幅右侧有「↻ 换一句」。");
        greet.addView(rowToggle("自动更新问候语", "每 12 分钟或回到桌面时换一句；手动改过 40 分钟内不覆盖",
                prefs.getBoolean("greet_auto", true), new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putBoolean("greet_auto", v).apply();
                        toast(v ? "问候语会自动换" : "问候语已固定");
                    }
                }));
        greet.addView(rowToggle("交给 AI 编写", "开启后点「换一句」会请求一次接口，消耗少量 token",
                prefs.getBoolean("greet_by_ai", false), new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putBoolean("greet_by_ai", v).apply();
                        if (v && (prefs.getString("ai_api_url", "").length() < 8)) {
                            toast("先把上面的接口地址和 Key 填上");
                        } else {
                            toast(v ? "问候语交给 AI 写" : "问候语用本地模板");
                        }
                    }
                }));
        LinearLayout gb = buttonRow(false);
        gb.addView(actionButton("立刻换一句", true, new Runnable() {
            public void run() {
                String g = GreetingGen.next(SettingsActivity.this);
                toast(g);
            }
        }));
        gb.addView(actionButton("打开战绩中心", false, new Runnable() {
            public void run() {
                startActivity(new Intent().setClassName(getPackageName(),
                        "com.bai.handheldreplica.GameStatsActivity"));
            }
        }));
        greet.addView(gb);

        LinearLayout voice = card(col, 4, "语音唤醒", "持续监听自定义唤醒词（前台麦克风服务），唤醒后直接进入 AI 并发送唤醒词后的指令。");
        voice.addView(rowToggle("启用语音唤醒", "需要麦克风权限，识别由系统语音服务完成", prefs.getBoolean("ai_wake_enabled", false), new BoolSetter() {
            public void set(boolean v) {
                prefs.edit().putBoolean("ai_wake_enabled", v).apply();
                if (v) startSvc("com.bai.handheldreplica.VoiceWakeService");
                else stopSvc("com.bai.handheldreplica.VoiceWakeService");
            }
        }));
        divider(voice);
        voice.addView(rowInput("唤醒词", "例如：星屿 / 小星小星", prefs.getString("ai_wake_word", "星屿"), false, new StringSetter() {
            public void set(String v) {
                prefs.edit().putString("ai_wake_word", v).apply();
            }
        }));

        LinearLayout mj = card(col, 6, "米家桥接", "填写本地桥接地址（Home Assistant / Node-RED / 自建），Agent 的 mijia_bridge 工具会向它 POST JSON。在星屿 AI 里点「语音」说“打开客厅灯”，指令就会走这个桥接。");
        mj.addView(rowInput("桥接 URL", "http://192.168.2.10:8123/api/webhook/xxx", prefs.getString("mijia_bridge_url", ""), false, new StringSetter() {
            public void set(String v) {
                prefs.edit().putString("mijia_bridge_url", v).apply();
            }
        }));
        divider(mj);
        LinearLayout mjRow = buttonRow(false);
        mjRow.addView(actionButton("测试桥接连通", true, new Runnable() {
            public void run() {
                testBridge();
            }
        }));
        mj.addView(mjRow);
    }

    // ================= ⑥ 关于 =================

    // ================= ⑦ 外设与权限 =================

    private void buildDevice(LinearLayout col) {
        // 手柄 / 键盘
        LinearLayout pad = card(col, 6, "手柄 · 键盘 · 鼠标",
                "自动识别 OTG 有线与蓝牙无线外设，热插拔即时生效。接入后可不开触屏，纯按键玩桌面。");
        TextView live = new TextView(this);
        live.setText(InputRig.describeAll());
        live.setTextColor(0xFFCDE6F3);
        live.setTextSize(13);
        live.setLineSpacing(dp(4), 1f);
        pad.addView(live);
        TextView flags = new TextView(this);
        flags.setText("当前外设标记：" + InputRig.flags());
        flags.setTextColor(accent);
        flags.setTextSize(11.5f);
        flags.setPadding(0, dp(6), 0, 0);
        pad.addView(flags);
        LinearLayout padBtns = buttonRow(true);
        padBtns.addView(actionButton("重新检测", false, new Runnable() {
            public void run() {
                InputRig.init(SettingsActivity.this);
                toast(InputRig.summary());
                selectTab(6);
            }
        }));
        padBtns.addView(actionButton("按键自检", false, new Runnable() {
            public void run() {
                toast(InputRig.anyPad() || InputRig.anyKey()
                        ? "外设在线 · 回桌面按方向键看焦点环，A 确认 / B 取消"
                        : "先插上手柄或键盘（OTG 或蓝牙）再回来");
            }
        }));
        pad.addView(padBtns);
        pad.addView(rowToggle("启用手柄/键盘导航", "关掉后按键交回系统，只保留触屏操作",
                prefs.getBoolean("pad_nav", true), new BoolSetter() {
                    public void set(boolean v) {
                        prefs.edit().putBoolean("pad_nav", v).apply();
                        toast(v ? "按键导航已开启" : "按键导航已关闭");
                    }
                }));
        divider(pad);
        // 街机厅键位：手柄/键盘在这套外设上怎么玩 FC，以及自己改键
        TextView arcTitle = new TextView(this);
        arcTitle.setText("街机厅键位 · 手柄 / 键盘通用");
        arcTitle.setTextColor(0xFFE8F4FB);
        arcTitle.setTextSize(12.5f);
        arcTitle.setTypeface(arcTitle.getTypeface(), android.graphics.Typeface.BOLD);
        arcTitle.setPadding(0, dp(8), 0, 0);
        pad.addView(arcTitle);
        TextView arcLive = new TextView(this);
        arcLive.setText(ArcadePad.describe(this));
        arcLive.setTextColor(accent);
        arcLive.setTextSize(11);
        arcLive.setTypeface(android.graphics.Typeface.MONOSPACE);
        arcLive.setPadding(0, dp(4), 0, 0);
        arcLive.setLineSpacing(dp(3), 1f);
        pad.addView(arcLive);
        TextView arcTip = new TextView(this);
        arcTip.setText("在线 FC：十字/WASD 移动，A=J，B/K=K，START=G，SELECT=F。"
                + "本地开源游戏按各游戏键表自动翻译（例如俄罗斯方块 ↑ 就是旋转）。");
        arcTip.setTextColor(0xFF7E93A2);
        arcTip.setTextSize(10.5f);
        arcTip.setPadding(0, dp(4), 0, 0);
        arcTip.setLineSpacing(dp(3), 1f);
        pad.addView(arcTip);
        LinearLayout arcBtns = buttonRow(true);
        arcBtns.addView(actionButton("打开街机厅改键", true, new Runnable() {
            public void run() {
                android.content.Intent it = new android.content.Intent(SettingsActivity.this, ArcadeActivity.class);
                it.putExtra("keymap", true);
                startActivity(it);
            }
        }));
        arcBtns.addView(actionButton("恢复默认键位", false, new Runnable() {
            public void run() {
                ArcadePad.resetAll(SettingsActivity.this);
                toast("街机厅键位已恢复默认");
                selectTab(6);
            }
        }));
        pad.addView(arcBtns);
        divider(pad);
        pad.addView(mappingTable());
        col.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(0)));

        // 权限模式
        LinearLayout priv = card(col, 3, "权限模式 · ROOT / Shizuku 双通道",
                "有 root 就走 root；没有 root 就装 Shizuku 拿 shell 级权限（免 root）；两样都没有则自动降级，功能不崩。");
        // 三枚模式灯牌：当前生效的那一枚高亮，剩下的显示为待命
        LinearLayout lamps = new LinearLayout(this);
        lamps.setOrientation(LinearLayout.HORIZONTAL);
        priv.addView(lamps, new LinearLayout.LayoutParams(-1, -2));
        String[] lampNames = {"ROOT", "SHIZUKU", "普通权限"};
        int[] lampModes = {Priv.ROOT, Priv.SHIZUKU, Priv.NORMAL};
        for (int i = 0; i < lampNames.length; i++) {
            boolean on = Priv.mode == lampModes[i];
            TextView lp = new TextView(this);
            lp.setText(on ? ("◉ " + lampNames[i]) : ("○ " + lampNames[i]));
            lp.setTextSize(11.5f);
            lp.setGravity(android.view.Gravity.CENTER);
            lp.setPadding(dp(4), dp(8), dp(4), dp(8));
            lp.setTextColor(on ? 0xFF06121B : 0xFF6E8493);
            int lc = on ? accent : 0xFF16222C;
            GradientDrawable lbg = new GradientDrawable();
            lbg.setColor(lc);
            lbg.setCornerRadius(dp(8));
            lbg.setStroke(dp(1), on ? accent : 0xFF2A3A46);
            lp.setBackground(lbg);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, -2, 1f);
            llp.rightMargin = dp(6);
            lamps.addView(lp, llp);
        }
        TextView mode = new TextView(this);
        mode.setText("当前模式：" + Priv.modeTag() + "\n" + Priv.detail);
        mode.setTextColor(Priv.mode == Priv.NORMAL ? 0xFFFFC46B : accent);
        mode.setTextSize(13.5f);
        mode.setLineSpacing(dp(4), 1f);
        priv.addView(mode);
        TextView hint = new TextView(this);
        String shz = Priv.shizukuInstalled
                ? (Priv.shizukuAlive ? (Priv.shizukuGranted ? "Shizuku 已授权 ✓" : "Shizuku 在跑，待授权")
                : "Shizuku 已安装，未启动")
                : "未安装 Shizuku";
        hint.setText("ROOT 通道：" + (Priv.rootOk ? "已接管 ✓ · 系统命令直接走 su"
                        : (Priv.rootChecked ? "不可用 · KernelSU / Magisk 里允许星屿桌面" : "未检测"))
                + "\nSHIZUKU 通道：" + shz
                + (Priv.shizukuErr.length() > 0 ? "（" + Priv.shizukuErr + "）" : "")
                + "\n设备：" + Priv.deviceTag() + " · Android " + android.os.Build.VERSION.RELEASE);
        hint.setTextColor(0xFF7E93A2);
        hint.setTextSize(11.5f);
        hint.setPadding(0, dp(8), 0, 0);
        hint.setLineSpacing(dp(3), 1f);
        priv.addView(hint);
        LinearLayout privBtns = buttonRow(true);
        privBtns.addView(actionButton("重新检测两项", false, new Runnable() {
            public void run() {
                Priv.rootChecked = false;
                Priv.shizukuErr = "";
                Priv.detect(SettingsActivity.this);
                toast("模式：" + Priv.modeTag());
                selectTab(6);
            }
        }));
        privBtns.addView(actionButton("申请 Shizuku 授权", true, new Runnable() {
            public void run() {
                if (!Priv.shizukuInstalled) {
                    Priv.openShizuku(SettingsActivity.this);
                    toast("先装 Shizuku 并启动服务");
                    return;
                }
                boolean ok = Priv.requestShizuku(SettingsActivity.this);
                toast(ok ? "已向 Shizuku 申请授权" : ("申请失败：" + Priv.shizukuErr));
            }
        }));
        privBtns.addView(actionButton("打开 Shizuku", false, new Runnable() {
            public void run() {
                Priv.openShizuku(SettingsActivity.this);
            }
        }));
        priv.addView(privBtns);
        LinearLayout privTest = buttonRow(true);
        privTest.addView(actionButton("测一下当前通道", true, new Runnable() {
            public void run() {
                final String out = Priv.exec("id");
                if (out.length() == 0) {
                    toast("两条通道都没接管，执行不了系统命令");
                } else {
                    toast("通道生效：" + out.replace("\n", " "));
                }
            }
        }));
        priv.addView(privTest);
        TextView privNote = new TextView(this);
        privNote.setText("Shizuku 用法：装好 Shizuku（应用商店或官网），按应用内指引用无线调试启动服务，"
                + "回到这里点「申请 Shizuku 授权」并允许。授权后无需 root 也能切默认桌面、改系统开关。");
        privNote.setTextColor(0xFF6E8493);
        privNote.setTextSize(11);
        privNote.setPadding(0, dp(10), 0, 0);
        privNote.setLineSpacing(dp(3), 1f);
        priv.addView(privNote);
    }

    private View mappingTable() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        String[][] rows = {
                {"方向键 / 左摇杆 / 十字键", "在桌面元素间移动焦点"},
                {"A / Enter / 空格", "确认，执行当前焦点"},
                {"B / Esc", "取消焦点，再按一次进抽屉"},
                {"L1 / R1 / PgUp / PgDn", "切换桌面页"},
                {"START / Menu", "打开应用抽屉"},
                {"Y", "打开星屿 AI"},
                {"X", "打开桌面设置"},
                {"Tab / 摇杆按下", "切换皮肤"},
                {"L2", "敲赛博木鱼"},
                {"R2", "一键切回系统桌面"}
        };
        for (int i = 0; i < rows.length; i++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(0, dp(5), 0, dp(5));
            TextView k = new TextView(this);
            k.setText(rows[i][0]);
            k.setTextColor(accent);
            k.setTextSize(11.5f);
            k.setTypeface(k.getTypeface(), android.graphics.Typeface.BOLD);
            r.addView(k, new LinearLayout.LayoutParams(dp(210), -2));
            TextView v = new TextView(this);
            v.setText(rows[i][1]);
            v.setTextColor(0xFFB9CFDC);
            v.setTextSize(11.5f);
            r.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(r);
        }
        return box;
    }

    private void buildAbout(LinearLayout col) {
        LinearLayout about = card(col, 5, "关于星屿桌面", "横屏手持风格的安卓桌面：工作区卡片、应用抽屉、AI 控制台、锁屏、性能 HUD。");
        final TextView privLine = new TextView(this);
        privLine.setText("权限模式：" + Priv.modeTag() + " · " + Priv.detail);
        privLine.setTextColor(Priv.mode == Priv.NORMAL ? 0xFFFFC46B : 0xFF5BE39B);
        privLine.setTextSize(13);
        privLine.setPadding(0, dp(6), 0, dp(4));
        about.addView(privLine);
        LinearLayout rb = buttonRow(false);
        rb.addView(actionButton("权限与检测", true, new Runnable() {
            public void run() {
                selectTab(6);
            }
        }));
        TextView adv = actionButton("高级设置（原版页面）", false, new Runnable() {
            public void run() {
                startActivity(new Intent().setClassName(getPackageName(), "com.bai.handheldreplica.LegacySettingsActivity"));
            }
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
        al.leftMargin = dp(10);
        rb.addView(adv, al);
        TextView home = actionButton("回到桌面", false, new Runnable() {
            public void run() {
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
                finish();
            }
        });
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.leftMargin = dp(10);
        rb.addView(home, hl);
        about.addView(rb);
        divider(about);

        String info = "版本：" + appVer() + " · 分类图形设置\n包名：" + getPackageName()
                + "\n机型：" + Build.MANUFACTURER + " " + Build.MODEL
                + "\n系统：Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）";
        TextView tv = new TextView(this);
        tv.setText(info);
        tv.setTextColor(0xFF7E93A2);
        tv.setTextSize(11.5f);
        tv.setLineSpacing(dp(3), 1f);
        about.addView(tv);

        Priv.detect(this);
        privLine.setText("权限模式：" + Priv.modeTag() + " · " + Priv.detail);
        privLine.setTextColor(Priv.mode == Priv.NORMAL ? 0xFFFFC46B : 0xFF5BE39B);
    }

    // ================= 工具 =================

    private void testBridge() {
        final String url = prefs.getString("mijia_bridge_url", "");
        if (url == null || url.trim().length() == 0) {
            toast("先把桥接 URL 填上再测");
            return;
        }
        toast("正在测试桥接…");
        new Thread(new Runnable() {
            public void run() {
                String msg;
                java.net.HttpURLConnection conn = null;
                try {
                    byte[] data = "{\"device\":\"星屿桌面\",\"action\":\"ping\",\"room\":\"\"}"
                            .getBytes("UTF-8");
                    conn = (java.net.HttpURLConnection) new java.net.URL(url.trim()).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(6000);
                    conn.setReadTimeout(9000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    java.io.OutputStream os = conn.getOutputStream();
                    os.write(data);
                    os.flush();
                    os.close();
                    int code = conn.getResponseCode();
                    msg = code >= 200 && code < 300 ? "桥接可用（HTTP " + code + "）" : "桥接返回 HTTP " + code;
                } catch (Throwable t) {
                    msg = "连不上：" + t.getClass().getSimpleName();
                } finally {
                    if (conn != null) conn.disconnect();
                }
                final String out = msg;
                runOnUiThread(new Runnable() {
                    public void run() {
                        toast(out);
                    }
                });
            }
        }).start();
    }

    boolean checkRoot() {
        try {
            Class<?> c = Class.forName("com.bai.handheldreplica.RootUtil");
            java.lang.reflect.Method m = c.getDeclaredMethod("isRoot");
            m.setAccessible(true);
            Object r = m.invoke(null);
            return Boolean.TRUE.equals(r);
        } catch (Throwable t) {
            return false;
        }
    }

    private void startSvc(String cls) {
        try {
            ComponentName cn = new ComponentName(getPackageName(), cls);
            Intent i = new Intent().setComponent(cn);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        } catch (Throwable t) {
            toast("启动失败：" + t.getClass().getSimpleName());
        }
    }

    private void stopSvc(String cls) {
        try {
            stopService(new Intent().setComponent(new ComponentName(getPackageName(), cls)));
        } catch (Throwable ignore) { }
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == WALLPAPER_OPEN && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                java.io.InputStream in = getContentResolver().openInputStream(data.getData());
                File out = new File(getFilesDir(), "custom_wallpaper.png");
                java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                fos.close();
                in.close();
                toast("壁纸已保存，返回桌面即可看到");
                selectTab(0);
            } catch (Exception e) {
                toast("壁纸读取失败：" + e.getMessage());
            }
        }
    }

    interface BoolSetter { void set(boolean v); }
    interface IntSetter { void set(int v); }
    interface StringSetter { void set(String v); }
    interface ChipToggle { void onToggle(boolean on); }

    // ---------- 自绘控件 ----------

    /** 分类线性图标 */
    static class GlyphView extends View {
        private final int glyph;
        private int color;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final Path path = new Path();

        GlyphView(Context c, int glyph, int color) {
            super(c);
            this.glyph = glyph;
            this.color = color;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        void setColor(int c) {
            color = c;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h);
            float cx = w / 2f, cy = h / 2f;
            float r = s * 0.36f;
            paint.setColor(color);
            paint.setStrokeWidth(s * 0.075f);
            paint.setStyle(Paint.Style.STROKE);
            switch (glyph) {
                case 0: // 太阳 / 外观
                    canvas.drawCircle(cx, cy, r * 0.55f, paint);
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI * 2 * i / 8;
                        float x1 = cx + (float) Math.cos(a) * r * 0.9f, y1 = cy + (float) Math.sin(a) * r * 0.9f;
                        float x2 = cx + (float) Math.cos(a) * r * 1.32f, y2 = cy + (float) Math.sin(a) * r * 1.32f;
                        canvas.drawLine(x1, y1, x2, y2, paint);
                    }
                    break;
                case 1: // 4 宫格 / 桌面
                    float q = s * 0.19f;
                    canvas.drawRoundRect(new RectF(cx - r - q * 0.2f, cy - r - q * 0.2f, cx - q * 0.5f, cy - q * 0.5f), q * 0.5f, q * 0.5f, paint);
                    canvas.drawRoundRect(new RectF(cx + q * 0.5f, cy - r - q * 0.2f, cx + r + q * 0.2f, cy - q * 0.5f), q * 0.5f, q * 0.5f, paint);
                    canvas.drawRoundRect(new RectF(cx - r - q * 0.2f, cy + q * 0.5f, cx - q * 0.5f, cy + r + q * 0.2f), q * 0.5f, q * 0.5f, paint);
                    canvas.drawRoundRect(new RectF(cx + q * 0.5f, cy + q * 0.5f, cx + r + q * 0.2f, cy + r + q * 0.2f), q * 0.5f, q * 0.5f, paint);
                    break;
                case 2: // 手势 / 手
                    oval.set(cx - r * 1.3f, cy - r * 0.2f, cx + r * 1.3f, cy + r * 1.5f);
                    canvas.drawArc(oval, 200, 140, false, paint);
                    canvas.drawLine(cx, cy - r * 1.25f, cx, cy + r * 0.75f, paint);
                    canvas.drawLine(cx, cy - r * 1.25f, cx - r * 0.9f, cy - r * 0.85f, paint);
                    break;
                case 3: // 仪表 / 性能
                    oval.set(cx - r * 1.25f, cy - r * 1.0f, cx + r * 1.25f, cy + r * 1.5f);
                    canvas.drawArc(oval, 200, 140, false, paint);
                    canvas.drawLine(cx, cy + r * 0.25f, cx + r * 0.75f, cy - r * 0.6f, paint);
                    break;
                case 4: // 星芒 / AI
                    path.reset();
                    path.moveTo(cx, cy - r * 1.35f);
                    path.lineTo(cx + r * 0.3f, cy - r * 0.3f);
                    path.lineTo(cx + r * 1.35f, cy);
                    path.lineTo(cx + r * 0.3f, cy + r * 0.3f);
                    path.lineTo(cx, cy + r * 1.35f);
                    path.lineTo(cx - r * 0.3f, cy + r * 0.3f);
                    path.lineTo(cx - r * 1.35f, cy);
                    path.lineTo(cx - r * 0.3f, cy - r * 0.3f);
                    path.close();
                    canvas.drawPath(path, paint);
                    break;
                case 5: // 信息
                    canvas.drawCircle(cx, cy, r * 1.2f, paint);
                    canvas.drawLine(cx, cy - r * 0.1f, cx, cy + r * 0.8f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy - r * 0.72f, s * 0.05f, paint);
                    break;
                case 6: // 手柄 / 外设
                    canvas.drawRoundRect(new RectF(cx - r * 1.35f, cy - r * 0.62f, cx + r * 1.35f, cy + r * 0.78f), r * 0.55f, r * 0.55f, paint);
                    canvas.drawLine(cx - r * 0.85f, cy - r * 0.1f, cx - r * 0.45f, cy - r * 0.1f, paint);
                    canvas.drawLine(cx - r * 0.65f, cy - r * 0.3f, cx - r * 0.65f, cy + r * 0.1f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx + r * 0.62f, cy - r * 0.28f, s * 0.045f, paint);
                    canvas.drawCircle(cx + r * 0.92f, cy + r * 0.02f, s * 0.045f, paint);
                    break;
                default: // 色板 / 主题
                    canvas.drawCircle(cx, cy, r * 1.2f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy - r * 0.45f, s * 0.055f, paint);
                    canvas.drawCircle(cx + r * 0.55f, cy + r * 0.1f, s * 0.055f, paint);
                    canvas.drawCircle(cx - r * 0.55f, cy + r * 0.1f, s * 0.055f, paint);
                    break;
            }
            paint.setStyle(Paint.Style.STROKE);
        }
    }

    /** 胶囊开关 */
    static class ToggleView extends View {
        private boolean checked;
        private final int accent;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float pos = -1;

        ToggleView(Context c, int accent) {
            super(c);
            this.accent = accent;
        }

        boolean isChecked() {
            return checked;
        }

        void setChecked(boolean v) {
            checked = v;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float r = h / 2f;
            float target = checked ? 1f : 0f;
            if (pos < 0) pos = target;
            pos += (target - pos) * 0.35f;
            p.setStyle(Paint.Style.FILL);
            int off = 0xFF1B2A35, on = accent;
            int col = blend(off, on, pos);
            p.setColor(col);
            canvas.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
            p.setColor(0xF0FFFFFF);
            float kx = r + (w - 2 * r) * pos;
            canvas.drawCircle(kx, r, r * 0.78f, p);
            if (Math.abs(target - pos) > 0.01f) invalidate();
        }

        private int blend(int a, int b, float t) {
            int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
            int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
            int rr = (int) (ar + (br - ar) * t), rg = (int) (ag + (bg - ag) * t), rb = (int) (ab + (bb - ab) * t);
            return 0xFF000000 | (rr << 16) | (rg << 8) | rb;
        }
    }

    /** 背景星点 */
    static class StarField extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final java.util.Random rnd = new java.util.Random(20270101);

        StarField(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            p.setColor(0xFFFFFFFF);
            for (int i = 0; i < 130; i++) {
                float x = rnd.nextFloat() * w, y = rnd.nextFloat() * h;
                int a = 30 + rnd.nextInt(70);
                p.setColor((a << 24) | 0x00BFE6FF);
                float r = 0.6f + rnd.nextFloat() * 1.2f;
                canvas.drawCircle(x, y, r, p);
            }
        }
    }
}



