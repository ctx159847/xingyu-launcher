package com.bai.handheldreplica;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * 战绩中心 · 数据源直连版。
 *
 * 结构：数据源网格 → 接入教程 → 凭据配置 + 拉取 → 角色点评 → 已接入数据（只读）。
 * 不再有「手动登记段位/胜场」那一套，所有数字都来自真实接口。
 */
public class GameStatsActivity extends Activity {

    private SharedPreferences sp;
    private HomeSkin skin;
    private int accent;
    private LinearLayout list;
    private TextView verdict;

    private int srcIdx = 4;
    private TextView[] srcName, srcBadge;
    private LinearLayout[] srcCards;
    private TextView tutTitle, tutBody;
    private EditText idField, keyField, sessField, regField, urlField;
    private LinearLayout idBox, keyBox, sessBox, regBox, urlBox;
    private TextView apiStatus, pullBtn, autoBtn;

    private static GameStatsActivity LIVE;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SystemBarsV2.apply(getWindow());
        LIVE = this;
        sp = getSharedPreferences(GameStats.PREFS, MODE_PRIVATE);
        skin = HomeSkin.get(sp.getInt("gamer_theme", 0));
        accent = skin.primary;
        srcIdx = GameApi.srcIndex(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(grad(0xFF04070C, 0xFF0B1A24));
        setContentView(root);

        // ============ 顶栏 ============
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(20), dp(14), dp(18), dp(10));
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        TextView t1 = new TextView(this);
        t1.setText("战绩中心");
        t1.setTextColor(0xFFEDF7FF);
        t1.setTextSize(21);
        t1.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        titles.addView(t1);
        TextView t2 = new TextView(this);
        t2.setText("COMBAT RECORD · " + GameApi.IDS.length + " 个源 · 直连拉取");
        t2.setTextColor(withAlpha(accent, 0xC0));
        t2.setTextSize(10);
        t2.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams t2lp = new LinearLayout.LayoutParams(-1, -2);
        t2lp.topMargin = dp(3);
        titles.addView(t2, t2lp);

