package com.bai.handheldreplica;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * 桌面画中画控制台。
 * 左边选槽位（9 个位置 + 三档大小），右边点应用就把它开进这块槽位，
 * 窗口是系统的自由窗口，桌面照常能用，窗口就摆在你标的那块地方。
 */
public class PipDeckActivity extends Activity {

    private static final int BG = 0xFF1B1120;
    private static final int CARD = 0xFF33203C;
    private static final int LINE = 0xFF4B2F52;
    private static final int TEXT = 0xFFF7ECF3;
    private static final int DIM = 0xFFB68FA8;
    private static final int ACCENT = 0xFFFF93BE;
    private static final int HOT = 0xFFC6A6FF;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private int pos, size;
    private String pkg, label;
    private TextView stateView, hintView;
    private PreviewView preview;
    private LinearLayout appGrid;
    private View fullBtn, backBtn, closeBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        pos = PipDeck.prefs(this).getInt(PipDeck.K_POS, 3);
        size = PipDeck.prefs(this).getInt(PipDeck.K_SIZE, 1);
        pkg = PipDeck.prefs(this).getString(PipDeck.K_PKG, "");
        label = PipDeck.prefs(this).getString(PipDeck.K_LABEL, "");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        setContentView(root);

        root.addView(head());
        root.addView(stateBar());

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(dp(16), dp(6), dp(10), dp(10));
        body.addView(left, new LinearLayout.LayoutParams(dp(340), -1));

        preview = new PreviewView(this);
        left.addView(preview, new LinearLayout.LayoutParams(-1, dp(150)));

