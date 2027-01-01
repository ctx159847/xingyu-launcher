package com.bai.handheldreplica;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 启动入口（点桌面图标进来的那一页）。
 *
 * 以前这一页只做一件事：抢默认桌面，抢不到就 toast「Root 授权失败」然后自己关掉 ——
 * 没 root 的人等于进不去。现在改成「不拦人」：
 *   1) 已经是默认桌面：静默进主界面；
 *   2) 不是默认桌面、但之前看过这张说明：也直接进主界面，当普通应用用；
 *   3) 第一次来：给一张启用页，能静默设默认桌面（ROOT / Shizuku）就设，设不了就走
 *      系统 RoleManager 授权框；不想设就点「直接进入桌面」。
 * 权限：ROOT > Shizuku > 普通，三者都能进，只是系统级功能会降级。
 */
public class ActivateActivity extends Activity {

    private static final String PREFS = "handheld_replica_prefs";
    private static final int REQ_ROLE = 0x388;

    private SharedPreferences prefs;
    private HomeSkin skin;
    private TextView homeLine, permLine, shzLine, tipLine;
    private TextView enterBtn, roleBtn, shzBtn;
    private boolean entering;
    private boolean uiBuilt;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SystemBarsV2.apply(getWindow());
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        skin = HomeSkin.get(prefs.getInt("gamer_theme", 0));
        if (HomeSwitcher.isSelfHome(this) || prefs.getBoolean("activate_seen", false)) {
            enter();
            return;
        }
        buildUi();
        new Thread(new Runnable() {
            public void run() {
                try {
                    Priv.detect(ActivateActivity.this);
                } catch (Throwable ignore) {
                }
                post(new Runnable() {
                    public void run() {
                        refresh();
                    }
                });
            }
        }).start();
    }

    protected void onResume() {
        super.onResume();
        if (uiBuilt) refresh();
    }

    private void post(Runnable r) {
        try {
            new Handler(Looper.getMainLooper()).post(r);
        } catch (Throwable t) {
            r.run();
        }
    }

    // ================= 界面 =================

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        uiBuilt = true;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF05080D);

        // 顶部一条主题色渐变，跟桌面风格对齐
        View strip = new View(this);
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{skin.primary, skin.secondary});
        strip.setBackground(gd);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        root.addView(strip, slp);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(dp(28), dp(26), dp(28), dp(26));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable cbg = new android.graphics.drawable.GradientDrawable();
        cbg.setCornerRadius(dp(skin.round ? 18 : 6));
        cbg.setColor(0xF20A1018);
        cbg.setStroke(dp(1), skin.primary);
        card.setBackground(cbg);
        card.setPadding(dp(26), dp(22), dp(26), dp(20));

        TextView title = new TextView(this);
        title.setText("星屿桌面");
        title.setTextSize(24);
        title.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD));
        title.setTextColor(skin.primary);
        card.addView(title);

        TextView sub = new TextView(this);
        sub.setText("启用 · 一次就好，之后点图标直接进桌面");
        sub.setTextSize(12);
        sub.setTextColor(skin.textDim);
        sub.setPadding(0, dp(4), 0, dp(14));
        card.addView(sub);

        homeLine = line(card, 13);
        permLine = line(card, 13);
        shzLine = line(card, 13);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(0, dp(14), 0, 0);

        enterBtn = button("直接进入桌面", true);
        enterBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean("activate_seen", true).apply();
                enter();
            }
        });
        btns.addView(enterBtn, new LinearLayout.LayoutParams(-2, dp(46)));

        roleBtn = button("设为默认桌面", false);
        roleBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                prefs.edit().putBoolean("activate_seen", true).apply();
                takeOver();
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, dp(46));
        rlp.leftMargin = dp(10);
        btns.addView(roleBtn, rlp);

        shzBtn = button("Shizuku 授权", false);
        shzBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!Priv.shizukuInstalled) {
                    Priv.openShizuku(ActivateActivity.this);
                    toast("先装 Shizuku 并启动它，再回来点这里");
                    return;
                }
                if (!Priv.shizukuAlive) {
                    Priv.openShizuku(ActivateActivity.this);
                    toast("Shizuku 没在运行，先在它里面点「启动」");
                    return;
                }
                Priv.requestShizuku(ActivateActivity.this);
                toast("已发起授权请求，回到这里再点「设为默认桌面」");
            }
        });
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(-2, dp(46));
        slp2.leftMargin = dp(10);
        btns.addView(shzBtn, slp2);
        card.addView(btns);

        tipLine = new TextView(this);
        tipLine.setTextSize(11);
        tipLine.setTextColor(skin.textDim);
        tipLine.setLineSpacing(dp(3), 1f);
        tipLine.setPadding(0, dp(14), 0, 0);
        tipLine.setText("没 root 也能用：把它当普通桌面应用启动，除「静默改默认桌面」「改导航模式」"
                + "这类系统级操作外，桌面、应用抽屉、AI 台、战绩、街机全部照常。"
                + "\n想彻底替代系统桌面：装 Shizuku 并授权，或在系统「默认应用 → 主屏幕应用」里选星屿。");
        card.addView(tipLine);

        wrap.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.addView(wrap);
        root.addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private TextView line(LinearLayout parent, int size) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(skin.textMain);
        t.setPadding(0, dp(3), 0, dp(3));
        parent.addView(t);
        return t;
    }

    private TextView button(String text, boolean primary) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(20), 0, dp(20), 0);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(skin.round ? 12 : 4));
        if (primary) {
            bg.setColor(skin.primary);
            b.setTextColor(0xFF06121B);
        } else {
            bg.setColor(0xFF101B25);
            bg.setStroke(dp(1), HomeSkin.withAlpha(skin.primary, 0xCC));
            b.setTextColor(skin.textMain);
        }
        b.setBackground(bg);
        return b;
    }

    // ================= 状态 =================

    private void refresh() {
        if (!uiBuilt) return;
        String cur = HomeSwitcher.currentHome(this);
        boolean self = getPackageName().equals(cur);
        homeLine.setText("默认桌面：" + (self ? "星屿桌面 ✔"
                : (cur.length() == 0 ? "未识别" : HomeSwitcher.appName(this, cur))));

        String mode;
        if (Priv.rootOk) mode = "ROOT（全功能）";
        else if (Priv.shizukuAlive && Priv.shizukuGranted) mode = "Shizuku（shell 级，够用）";
        else mode = "普通权限（功能可用，系统级操作需授权）";
        permLine.setText("权限通道：" + mode);

        if (Priv.shizukuInstalled) {
            shzLine.setText("Shizuku：" + (Priv.shizukuAlive
                    ? (Priv.shizukuGranted ? "已运行并授权 ✔" : "已运行，待授权")
                    : "已安装，未运行")
                    + (Priv.shizukuErr.length() > 0 ? "（" + Priv.shizukuErr + "）" : ""));
        } else {
            shzLine.setText("Shizuku：未安装（不想 root 的话装它最省事）");
        }
        shzBtn.setVisibility(View.VISIBLE);
        roleBtn.setText(self ? "已设为默认桌面" : "设为默认桌面");
    }

    // ================= 动作 =================

    /** 静默抢默认桌面：ROOT 走 su，无 root 走 Shizuku 的 cmd role，都不行就弹系统授权框 */
    private void takeOver() {
        if (HomeSwitcher.isSelfHome(this)) {
            toast("本来就是默认桌面");
            return;
        }
        final String pkg = getPackageName();
        roleBtn.setEnabled(false);        new Thread(new Runnable() {
            public void run() {
                boolean ok = false;
                try {
                    ok = HomeSwitcher.trySilentTakeOver(ActivateActivity.this);
                } catch (Throwable ignore) {
                }
                final boolean done = ok || HomeSwitcher.isSelfHome(ActivateActivity.this);
                post(new Runnable() {
                    public void run() {
                        roleBtn.setEnabled(true);
                        refresh();
                        if (done) {
                            toast("已设为默认桌面，按 Home 就回星屿");
                            enter();
                        } else {
                            // 没有静默通道：先让系统弹「设为默认主屏幕」授权框；
                            // 有些 ROM 直接屏蔽了 RoleManager，那就退到系统「主屏幕应用」页
                            if (!HomeSwitcher.requestSelfRole(ActivateActivity.this)) {
                                HomeSwitcher.openHomeSettings(ActivateActivity.this);
                            }
                            setShzHint();
                        }
                    }
                });
            }
        }).start();
    }

    private void setShzHint() {
        toast(Priv.rootOk ? "系统没放行，试试下面的授权框"
                : "没 root：装 Shizuku 授权后能静默设置，或直接在系统里选");
    }

    private void enter() {
        if (entering) return;
        entering = true;
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
        } catch (Throwable t) {
            toast("启动失败：" + t.getClass().getSimpleName());
        }
        finish();
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_ROLE) return;
        refresh();
        if (res == RESULT_OK || HomeSwitcher.isSelfHome(this)) enter();
        else toast("没选上也没关系，点「直接进入桌面」照样能用");
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignore) {
        }
    }
}