        TextView done = button("完成", true, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        top.addView(done);

        // 顶部霓虹分隔线
        View line = new View(this);
        line.setBackground(gradH(withAlpha(accent, 0x00), withAlpha(accent, 0xAA)));
        root.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));

        // ============ 主体 ============
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, 0, 1);
        root.addView(sv, svlp);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(12), dp(16), dp(8));
        sv.addView(list, new LinearLayout.LayoutParams(-1, -2));

        buildSources();
        buildTutorial();
        buildConfig();
        buildVerdict();
        selectSrc(srcIdx);
        rebuild();

        // ============ 底栏 ============
        View bot = new View(this);
        bot.setBackground(gradH(withAlpha(accent, 0x00), withAlpha(accent, 0x66)));
        root.addView(bot, new LinearLayout.LayoutParams(-1, dp(1)));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(10), dp(16), dp(12));
        root.addView(bar);
        bar.addView(button("去问 AI 点评", true, new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(GameStatsActivity.this, AiChatActivity.class);
                i.putExtra("ask", "点评一下我的战绩");
                startActivity(i);
            }
        }));
        bar.addView(button("打开怀旧街机", false, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(GameStatsActivity.this, ArcadeActivity.class));
            }
        }));
        bar.addView(button("⚡ 一键探测", false, new View.OnClickListener() {
            public void onClick(View v) {
                showProbe();
            }
        }));

        // 调试 / 快捷入口：am start --es src hsr --es pid 101055330 --ez auto true
        Intent it = getIntent();
        if (it != null && it.hasExtra("src")) {
            String s = it.getStringExtra("src");
            for (int i = 0; i < GameApi.IDS.length; i++) {
                if (GameApi.IDS[i].equals(s)) {
                    selectSrc(i);
                    break;
                }
            }
            String pidX = it.getStringExtra("pid");
            if (pidX != null && pidX.length() > 0) {
                idField.setText(pidX);
                GameApi.save(this, GameApi.IDS[srcIdx], pidX, text(keyField),
                        text(sessField), text(regField), text(urlField));
            }
            if (it.getBooleanExtra("auto", false)) pullNow();
        }
    }

    // ================= 一键探测 =================

    private void showProbe() {
        showLog("⚡ API 一键探测",
                "AUTO PROBE · 逐个源试连通，顺带查凭据齐不齐；缺 Key 点下面按钮去领",
                new Starter() {
                    public void go(GameApi.Probe cb) {
                        GameApi.probeAll(GameStatsActivity.this, cb);
                    }
                });
    }

    private void showAutoWzry() {
        showLog("⚡ 王者荣耀 · 一键获取",
                "SCRIPT · 读 Key 与营地登录态 → 自动查角色 → 拉最近对局 → 写进战绩库",
                new Starter() {
                    public void go(GameApi.Probe cb) {
                        GameApi.autoWzry(GameStatsActivity.this, cb);
                    }
                });
    }

    private interface Starter {
        void go(GameApi.Probe cb);
    }

    private void showLog(String title, String subText, final Starter starter) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = grad(0xFF060C12, 0xFF0F1D28);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), withAlpha(accent, 0x66));
        box.setBackground(bg);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFEDF7FF);
        t.setTextSize(16);
        t.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        box.addView(t);

        TextView sub = new TextView(this);
        sub.setText(subText);
        sub.setTextColor(withAlpha(accent, 0xBB));
        sub.setTextSize(9.5f);
        sub.setTypeface(Typeface.MONOSPACE);
        sub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(4);
        box.addView(sub, slp);

        View rule = new View(this);
        rule.setBackground(gradH(withAlpha(accent, 0x00), withAlpha(accent, 0x99)));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, dp(1));
        rlp.topMargin = dp(9);
        box.addView(rule, rlp);

        final LinearLayout lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        lines.setPadding(0, dp(8), 0, 0);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(lines);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, dp(196));
        svlp.topMargin = dp(2);
        box.addView(sv, svlp);

        final TextView spin = new TextView(this);
        spin.setText("◇ 正在探测…");
        spin.setTextColor(0xFF9FB6C6);
        spin.setTextSize(11.5f);
        spin.setLineSpacing(dp(4), 1f);
        lines.addView(spin);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(12);
        box.addView(btns, blp);

        TextView apz = button("去领 apizero Key", false, new View.OnClickListener() {
            public void onClick(View v) {
                openUrl("https://apizero.cn/");
            }
        });
        btns.addView(apz);
        TextView close = button("关闭", true, new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.leftMargin = dp(6);
        clp.weight = 0;
        btns.addView(close, clp);
        // 把两个外链按钮推到左边、关闭按钮靠右
        btns.setWeightSum(1f);

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            int maxW = dp(560);
            int dw = Math.min((int) (getResources().getDisplayMetrics().widthPixels * 0.88), maxW);
            w.setLayout(dw, -2);
        }
        d.show();

        starter.go(new GameApi.Probe() {
            public void line(final String text) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (spin.getParent() != null) lines.removeView(spin);
                        TextView v = new TextView(GameStatsActivity.this);
                        v.setText(text);
                        boolean ok = text.startsWith("✓");
                        v.setTextColor(ok ? 0xFF6DF7C0 : 0xFFC7D8E5);
                        v.setTextSize(11.5f);
                        v.setLineSpacing(dp(3), 1f);
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                        lp.topMargin = dp(4);
                        lines.addView(v, lp);
                    }
                });
            }

            public void done() {
                runOnUiThread(new Runnable() {
                    public void run() {
                        TextView v = new TextView(GameStatsActivity.this);
                        v.setText("— 探测结束。绿的能直接用，✕ 的按上面教程补凭据或自抓地址。");
                        v.setTextColor(withAlpha(accent, 0xCC));
                        v.setTextSize(10.5f);
                        v.setTypeface(Typeface.MONOSPACE);
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                        lp.topMargin = dp(9);
                        lines.addView(v, lp);
                    }
                });
            }
        });
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            toast("没有可用的浏览器");
        }
    }

    // ================= 数据源网格 =================

    private void buildSources() {
        section("数据源", "SOURCES · " + GameApi.IDS.length + " 个");

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        list.addView(grid);

        srcCards = new LinearLayout[GameApi.IDS.length];
        srcName = new TextView[GameApi.IDS.length];
        srcBadge = new TextView[GameApi.IDS.length];

        int perRow = 2;
        for (int r = 0; r * perRow < GameApi.IDS.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            if (r > 0) rlp.topMargin = dp(8);
            grid.addView(row, rlp);
            for (int c = 0; c < perRow; c++) {
                int i = r * perRow + c;
                if (i >= GameApi.IDS.length) break;
                final int idx = i;
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(11), dp(9), dp(11), dp(9));
                card.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        selectSrc(idx);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (c > 0) lp.leftMargin = dp(8);
                row.addView(card, lp);
                srcCards[i] = card;

                LinearLayout head = new LinearLayout(this);
                head.setOrientation(LinearLayout.HORIZONTAL);
                head.setGravity(Gravity.CENTER_VERTICAL);
                card.addView(head);
                TextView nm = new TextView(this);
                nm.setText(GameApi.NAMES[i]);
                nm.setTextSize(13);
                nm.setTextColor(0xFFE4F1FA);
                nm.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                head.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
                srcName[i] = nm;
                TextView badge = new TextView(this);
                badge.setText("●");
                badge.setTextSize(9);
                badge.setTextColor(0xFF2A3A46);
                head.addView(badge);
                srcBadge[i] = badge;

                TextView pv = new TextView(this);
                pv.setText(GameApi.PROVIDER[i]);
                pv.setTextSize(9.5f);
                pv.setTextColor(0xFF6E8494);
                pv.setTypeface(Typeface.MONOSPACE);
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
                plp.topMargin = dp(3);
                card.addView(pv, plp);

                TextView sb = new TextView(this);
                sb.setText(GameApi.SUB[i]);
                sb.setTextSize(10.5f);
                sb.setTextColor(0xFF8FA6B6);
                sb.setLineSpacing(dp(2), 1f);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
                slp.topMargin = dp(4);
                card.addView(sb, slp);
            }
        }
    }

    private void selectSrc(int idx) {
        srcIdx = Math.max(0, Math.min(GameApi.IDS.length - 1, idx));
        GameApi.setSrc(this, srcIdx);
        String src = GameApi.IDS[srcIdx];

        for (int i = 0; i < srcCards.length; i++) {
            boolean on = i == srcIdx;
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.RECTANGLE);
            d.setColor(on ? withAlpha(accent, 0x1F) : 0xFF0B121A);
            d.setCornerRadius(dp(12));
            d.setStroke(dp(1), on ? withAlpha(accent, 0xEE) : 0xFF1B2934);
            srcCards[i].setBackground(d);
            srcName[i].setText((on ? "▸ " : "") + GameApi.NAMES[i]);
            srcName[i].setTextColor(on ? withAlpha(accent, 0xFF) : 0xFFE4F1FA);
            srcBadge[i].setTextColor(GameApi.hasData(this, i) ? 0xFF6DF7C0 : 0xFF2A3A46);
        }

        tutTitle.setText("▍接入教程 · " + GameApi.NAMES[srcIdx] + " / " + GameApi.PROVIDER[srcIdx]);
        tutBody.setText(GameApi.TUTORIAL[srcIdx]);

        idField.setHint(GameApi.ID_HINT[srcIdx]);
        idField.setText(GameApi.playerId(this, src));
        keyField.setText(GameApi.apiKey(this, src));
        sessField.setText(GameApi.session(this));
        regField.setText(GameApi.region(this, src));
        regField.setHint(GameApi.REGION_HINT[srcIdx].length() > 0 ? GameApi.REGION_HINT[srcIdx] : "平台代号");
        urlField.setText(GameApi.customUrl(this, src));

        keyBox.setVisibility(GameApi.NEED_KEY[srcIdx] ? View.VISIBLE : View.GONE);
        sessBox.setVisibility(GameApi.NEED_SESSION[srcIdx] ? View.VISIBLE : View.GONE);
        regBox.setVisibility(GameApi.NEED_REGION[srcIdx] ? View.VISIBLE : View.GONE);
        urlBox.setVisibility(GameApi.NEED_URL[srcIdx] ? View.VISIBLE : View.GONE);

        if (autoBtn != null) {
            autoBtn.setVisibility("wzry".equals(src) ? View.VISIBLE : View.GONE);
        }

        apiStatus.setText("○ 填好信息后点右边「拉取」");
        apiStatus.setTextColor(0xFF7A91A1);
        pullBtn.setText("拉取");
        pullBtn.setEnabled(true);
    }

    // ================= 教程 =================

    private void buildTutorial() {
        LinearLayout c = card();
        tutTitle = new TextView(this);
        tutTitle.setText("▍接入教程");
        tutTitle.setTextColor(withAlpha(accent, 0xFF));
        tutTitle.setTextSize(13);
        tutTitle.setTypeface(Typeface.MONOSPACE);
        c.addView(tutTitle);

        tutBody = new TextView(this);
        tutBody.setTextColor(0xFFB7CCD9);
        tutBody.setTextSize(11);
        tutBody.setTypeface(Typeface.MONOSPACE);
        tutBody.setLineSpacing(dp(4), 1f);
        tutBody.setBackground(round(0xFF060C13, 10, 1, withAlpha(accent, 0x24)));
        tutBody.setPadding(dp(11), dp(9), dp(11), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        c.addView(tutBody, lp);
    }

    // ================= 配置 =================

    private void buildConfig() {
        LinearLayout c = card();
        TextView title = new TextView(this);
        title.setText("▍凭据与拉取 · CREDENTIALS");
        title.setTextColor(withAlpha(accent, 0xFF));
        title.setTextSize(13);
        title.setTypeface(Typeface.MONOSPACE);
        c.addView(title);

        idField = field("", "玩家 ID");
        idBox = labeled("玩家 ID / 账号", idField);
        c.addView(idBox);

        keyField = field("", "API Key");
        keyBox = labeled("API Key", keyField);
        c.addView(keyBox);

        sessField = field("", "ssoopenid=xxx;ssotoken=xxx");
        sessBox = labeled("王者营地登录态 session", sessField);
        c.addView(sessBox);

        regField = field("", "平台代号");
        regBox = labeled("区域 / 平台", regField);
        c.addView(regBox);

        urlField = field("", "https://...");
        urlBox = labeled("接口地址（{id} 会被替换成玩家 ID）", urlField);
        c.addView(urlBox);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(10);
        c.addView(btns, blp);

        apiStatus = new TextView(this);
        apiStatus.setText("○ 填好信息后点右边「拉取」");
        apiStatus.setTextColor(0xFF7A91A1);
        apiStatus.setTextSize(11);
        apiStatus.setLineSpacing(dp(3), 1f);
        btns.addView(apiStatus, new LinearLayout.LayoutParams(0, -2, 1f));

        pullBtn = button("拉取", true, new View.OnClickListener() {
            public void onClick(View v) {
                pullNow();
            }
        });
        autoBtn = button("⚡ 一键获取", false, new View.OnClickListener() {
            public void onClick(View v) {
                showAutoWzry();
            }
        });
        btns.addView(autoBtn);
        btns.addView(pullBtn);
    }

    private void pullNow() {
        if (pullBtn != null) {
            pullBtn.setEnabled(false);
            pullBtn.setText("拉取中");
        }
        if (apiStatus != null) {
            apiStatus.setText("拉取中… " + GameApi.NAMES[srcIdx]);
            apiStatus.setTextColor(withAlpha(accent, 0xDD));
        }
        GameApi.save(this, GameApi.IDS[srcIdx], text(idField), text(keyField),
                text(sessField), text(regField), text(urlField));
        GameApi.pull(this, srcIdx);
    }

    static void onApiResult(boolean ok, String msg, String game, GameStats.Rec rec) {
        GameStatsActivity a = LIVE;
        if (a == null) return;
        if (a.apiStatus != null) {
            a.apiStatus.setText((ok ? "✓ " : "✕ ") + msg);
            a.apiStatus.setTextColor(ok ? 0xFF6DF7C0 : 0xFFFF7B7B);
        }
        if (a.pullBtn != null) {
            a.pullBtn.setText("拉取");
            a.pullBtn.setEnabled(true);
        }
        a.selectSrcColorOnly();
        if (ok) a.rebuild();
    }

    /** 刷新一下已接入小绿点，不动选中态 */
    private void selectSrcColorOnly() {
        if (srcBadge == null) return;
        for (int i = 0; i < srcBadge.length; i++) {
            srcBadge[i].setTextColor(GameApi.hasData(this, i) ? 0xFF6DF7C0 : 0xFF2A3A46);
        }
    }

    // ================= 点评 =================

    private void buildVerdict() {
        LinearLayout c = card();
        TextView title = new TextView(this);
        title.setText("▍角色点评 · VERDICT");
        title.setTextColor(withAlpha(accent, 0xFF));
        title.setTextSize(13);
        title.setTypeface(Typeface.MONOSPACE);
        c.addView(title);

        verdict = new TextView(this);
        verdict.setTextColor(0xFFDCEBF6);
        verdict.setTextSize(13);
        verdict.setLineSpacing(dp(5), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        c.addView(verdict, lp);
    }

    // ================= 已接入数据（只读） =================

    private void rebuild() {
        while (list.getChildCount() > 5) list.removeViewAt(list.getChildCount() - 1);

        ArrayList<GameStats.Rec> recs = GameStats.load(this);

        // 点评
        StringBuilder sb = new StringBuilder();
        sb.append(personaName()).append("：");
        if (recs.isEmpty()) {
            sb.append("还没有数据。挑一个源、填 ID、点「拉取」，拉回来我再点评。");
        } else {
            sb.append('\n');
            for (GameStats.Rec r : recs) {
                sb.append("· ").append(r.line());
                if (r.recent.length() > 0 && (r.extra == null || r.extra.length() == 0)) {
                    sb.append("，最近一场").append(r.recent);
                }
                sb.append('\n');
            }
            sb.append(verdictOf(recs));
        }
        verdict.setText(sb.toString());

        section("已接入数据", recs.isEmpty() ? "DATA · 空" : "DATA · " + recs.size() + " 条");        if (recs.isEmpty()) {
            LinearLayout empty = card();
            TextView e = new TextView(this);
            e.setText("拉过一次，段位、胜率、KDA、角色练度就存在这里，随时能翻。");
            e.setTextColor(0xFF7A91A1);
            e.setTextSize(11.5f);
            e.setLineSpacing(dp(4), 1f);
            empty.addView(e);
            return;
        }
        for (final GameStats.Rec r : recs) dataCard(r);
    }

    private void dataCard(final GameStats.Rec r) {
        LinearLayout c = card();

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(head);

        TextView nm = new TextView(this);
        nm.setText(r.game);
        nm.setTextSize(15);
        nm.setTextColor(0xFFEDF7FF);
        nm.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        head.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView src = new TextView(this);
        src.setText(r.src == null || r.src.length() == 0 ? "" : ("◈ " + r.src));
        src.setTextSize(9.5f);
        src.setTextColor(withAlpha(accent, 0xBB));
        src.setTypeface(Typeface.MONOSPACE);
        head.addView(src);

        TextView main = new TextView(this);
        main.setText(mainLine(r));
        main.setTextSize(12);
        main.setTextColor(0xFFBCD3E2);
        main.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
        mlp.topMargin = dp(6);
        c.addView(main, mlp);

        if (r.detail != null && r.detail.length() > 0) {
            TextView det = new TextView(this);
            StringBuilder db = new StringBuilder();
            String[] rows = r.detail.split("\n");
            for (int i = 0; i < rows.length; i++) {
                if (i > 0) db.append('\n');
                db.append("▸ ").append(rows[i]);
            }
            det.setText(db.toString());
            det.setTextSize(11.5f);
            det.setTextColor(0xFFAEC4D3);
            det.setTypeface(Typeface.MONOSPACE);
            det.setLineSpacing(dp(4), 1f);
            det.setBackground(round(0xFF060C13, 10, 1, withAlpha(accent, 0x26)));
            det.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
            dlp.topMargin = dp(8);
            c.addView(det, dlp);
        }

        if (r.rank != null && r.rank.length() > 0) {
            TextView rank = new TextView(this);
            rank.setText(r.rank);
            rank.setTextSize(18);
            rank.setTextColor(withAlpha(accent, 0xFF));
            rank.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(6);
            c.addView(rank, rlp);
        }

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
        flp.topMargin = dp(8);
        c.addView(foot, flp);

        TextView time = new TextView(this);
        time.setText(when(r.at));
        time.setTextSize(9.5f);
        time.setTextColor(0xFF63798A);
        time.setTypeface(Typeface.MONOSPACE);
        foot.addView(time, new LinearLayout.LayoutParams(0, -2, 1f));

        int idx = srcOf(r.game);
        if (idx >= 0) {
            foot.addView(button("刷新", false, new View.OnClickListener() {
                public void onClick(View v) {
                    selectSrc(srcOf(r.game));
                    pullNow();
                }
            }));
        }
        foot.addView(button("删除", false, new View.OnClickListener() {
            public void onClick(View v) {
                GameStats.remove(GameStatsActivity.this, r.game);
                toast("已删除 " + r.game);
                rebuild();
            }
        }));
    }

    private int srcOf(String game) {
        for (int i = 0; i < GameApi.GAME_OF.length; i++) if (GameApi.GAME_OF[i].equals(game)) return i;
        return -1;
    }

    private String mainLine(GameStats.Rec r) {
        StringBuilder sb = new StringBuilder();
        if (r.extra != null && r.extra.length() > 0) {
            sb.append(r.extra);
            if (r.recordText().length() > 0 && r.total() > 0) sb.append(" · ").append(r.recordText());
            if (r.ratePct() >= 0) sb.append(" · 胜率 ").append(r.ratePct()).append("%");
            if (r.kd > 0) sb.append(" · ").append(r.kdText());
        } else {
            sb.append(r.recordText());
            if (r.ratePct() >= 0) sb.append(" · 胜率 ").append(r.ratePct()).append("%");
            if (r.kd > 0) sb.append(" · ").append(r.kdText());
            if (r.recent.length() > 0) sb.append(" · 最近一场").append(r.recent);
        }
        if (r.note != null && r.note.length() > 0) sb.append("\n").append(r.note);
        return sb.toString();
    }

    private String when(long at) {
        if (at <= 0) return "";
        return new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(at)) + " 拉取";
    }

    private String personaName() {
        int p = GreetingGen.personaOf(this);
        return p == 0 ? "星岚" : p == 1 ? "小柠" : p == 2 ? "金曜" : p == 3 ? "阿焰" : "夜幽";
    }

    private String verdictOf(ArrayList<GameStats.Rec> recs) {
        GameStats.Rec top = recs.get(0);
        for (GameStats.Rec r : recs) if (r.at > top.at) top = r;
        int p = top.ratePct();
        int pid = GreetingGen.personaOf(this);
        boolean pve = top.extra != null && top.extra.length() > 0 && top.total() <= 0;
        if (pve) {
            switch (pid) {
                case 1: return "练度我看到了，下一步想冲哪层？";
                case 2: return "练度还行，深渊要再往上压一层。";
                case 3: return "数据挺齐，缺一件好装备就不是这个数了。";
                default: return "凡人，等级只证明你练过，词条才决定你过得去过不去。";
            }
        }
        switch (pid) {
            case 0: return p >= 60 ? "胜率六成以上，这套打法能上分，别乱改。" : "胜率压不住五成，先收窄英雄池。";
            case 1: return p >= 60 ? "老板这个胜率好猛！继续保持！" : "别慌老板，连败之后必有连胜！";
            case 2: return p >= 60 ? "哼，数据还算拿得出手。" : "哼，这种胜率也敢摆出来？本小姐教你怎么赢。";
            case 3: return p >= 60 ? "兄弟这胜率硬气！继续冲！" : "输就输，兄弟再来十把！";
            default: return p >= 60 ? "凡人的手，已经在往上走了。" : "宿命压着你，改命只能靠再来一局。";
        }
    }

    @Override
    protected void onDestroy() {
        if (LIVE == this) LIVE = null;
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        LIVE = this;
        selectSrcColorOnly();
    }

    // ================= 组件 =================

    private void section(String cn, String en) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(6);
        rlp.bottomMargin = dp(8);
        row.setLayoutParams(rlp);

        View bar = new View(this);
        bar.setBackground(grad(accent, withAlpha(accent, 0x22)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(3), dp(13));
        blp.rightMargin = dp(7);
        row.addView(bar, blp);

        TextView t = new TextView(this);
        t.setText(cn);
        t.setTextColor(0xFFE9F5FF);
        t.setTextSize(14);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        row.addView(t);

        TextView e = new TextView(this);
        e.setText("  " + en);
        e.setTextColor(0xFF5F7688);
        e.setTextSize(9);
        e.setTypeface(Typeface.MONOSPACE);
        row.addView(e);

        list.addView(row);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColors(new int[]{0xFF0E1721, 0xFF0A1119});
        d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        d.setCornerRadius(dp(14));
        d.setStroke(dp(1), withAlpha(accent, 0x33));
        c.setBackground(d);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        list.addView(c);
        return c;
    }

    private LinearLayout labeled(String label, EditText f) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(0xFF6E8494);
        t.setTextSize(10);
        t.setTypeface(Typeface.MONOSPACE);
        box.addView(t);
        box.addView(f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        box.setLayoutParams(lp);
        return box;
    }

    private EditText field(String value, String hint) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setHintTextColor(0xFF44525E);
        e.setTextColor(0xFFE6F4FF);
        e.setTextSize(12.5f);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setBackground(round(0xFF070D13, 9, 1, 0xFF1E2C38));
        e.setPadding(dp(10), dp(8), dp(10), dp(8));
        return e;
    }

    private String text(EditText e) {
        return e == null || e.getText() == null ? "" : e.getText().toString().trim();
    }

    private TextView button(String label, boolean primary, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(12.5f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(15), dp(8), dp(15), dp(8));
        if (primary) {
            t.setTextColor(0xFF04121A);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.RECTANGLE);
            d.setColors(new int[]{withAlpha(accent, 0xFF), withAlpha(accent, 0xCC)});
            d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            d.setCornerRadius(dp(9));
            t.setBackground(d);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        } else {
            t.setTextColor(0xFFD3E5F2);
            t.setBackground(round(0x00131C27, 9, 1, withAlpha(accent, 0x66)));
        }
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private GradientDrawable round(int color, int radius, int strokeW, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (strokeW > 0) d.setStroke(dp(strokeW), strokeColor);
        return d;
    }

    private GradientDrawable grad(int from, int to) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColors(new int[]{from, to});
        d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        return d;
    }

    private GradientDrawable gradH(int from, int to) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColors(new int[]{from, to});
        d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        return d;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