        left.addView(section("槽位位置"));
        left.addView(posGrid());
        left.addView(section("窗口大小"));
        left.addView(sizeRow());

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, dp(44));
        alp.topMargin = dp(10);
        left.addView(acts, alp);
        backBtn = action("收回槽位", HOT, new Runnable() {
            public void run() {
                applyBounds(false);
            }
        });
        acts.addView(backBtn, new LinearLayout.LayoutParams(0, -1, 1f));
        fullBtn = action("铺满全屏", ACCENT, new Runnable() {
            public void run() {
                applyBounds(true);
            }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, -1, 1f);
        flp.leftMargin = dp(8);
        acts.addView(fullBtn, flp);

        LinearLayout acts2 = new LinearLayout(this);
        acts2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams a2p = new LinearLayout.LayoutParams(-1, dp(42));
        a2p.topMargin = dp(8);
        left.addView(acts2, a2p);
        closeBtn = action("关掉这个应用", 0xFFFF6B8A, new Runnable() {
            public void run() {
                doClose();
            }
        });
        acts2.addView(closeBtn, new LinearLayout.LayoutParams(-1, -1));

        ScrollView sv = new ScrollView(this);
        sv.setPadding(dp(6), dp(6), dp(16), dp(10));
        appGrid = new LinearLayout(this);
        appGrid.setOrientation(LinearLayout.VERTICAL);
        sv.addView(appGrid, new LinearLayout.LayoutParams(-1, -2));
        body.addView(sv, new LinearLayout.LayoutParams(0, -1, 1f));

        fillApps();
        refreshState();

        new Thread(new Runnable() {
            public void run() {
                Priv.detect(PipDeckActivity.this);
                ui.post(new Runnable() {
                    public void run() {
                        refreshState();
                    }
                });
            }
        }).start();
    }

    // ---------------- 头部 ----------------

    private View head() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(18), dp(30), dp(14), dp(10));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("画中画组件");
        t.setTextColor(TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        titleBox.addView(t);
        TextView s = new TextView(this);
        s.setText("PIP WIDGET · 位置锁定 · 不能拖动 · 大小五档");
        s.setTextColor(DIM);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        s.setPadding(0, dp(2), 0, 0);
        titleBox.addView(s);
        h.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView done = new TextView(this);
        done.setText("回桌面");
        done.setTextColor(0xFF2A1520);
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setGravity(Gravity.CENTER);
        done.setBackground(round(ACCENT, dp(18)));
        done.setPadding(dp(22), dp(9), dp(22), dp(9));
        done.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                goHome();
            }
        });
        h.addView(done);
        return h;
    }

    private View stateBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackground(round(0x9933203C, dp(12)));
        bar.setPadding(dp(18), dp(9), dp(18), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        bar.setLayoutParams(lp);

        stateView = new TextView(this);
        stateView.setTextColor(TEXT);
        stateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        bar.addView(stateView);

        hintView = new TextView(this);
        hintView.setTextColor(DIM);
        hintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        hintView.setPadding(0, dp(3), 0, 0);
        bar.addView(hintView);
        return bar;
    }

    private void refreshState() {
        if (stateView == null) return;
        String tag = Priv.modeTag();
        String who = (pkg == null || pkg.length() == 0) ? "组件空着" : ("组件里 · " + (label == null ? pkg : label));
        stateView.setText("通道 " + tag + " · " + who + " · " + PipDeck.POS_NAMES[Math.max(0, Math.min(8, pos))]
                + " " + PipDeck.SIZE_NAMES[Math.max(0, Math.min(PipDeck.SIZE_NAMES.length - 1, size))]);
        if (!PipDeck.channelOk()) {
            hintView.setText("现在没有 ROOT / Shizuku 通道，画中画开不起来。去「设置 → 外设·权限」把其中一条打通。");
        } else {
            hintView.setText("位置是锁死的，组件不能拖；大小五档随你调。挑一个应用，它就嵌进这块地方。");
        }
        if (preview != null) preview.invalidate();
    }

    // ---------------- 左侧控件 ----------------

    private TextView section(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(DIM);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        t.setPadding(0, dp(10), 0, dp(6));
        return t;
    }

    private View posGrid() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        for (int row = 0; row < 3; row++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 3; col++) {
                final int p = row * 3 + col;
                TextView b = new TextView(this);
                b.setText(PipDeck.POS_NAMES[p]);
                b.setGravity(Gravity.CENTER);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                b.setTextColor(TEXT);
                b.setBackground(round(pos == p ? ACCENT : CARD, dp(8)));
                b.setPadding(0, dp(7), 0, dp(7));
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        pos = p;
                        PipDeck.prefs(PipDeckActivity.this).edit().putInt(PipDeck.K_POS, pos).apply();
                        styleAll((LinearLayout) ((LinearLayout) v.getParent()).getParent());
                        refreshState();
                        if (pkg != null && pkg.length() > 0 && PipDeck.channelOk()) applyBounds(false);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (col > 0) lp.leftMargin = dp(6);
                r.addView(b, lp);
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            if (row > 0) rlp.topMargin = dp(6);
            box.addView(r, rlp);
        }
        return box;
    }

    private void styleAll(View posGridBox) {
        if (!(posGridBox instanceof LinearLayout)) return;
        LinearLayout box = (LinearLayout) posGridBox;
        for (int row = 0; row < box.getChildCount(); row++) {
            LinearLayout r = (LinearLayout) box.getChildAt(row);
            for (int col = 0; col < r.getChildCount(); col++) {
                int p = row * 3 + col;
                r.getChildAt(col).setBackground(round(pos == p ? ACCENT : CARD, dp(8)));
                ((TextView) r.getChildAt(col)).setTextColor(pos == p ? 0xFF2A1520 : TEXT);
            }
        }
    }

    private View sizeRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < PipDeck.SIZE_NAMES.length; i++) {
            final int idx = i;
            TextView b = new TextView(this);
            b.setText(PipDeck.SIZE_NAMES[i]);
            b.setGravity(Gravity.CENTER);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            b.setTextColor(size == i ? 0xFF2A1520 : TEXT);
            b.setBackground(round(size == i ? HOT : CARD, dp(8)));
            b.setPadding(0, dp(7), 0, dp(7));
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    size = idx;
                    PipDeck.prefs(PipDeckActivity.this).edit().putInt(PipDeck.K_SIZE, size).apply();
                    LinearLayout p = (LinearLayout) v.getParent();
                    for (int k = 0; k < p.getChildCount(); k++) {
                        boolean on = k == size;
                        p.getChildAt(k).setBackground(round(on ? HOT : CARD, dp(8)));
                        ((TextView) p.getChildAt(k)).setTextColor(on ? 0xFF2A1520 : TEXT);
                    }
                    refreshState();
                    if (pkg != null && pkg.length() > 0 && PipDeck.channelOk()) applyBounds(false);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = dp(6);
            r.addView(b, lp);
        }
        return r;
    }

    // ---------------- 右侧应用列表 ----------------

    private void fillApps() {
        appGrid.removeAllViews();
        List<PipDeck.App> list = PipDeck.apps(this);
        if (list.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("没查到能启动的应用");
            t.setTextColor(DIM);
            appGrid.addView(t);
            return;
        }
        int perRow = 4;
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                if (i > 0) rlp.topMargin = dp(8);
                appGrid.addView(row, rlp);
            }
            row.addView(appCell(list.get(i)), new LinearLayout.LayoutParams(0, -2, 1f));
        }
        for (int i = list.size() % perRow; i != 0 && i < perRow; i++) {
            View pad = new View(this);
            row.addView(pad, new LinearLayout.LayoutParams(0, -2, 1f));
        }
    }

    private View appCell(final PipDeck.App a) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(6), dp(10), dp(6), dp(10));
        boolean on = a.pkg.equals(pkg);
        box.setBackground(round(on ? 0x33B98CFF : CARD, dp(12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        if (a.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            box.addView(iv, lp);
        }
        TextView t = new TextView(this);
        String name = a.label == null ? a.pkg : a.label;
        if (name.length() > 7) name = name.substring(0, 7) + "…";
        t.setText(name);
        t.setTextColor(on ? ACCENT : TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.topMargin = dp(6);
        box.addView(t, tlp);
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                enter(a);
            }
        });
        return box;
    }

    // ---------------- 动作 ----------------

    private void enter(final PipDeck.App a) {
        if (!PipDeck.channelOk()) {
            toast("先打通 ROOT 或 Shizuku 通道");
            refreshState();
            return;
        }
        pkg = a.pkg;
        label = a.label;
        PipDeck.prefs(this).edit().putString(PipDeck.K_PKG, pkg)
                .putString(PipDeck.K_LABEL, label).apply();
        fillApps();
        refreshState();
        toast("正在把「" + label + "」放进槽位…");
        final int[] r = boundsPx();
        new Thread(new Runnable() {
            public void run() {
                final String out = PipDeck.launchAndPlace(PipDeckActivity.this, a.pkg, r[0], r[1], r[2], r[3]);
                ui.post(new Runnable() {
                    public void run() {
                        if (out != null && out.contains("ERR")) {
                            toast("没开起来：" + out);
                        } else if (out != null && out.contains("TID=") && !out.contains("TID=\n")) {
                            toast("已放进桌面 · " + PipDeck.POS_NAMES[pos] + "槽位");
                            // 键 3 已经回了桌面，这里只把自己收掉，别再按一次 home，否则窗口会被顶没
                            finish();
                        } else {
                            toast("应用已启动，位置可能还没落定，再点一次槽位试试");
                        }
                        refreshState();
                    }
                });
            }
        }).start();
    }

    /** 窗口落定后回桌面，让它看起来是嵌在桌面那块 */
    private void goHome() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
        }
        finish();
    }

    private int[] boundsPx() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        return PipDeck.bounds(this, pos, size, dm.widthPixels, dm.heightPixels);
    }

    private void applyBounds(final boolean full) {
        if (pkg == null || pkg.length() == 0) {
            toast("槽位里还没有应用");
            return;
        }
        if (!PipDeck.channelOk()) {
            toast("没有 ROOT / Shizuku 通道");
            return;
        }
        final int[] r = boundsPx();
        if (full) {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            r[0] = 0;
            r[1] = 0;
            r[2] = dm.widthPixels;
            r[3] = dm.heightPixels;
        }
        new Thread(new Runnable() {
            public void run() {
                final String out = PipDeck.resize(PipDeckActivity.this, pkg, r[0], r[1], r[2], r[3]);
                ui.post(new Runnable() {
                    public void run() {
                        if (out == null || out.contains("NOTASK") || !out.contains("OK")) {
                            toast("那个应用不在窗口里了，重新点它一次");
                        } else {
                            toast(full ? "已铺满全屏" : "已收回槽位");
                        }
                        refreshState();
                    }
                });
            }
        }).start();
    }

    private void doClose() {
        if (pkg == null || pkg.length() == 0) {
            toast("槽位里还没有应用");
            return;
        }
        final String p = pkg;
        new Thread(new Runnable() {
            public void run() {
                PipDeck.close(PipDeckActivity.this, p);
                ui.post(new Runnable() {
                    public void run() {
                        pkg = "";
                        label = "";
                        PipDeck.prefs(PipDeckActivity.this).edit()
                                .putString(PipDeck.K_PKG, "").putString(PipDeck.K_LABEL, "").apply();
                        fillApps();
                        refreshState();
                        toast("已关掉");
                    }
                });
            }
        }).start();
    }

    // ---------------- 槽位预览 ----------------

    private class PreviewView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        PreviewView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(CARD);
            RectF bg = new RectF(0, 0, w, h);
            c.drawRoundRect(bg, dp(12), dp(12), p);

            // 屏幕缩略图 16:9
            float sw = w - dp(20), sh = sw * 9f / 16f;
            if (sh > h - dp(20)) {
                sh = h - dp(20);
                sw = sh * 16f / 9f;
            }
            float ox = (w - sw) / 2f, oy = (h - sh) / 2f;
            p.setColor(0xFF0A1117);
            c.drawRoundRect(new RectF(ox, oy, ox + sw, oy + sh), dp(6), dp(6), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(LINE);
            c.drawRoundRect(new RectF(ox, oy, ox + sw, oy + sh), dp(6), dp(6), p);

            // 槽位
            int[] r = boundsPx();
            float k = sw / (float) getResources().getDisplayMetrics().widthPixels;
            RectF slot = new RectF(ox + r[0] * k, oy + r[1] * k, ox + r[2] * k, oy + r[3] * k);
            Path cut = cut(slot, dp(5));
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x33B98CFF);
            c.drawPath(cut, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.4f));
            p.setColor(ACCENT);
            c.drawPath(cut, p);

            // 标签
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(dp(9));
            p.setColor(0xFFFFFFFF);
            String nm = (label == null || label.length() == 0) ? "空槽位" : label;
            c.drawText(nm, slot.left + dp(5), slot.top + dp(12), p);
        }

        private Path cut(RectF r, float c) {
            Path p = new Path();
            p.moveTo(r.left + c, r.top);
            p.lineTo(r.right, r.top);
            p.lineTo(r.right, r.bottom - c);
            p.lineTo(r.right - c, r.bottom);
            p.lineTo(r.left, r.bottom);
            p.lineTo(r.left, r.top + c);
            p.close();
            return p;
        }
    }

    // ---------------- 小工具 ----------------

    private View action(String text, int color, final Runnable run) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(0xFF0B1015);
        t.setBackground(round(color, dp(10)));
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                run.run();
            }
        });
        return t;
    }

    private android.graphics.drawable.GradientDrawable round(int color, float radius) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
