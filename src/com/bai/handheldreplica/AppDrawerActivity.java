package com.bai.handheldreplica;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 星屿桌面 · 战术装备库（应用抽屉，完全重写）
 *
 * 电竞终端风格的装备库：切角面板、霓虹描边、分类过滤、实时搜索、
 * 长按菜单可设主推 / 加中间快捷 / 查看应用信息。
 */
public class AppDrawerActivity extends Activity {

    static final String PREFS = "handheld_replica_prefs";

    private SharedPreferences prefs;
    private HomeSkin skin;
    private float density;

    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Entry> shown = new ArrayList<Entry>();

    private GridView grid;
    private EditText search;
    private TextView countView;
    private final List<TextView> chips = new ArrayList<TextView>();
    private final String[] chipNames = {"全部", "常用", "游戏", "系统"};
    private int chipIndex = 0;

    private DrawerAdapter adapter;
    private LinearLayout statsRow;

    // ================= 生命周期 =================

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        skin = HomeSkin.get(prefs.getInt("gamer_theme", 0));
        density = getResources().getDisplayMetrics().density;

        SystemBarsV2.apply(getWindow());
        buildUi();
        loadApps();
        applyFilter();
    }

    @Override
    public void onBackPressed() {
        finish();
        overridePendingTransition(0, 0);
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    // ================= 界面 =================

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(skin.round ? skin.deepFill : 0xFF05090E);
        root.addView(new Backdrop(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), dp(14), dp(22), dp(10));
        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- 顶部标题栏 ----
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("战术装备库");
        title.setTextSize(22);
        title.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        title.setTextColor(skin.textMain);
        titleBox.addView(title);

        TextView sub = new TextView(this);
        sub.setText("ARSENAL  ·  全部装备已入库");
        sub.setTextSize(9);
        sub.setTextColor(skin.primary);
        sub.setPadding(0, dp(3), 0, 0);
        titleBox.addView(sub);
        head.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        countView = new TextView(this);
        countView.setTextSize(11);
        countView.setTextColor(skin.textDim);
        countView.setPadding(0, 0, dp(14), 0);
        head.addView(countView);

        TextView close = chip("关闭 ✕", false);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        head.addView(close);
        col.addView(head);

        // ---- 搜索框 ----
        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(13);
        search.setTextColor(skin.textMain);
        search.setHintTextColor(blend(skin.textDim, 0x00000000, 0.45f));
        search.setHint("搜索装备名称 / 包名");
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setBackground(roundRect(0xCC0B1119, dp(9), dp(1), withAlpha(skin.primary, 0x3A)));
        search.setPadding(dp(14), 0, dp(14), 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        slp.topMargin = dp(10);
        col.addView(search, slp);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                applyFilter();
            }
        });

        // ---- 分类 ----
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(0, dp(10), 0, dp(8));
        for (int i = 0; i < chipNames.length; i++) {
            final int idx = i;
            TextView c = chip(chipNames[i], i == 0);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    chipIndex = idx;
                    paintChips();
                    applyFilter();
                }
            });
            chips.add(c);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(30));
            clp.rightMargin = dp(8);
            chipRow.addView(c, clp);
        }
        hs.addView(chipRow);
        col.addView(hs);

        // ---- 网格 ----
        grid = new GridView(this);
        grid.setNumColumns(6);
        grid.setHorizontalSpacing(dp(4));
        grid.setVerticalSpacing(dp(8));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(6), 0, dp(6));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        adapter = new DrawerAdapter();
        grid.setAdapter(adapter);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        col.addView(grid, glp);

        // ---- 底部战绩条 ----
        statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58));
        stp.topMargin = dp(4);
        col.addView(statsRow, stp);
        paintStats();

        // ---- 底部提示 ----
        TextView foot = new TextView(this);
        foot.setText("长按图标：换图标 / 重命名 / 设为主推 / 应用信息　·　点图标直接启动");
        foot.setTextSize(9);
        foot.setTextColor(blend(skin.textDim, 0x00000000, 0.25f));
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(7), 0, 0);
        col.addView(foot);

        setContentView(root);
    }

    private void paintStats() {
        if (statsRow == null) return;
        statsRow.removeAllViews();
        Set<String> fav = new HashSet<String>();
        Set<String> mid = new HashSet<String>();
        try {
            fav.addAll(prefs.getStringSet("favorites", new HashSet<String>()));
            mid.addAll(prefs.getStringSet("shortcuts", new HashSet<String>()));
        } catch (Throwable ignore) {
        }
        String sel = prefs.getString("selected_package", "");
        Entry selEntry = sel == null || sel.length() == 0 ? null : find(sel);
        String featured = selEntry == null
                ? (sel == null || sel.length() == 0 ? "未设置" : sel)
                : selEntry.label;

        String[] labels = {"收藏 / FAVORITES", "中间快捷 / DOCK", "主推 / FEATURED"};
        String[] values = {String.valueOf(fav.size()), String.valueOf(mid.size()), featured};
        for (int i = 0; i < labels.length; i++) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(dp(14), dp(8), dp(14), dp(8));
            box.setBackground(roundRect(0xE6111A24, dp(10), dp(1), withAlpha(skin.panelEdge, 0x99)));

            TextView cap = new TextView(this);
            cap.setText(labels[i]);
            cap.setTextSize(8);
            cap.setTextColor(withAlpha(skin.primary, 0xCC));
            box.addView(cap);

            TextView val = new TextView(this);
            val.setText(values[i]);
            val.setTextSize(i == 2 ? 13 : 18);
            val.setSingleLine(true);
            val.setEllipsize(TextUtils.TruncateAt.END);
            val.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            val.setTextColor(skin.textMain);
            val.setPadding(0, dp(2), 0, 0);
            box.addView(val);

            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, i == 2 ? 1.4f : 1f);
            if (i > 0) blp.leftMargin = dp(8);
            statsRow.addView(box, blp);
        }
    }

    private void paintChips() {
        for (int i = 0; i < chips.size(); i++) {
            TextView c = chips.get(i);
            boolean on = i == chipIndex;
            c.setTextColor(on ? 0xFF06121B : skin.textMain);
            c.setBackground(roundRect(on ? skin.primary : 0x88101822, dp(7),
                    dp(1), on ? skin.primary : withAlpha(skin.panelEdge, 0xAA)));
        }
    }

    private TextView chip(String text, boolean on) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(11);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(13), 0, dp(13), 0);
        t.setTextColor(on ? 0xFF06121B : skin.textMain);
        t.setBackground(roundRect(on ? skin.primary : 0x88101822, dp(7),
                dp(1), on ? skin.primary : withAlpha(skin.panelEdge, 0xAA)));
        return t;
    }

    // ================= 数据 =================

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris;
        try {
            ris = pm.queryIntentActivities(main, 0);
        } catch (Throwable t) {
            ris = new ArrayList<ResolveInfo>();
        }
        Set<String> seen = new HashSet<String>();
        for (int i = 0; i < ris.size(); i++) {
            ResolveInfo ri = ris.get(i);
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || seen.contains(pkg)) continue;
            seen.add(pkg);
            Entry e = new Entry();
            e.pkg = pkg;
            try {
                CharSequence l = ri.loadLabel(pm);
                e.label = l == null ? pkg : l.toString();
            } catch (Throwable t) {
                e.label = pkg;
            }
            try {
                e.icon = ri.loadIcon(pm);
            } catch (Throwable t) {
                e.icon = null;
            }
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                e.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                e.game = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0
                        || ai.category == ApplicationInfo.CATEGORY_GAME
                        || e.label.contains("游戏") || e.label.contains("Game");
                if (e.icon == null) e.icon = pm.getApplicationIcon(ai);
            } catch (Throwable t) {
                // 拿不到 ApplicationInfo 也至少能显示名字与图标
            }
            all.add(e);
        }
        for (int i = 0; i < all.size(); i++) applyOverrides(all.get(i));
        final Collator collator = Collator.getInstance(Locale.CHINA);
        try {
            Collections.sort(all, new Comparator<Entry>() {
                public int compare(Entry a, Entry b) {
                    return collator.compare(a.label, b.label);
                }
            });
        } catch (Throwable ignore) {
            Collections.sort(all, new Comparator<Entry>() {
                public int compare(Entry a, Entry b) {
                    return a.label.compareToIgnoreCase(b.label);
                }
            });
        }
    }

    // 抽屉里的应用同样支持自定义名称与图标（和桌面共用一套 pref）
    private void applyOverrides(Entry e) {
        try {
            if (e.baseLabel == null) e.baseLabel = e.label;
            if (e.baseIcon == null) e.baseIcon = e.icon;
            e.label = e.baseLabel;
            e.icon = e.baseIcon;
            String lb = prefs.getString("label_ov_" + e.pkg, null);
            if (lb != null && lb.trim().length() > 0) e.label = lb;
            String ip = prefs.getString("icon_ov_" + e.pkg, null);
            if (ip != null && ip.length() > 0) {
                java.io.File f = new java.io.File(ip);
                if (f.exists()) {
                    Bitmap b = BitmapFactory.decodeFile(ip);
                    if (b != null) e.icon = new BitmapDrawable(getResources(), b);
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private void pickIconFor(final Entry e) {
        try {
            startActivity(new Intent(this, IconPickActivity.class).putExtra("pkg", e.pkg));
        } catch (Throwable t) {
            toast("打不开图库");
        }
    }

    private void renameFor(final Entry e) {
        final EditText et = new EditText(this);
        et.setText(e.label);
        et.setSingleLine(true);
        et.setTextColor(skin.textMain);
        et.setSelection(et.getText().length());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        box.setBackground(roundRect(0xFF0A1018, dp(14), dp(1), withAlpha(skin.primary, 0x66)));
        box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        final Dialog d = new Dialog(this);
        Window w = d.getWindow();
        if (w != null) {
            w.requestFeature(Window.FEATURE_NO_TITLE);
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("重命名（最多 16 字）");
        t.setTextSize(14);
        t.setTextColor(skin.textMain);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setPadding(dp(20), dp(14), dp(20), dp(4));
        wrap.setBackground(roundRect(0xFF0A1018, dp(14), dp(1), withAlpha(skin.primary, 0x66)));
        wrap.addView(t);
        wrap.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(menuRow("保存新名字", new Runnable() {
            public void run() {
                String s = et.getText().toString().trim();
                if (s.length() > 16) s = s.substring(0, 16);
                if (s.length() == 0) prefs.edit().remove("label_ov_" + e.pkg).apply();
                else prefs.edit().putString("label_ov_" + e.pkg, s).apply();
                e.label = s.length() == 0 ? e.pkg : s;
                applyFilter();
                toast("名字改好了");
            }
        }, d));
        wrap.addView(menuRow("恢复默认图标和名称", new Runnable() {
            public void run() {
                prefs.edit().remove("label_ov_" + e.pkg).remove("icon_ov_" + e.pkg).apply();
                all.clear();
                loadApps();
                applyFilter();
                toast("已恢复默认");
            }
        }, d));
        d.setContentView(wrap);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window dw = d.getWindow();
        if (dw != null) dw.setLayout(dp(340), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void applyFilter() {
        String q = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        Set<String> fav = new HashSet<String>();
        try {
            fav.addAll(prefs.getStringSet("favorites", new HashSet<String>()));
            fav.addAll(prefs.getStringSet("shortcuts", new HashSet<String>()));
        } catch (Throwable ignore) {
        }
        shown.clear();
        for (int i = 0; i < all.size(); i++) {
            Entry e = all.get(i);
            if (chipIndex == 1 && !fav.contains(e.pkg)) continue;
            if (chipIndex == 2 && !e.game) continue;
            if (chipIndex == 3 && !e.system) continue;
            if (q.length() > 0) {
                String label = e.label.toLowerCase(Locale.ROOT);
                String pkg = e.pkg.toLowerCase(Locale.ROOT);
                if (!label.contains(q) && !pkg.contains(q)) continue;
            }
            shown.add(e);
        }
        if (countView != null) {
            countView.setText(shown.size() + " 件装备");
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        paintStats();
    }

    private Entry find(String pkg) {
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).pkg.equals(pkg)) return all.get(i);
        }
        return null;
    }

    private void launch(Entry e) {
        try {
            final Intent i = getPackageManager().getLaunchIntentForPackage(e.pkg);
            if (i == null) {
                toast("没找到启动入口：" + e.label);
                return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Fx.launch(this);
            getWindow().getDecorView().postDelayed(new Runnable() {
                public void run() {
                    try {
                        startActivity(i);
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    } catch (Throwable t) {
                        toast("启动失败：" + t.getClass().getSimpleName());
                    }
                    finish();
                }
            }, 110);
        } catch (Throwable t) {
            toast("启动失败：" + t.getClass().getSimpleName());
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ================= 长按菜单 =================

    private void showMenu(final Entry e) {
        final Dialog d = new Dialog(this);
        Window w = d.getWindow();
        if (w != null) {
            w.requestFeature(Window.FEATURE_NO_TITLE);
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.72f;
            w.setAttributes(lp);
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(18), dp(22), dp(18));
        box.setBackground(roundRect(0xFF0A1018, dp(14), dp(1), withAlpha(skin.primary, 0x66)));

        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        IconTile headIcon = new IconTile(this, e.icon, skin, dp(34));
        headRow.addView(headIcon, new LinearLayout.LayoutParams(dp(34), dp(34)));

        LinearLayout nameBox = new LinearLayout(this);
        nameBox.setOrientation(LinearLayout.VERTICAL);
        nameBox.setPadding(dp(12), 0, 0, 0);
        TextView name = new TextView(this);
        name.setText(e.label);
        name.setTextSize(16);
        name.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        name.setTextColor(skin.textMain);
        nameBox.addView(name);
        TextView pkgView = new TextView(this);
        pkgView.setText(e.pkg);
        pkgView.setTextSize(9);
        pkgView.setTextColor(skin.textDim);
        nameBox.addView(pkgView);
        headRow.addView(nameBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(headRow);

        View gap = new View(this);
        box.addView(gap, new LinearLayout.LayoutParams(1, dp(14)));

        box.addView(menuRow("设为主推作战", new Runnable() {
            public void run() {
                prefs.edit().putString("selected_package", e.pkg).apply();
                toast("已设为主推：" + e.label);
            }
        }, d));
        box.addView(menuRow("加入中间快捷区", new Runnable() {
            public void run() {
                Set<String> s = new HashSet<String>(prefs.getStringSet("shortcuts", new HashSet<String>()));
                s.add(e.pkg);
                prefs.edit().putStringSet("shortcuts", s).apply();
                toast("已塞进中间快捷区：" + e.label);
            }
        }, d));
        box.addView(menuRow("更换图标（从图库选）", new Runnable() {
            public void run() {
                pickIconFor(e);
            }
        }, d));
        box.addView(menuRow("重命名 / 恢复默认", new Runnable() {
            public void run() {
                renameFor(e);
            }
        }, d));
        box.addView(menuRow("查看应用信息", new Runnable() {
            public void run() {
                try {
                    Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + e.pkg));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Throwable t) {
                    toast("打不开应用信息页");
                }
            }
        }, d));
        if (isFav(e.pkg)) {
            box.addView(menuRow("移出常用", new Runnable() {
                public void run() {
                    Set<String> f = new HashSet<String>(prefs.getStringSet("favorites", new HashSet<String>()));
                    Set<String> s = new HashSet<String>(prefs.getStringSet("shortcuts", new HashSet<String>()));
                    f.remove(e.pkg);
                    s.remove(e.pkg);
                    prefs.edit().putStringSet("favorites", f).putStringSet("shortcuts", s).apply();
                    applyFilter();
                    toast("已移出常用：" + e.label);
                }
            }, d));
        }

        d.setContentView(box);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window dw = d.getWindow();
        if (dw != null) {
            int width = dp(360);
            dw.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private boolean isFav(String pkg) {
        try {
            return prefs.getStringSet("favorites", new HashSet<String>()).contains(pkg)
                    || prefs.getStringSet("shortcuts", new HashSet<String>()).contains(pkg);
        } catch (Throwable t) {
            return false;
        }
    }

    private View menuRow(String text, final Runnable action, final Dialog owner) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(skin.textMain);
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        t.setBackground(roundRect(0x66142030, dp(9), dp(1), withAlpha(skin.panelEdge, 0x88)));
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    action.run();
                } catch (Throwable ignore) {
                }
                owner.dismiss();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    // ================= 适配器 =================

    private class DrawerAdapter extends BaseAdapter {
        public int getCount() {
            return shown.size();
        }

        public Object getItem(int position) {
            return shown.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convert, ViewGroup parent) {
            final Entry e = shown.get(position);
            LinearLayout cell = new LinearLayout(AppDrawerActivity.this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(2), dp(4), dp(2), dp(2));

            IconTile tile = new IconTile(AppDrawerActivity.this, e.icon, skin, dp(52));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(52), dp(52));
            cell.addView(tile, tlp);

            TextView label = new TextView(AppDrawerActivity.this);
            label.setText(e.label);
            label.setTextSize(10);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            label.setTextColor(e.pkg.equals(prefs.getString("selected_package", ""))
                    ? skin.primary : skin.textMain);
            label.setPadding(dp(2), dp(6), dp(2), 0);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cell.addView(label, llp);

            cell.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    launch(e);
                }
            });
            cell.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    showMenu(e);
                    return true;
                }
            });
            cell.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, MotionEvent ev) {
                    if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(80).start();
                    } else if (ev.getActionMasked() == MotionEvent.ACTION_UP
                            || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    }
                    return false;
                }
            });
            return cell;
        }
    }

    private static class Entry {
        String pkg;
        String label;
        Drawable icon;
        String baseLabel;
        Drawable baseIcon;
        boolean system;
        boolean game;
    }

    // ================= 图标底座 =================

    private static class IconTile extends View {
        private final Drawable icon;
        private final HomeSkin skin;
        private final int size;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF r = new RectF();

        IconTile(Context c, Drawable icon, HomeSkin skin, int size) {
            super(c);
            this.icon = icon;
            this.skin = skin;
            this.size = size;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cut = w * 0.22f;
            r.set(0, 0, w, h);
            path.reset();
            path.moveTo(r.left + cut * 0.6f, r.top);
            path.lineTo(r.right - cut * 0.6f, r.top);
            path.lineTo(r.right, r.top + cut * 0.6f);
            path.lineTo(r.right, r.bottom - cut * 0.6f);
            path.lineTo(r.right - cut * 0.6f, r.bottom);
            path.lineTo(r.left + cut * 0.6f, r.bottom);
            path.lineTo(r.left, r.bottom - cut * 0.6f);
            path.lineTo(r.left, r.top + cut * 0.6f);
            path.close();

            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, 0, 0, h,
                    withAlpha(skin.panel, 0xF0), 0xF00A1119, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, w * 0.022f));
            p.setColor(withAlpha(skin.primary, 0x55));
            c.drawPath(path, p);

            if (icon != null) {
                int s = (int) (w * 0.62f);
                int l = (int) ((w - s) / 2f);
                int t = (int) ((h - s) / 2f);
                icon.setBounds(l, t, l + s, t + s);
                icon.draw(c);
            }

            // 右上角小标记
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(skin.primary, 0xCC));
            c.drawRect(w - w * 0.26f, h * 0.06f, w - w * 0.07f, h * 0.06f + Math.max(1.6f, w * 0.03f), p);
        }
    }

    // ================= 背景 =================

    private static class Backdrop extends View {
        private final HomeSkin skin;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();
        private final android.graphics.Bitmap wall;

        Backdrop(Context c) {
            super(c);
            SharedPreferences sp = c.getSharedPreferences(PREFS, MODE_PRIVATE);
            int idx = sp.getInt("gamer_theme", 0);
            skin = HomeSkin.get(idx);
            wall = loadWall(c, idx);
        }

        /** 抽屉背景 = 当前皮肤壁纸（有自定义壁纸就用自定义的），和桌面完全对应 */
        private static android.graphics.Bitmap loadWall(Context c, int idx) {
            try {
                java.io.File f = new java.io.File(c.getFilesDir(), "custom_wallpaper.png");
                if (f.exists()) {
                    android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (b != null) return b;
                }
            } catch (Throwable ignore) {
            }
            String[] names = {"default_wallpaper", "theme_aurora", "theme_gold", "theme_magma", "theme_lumen", "theme_sakura", "theme_deepseek"};
            int i = Math.max(0, Math.min(names.length - 1, idx));
            try {
                int rid = c.getResources().getIdentifier(names[i], "drawable", c.getPackageName());
                if (rid != 0) return android.graphics.BitmapFactory.decodeResource(c.getResources(), rid);
            } catch (Throwable ignore) {
            }
            return null;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;

            // 1. 皮肤壁纸铺满（等比裁切）
            if (wall != null && !wall.isRecycled()) {
                float sw = wall.getWidth(), sh = wall.getHeight();
                float sc = Math.max(w / sw, h / sh);
                float dw = sw * sc, dh = sh * sc;
                float left = (w - dw) / 2f, top = (h - dh) / 2f;
                dst.set(left, top, left + dw, top + dh);
                c.drawBitmap(wall, null, dst, img);
            } else {
                p.setShader(new LinearGradient(0, 0, 0, h,
                        blend(skin.deepFill, 0xFF000000, 0.35f), 0xFF03060A, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);
            }

            // 2. 压暗遮罩，保证图标与文字可读
            p.setShader(new LinearGradient(0, 0, 0, h, 0xC70A1219, 0xE6060910, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);

            // 3. 顶部额外压暗（标题区）+ 皮肤主色氛围
            p.setShader(new LinearGradient(0, 0, 0, h * 0.34f,
                    withAlpha(skin.primary, 0x33), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h * 0.34f, p);
            p.setShader(null);

            p.setShader(new RadialGradient(w * 0.18f, -h * 0.25f, w * 0.75f,
                    withAlpha(skin.primary, 0x24), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);

            // 细网格
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            p.setColor(withAlpha(skin.primary, 0x12));
            float step = Math.max(44f, w / 26f);
            for (float x = 0; x < w; x += step) c.drawLine(x, 0, x, h, p);
            for (float y = 0; y < h; y += step) c.drawLine(0, y, w, y, p);

            // 四角准星
            p.setStrokeWidth(Math.max(2f, w * 0.0018f));
            p.setColor(withAlpha(skin.primary, 0x66));
            float L = Math.min(70f, w * 0.045f), m = Math.max(10f, w * 0.012f);
            c.drawLine(m, m, m + L, m, p);
            c.drawLine(m, m, m, m + L, p);
            c.drawLine(w - m - L, h - m, w - m, h - m, p);
            c.drawLine(w - m, h - m - L, w - m, h - m, p);

            // 底部扫描光带
            p.setShader(new LinearGradient(0, h * 0.86f, 0, h,
                    withAlpha(skin.secondary, 0x26), 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, h * 0.86f, w, h, p);
            p.setShader(null);
        }
    }

    // ================= 工具 =================

    private static GradientDrawable roundRect(int color, float radius, int strokeW, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(radius);
        if (strokeW > 0) d.setStroke(strokeW, strokeColor);
        return d;
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF, aa = (a >>> 24) & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF, ba = (b >>> 24) & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        int al = (int) (aa + (ba - aa) * t);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) {
            for (int i = 0; i < all.size(); i++) applyOverrides(all.get(i));
            applyFilter();
        }
    }
}


