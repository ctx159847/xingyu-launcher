package com.bai.handheldreplica;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 怀旧街机厅。
 * 上区：小霸王在线（www.wexyx.com 的 FC/SFC/GBC 在线模拟器，直接内嵌官方游玩页，1635 款）。
 * 下区：本地离线小游戏（assets/arcade2，第三方开源单文件 HTML5，纯键盘 -> 这里套一层原生虚拟手柄）。
 */
public class ArcadeActivity extends Activity {

    static final String HOST = "https://www.wexyx.com/game/";
    static final String ALL_URL = "https://www.wexyx.com/all/";

    // 在线精选：{id, 名称, 一句话, 颜色}
    private static final String[][] ONLINE = {
            {"4515", "超级玛丽", "FC 起点 · 1985 经典", "0xFF3AE3C4"},
            {"4706", "魂斗罗", "散弹枪 30 人版", "0xFFFF7A45"},
            {"4553", "雪人兄弟", "双人吹雪 · 落雪成冰", "0xFF62B6FF"},
            {"4506", "坦克大战", "守老鹰 · 炸砖墙", "0xFFE9C46A"},
            {"4684", "拳皇 97", "街机厅排队机皇", "0xFFB47CFF"},
            {"4758", "忍者神龟格斗", "四只龟 · 下水道对决", "0xFFC8E94F"},
            {"4559", "俄罗斯方块", "红白机原味消行", "0xFF7DFFC6"},
            {"4496", "赤色要塞", "吉普车突入敌阵", "0xFFFF5B7A"},
            {"4608", "炸弹人 2", "埋雷炸敌 · 连锁爆破", "0xFF8FA3FF"},
            {"4603", "松鼠大作战 2", "举箱子砸人 · 双人合作", "0xFFFFB26B"},
            {"4501", "热血物语", "校园群殴 · 中文版", "0xFFFF8FA3"},
            {"4963", "口袋妖怪 金", "GBC 世代回忆", "0xFFE9D26A"},
    };

    /**
     * 本地离线（开源单文件游戏）：
     * {slug, 名称, 一句话, 颜色, 方向盘(上,下,左,右 空格分隔键名; x 表示该方向没有), 功能键(标签|键名 分号分隔)}
     */
    private static final String[][] LOCAL = {
            {"snake", "贪吃蛇", "方向键 · 空格开始", "0xFF3AE3C4", "ArrowUp ArrowDown ArrowLeft ArrowRight", "开始|Space", "0"},
            {"tetris", "俄罗斯方块", "← → ↓ · Z 旋转 · 空格落底", "0xFFB47CFF", "z ArrowDown ArrowLeft ArrowRight", "开始|Enter;落底|Space;暂停|p", "0"},
            {"2048", "2048", "方向键合数 · 拼到 2048", "0xFFFF7A45", "ArrowUp ArrowDown ArrowLeft ArrowRight", "", "1"},
            {"breakout", "打砖块", "← → 挡板 · 空格发球", "0xFFE9C46A", "x x ArrowLeft ArrowRight", "发球|Space;暂停|p", "0"},
            {"space-invaders", "太空侵略者", "← → 移动 · 空格开火", "0xFF62B6FF", "x x ArrowLeft ArrowRight", "开火|Space;开始|Enter", "0"},
            {"asteroids", "小行星", "← → 转向 · ↑ 推进 · 空格开火", "0xFFFF8FA3", "ArrowUp x ArrowLeft ArrowRight", "开火|Space;开始|Enter", "0"},
            {"pacman", "吃豆人", "方向键走位 · 躲四只鬼", "0xFFE9D26A", "ArrowUp ArrowDown ArrowLeft ArrowRight", "开始|Space", "0"},
            {"frogger", "青蛙过河", "方向键跳跃 · 别被车压", "0xFF7DFFC6", "ArrowUp ArrowDown ArrowLeft ArrowRight", "开始|Space", "0"},
            {"sokoban", "推箱子", "方向键推箱 · 全部归位", "0xFFFFB26B", "ArrowUp ArrowDown ArrowLeft ArrowRight", "撤销|z", "0"},
            {"pong", "乒乓", "↑ ↓ 打右拍 · 空格发球", "0xFF8FA3FF", "x ArrowDown x x", "发球|Space;左拍上|w;左拍下|s", "0"},
            {"flappy", "像素鸟", "空格拍翅 · 穿管得分", "0xFFC8E94F", "", "拍翅|Space", "1"},
            {"minesweeper", "扫雷", "点开格子 · 长按插旗", "0xFF3AE3C4", "", "", "1"},
            {"simon", "记忆灯", "跟着闪灯顺序点", "0xFFB47CFF", "", "", "1"},
            {"memory", "翻牌配对", "翻开两张 · 记住位置", "0xFFFF7A45", "", "", "1"},
            {"whack-a-mole", "打地鼠", "地鼠冒头就敲", "0xFFE9C46A", "", "", "1"},
            {"hanoi", "汉诺塔", "1 2 3 选柱子搬运", "0xFF62B6FF", "", "1 柱|1;2 柱|2;3 柱|3;重开|r", "1"},
    };

    /** 注入到本地游戏页面：给原生手柄提供打键入口 + 长按模拟右键 */
    private static final String KEY_JS =
            "(function(){if(window.__xyKey)return;"
                    + "function xyKD(e,kc){"
                    + "try{Object.defineProperty(e,'keyCode',{get:function(){return kc;}});}catch(x1){}"
                    + "try{Object.defineProperty(e,'which',{get:function(){return kc;}});}catch(x2){}"
                    + "try{Object.defineProperty(e,'charCode',{get:function(){return kc;}});}catch(x3){}}"
                    + "function xyFire(d,t,k){try{"
                    + "var code=k===' '?'Space':(k.length===1?('Key'+k.toUpperCase()):k);"
                    + "var kc=0;"
                    + "if(k==='ArrowLeft')kc=37;else if(k==='ArrowUp')kc=38;"
                    + "else if(k==='ArrowRight')kc=39;else if(k==='ArrowDown')kc=40;"
                    + "else if(k===' ')kc=32;else if(k==='Enter')kc=13;else if(k==='Escape')kc=27;"
                    + "else if(k.length===1)kc=k.toUpperCase().charCodeAt(0);"
                    + "var e=new KeyboardEvent(t,{key:k,code:code,bubbles:true,cancelable:true,composed:true});"
                    + "xyKD(e,kc);"
                    + "var tf=null;"
                    + "try{if(d.querySelector&&d.querySelector('canvas'))tf=d.querySelector('canvas');}catch(a){}"
                    + "if(!tf)tf=d.body||d;"
                    + "tf.dispatchEvent(e);"
                    + "if(d.defaultView){try{d.defaultView.dispatchEvent(e);}catch(x5){}}"
                    + "}catch(err){}}"
                    + "window.__xyKey=function(k,t){"
                    + "try{xyFire(document,t,k);}catch(a){}"
                    + "try{var roots=[];var all=document.querySelectorAll('*');"
                    + "for(var i=0;i<all.length;i++){try{if(all[i].shadowRoot)roots.push(all[i].shadowRoot);}catch(b){}}"
                    + "for(var j=0;j<roots.length;j++){try{xyFire(roots[j],t,k);}catch(c){}}"
                    + "}catch(dd){}"
                    + "};"
                    + "try{var cv=document.querySelector('canvas');if(cv&&cv.focus)cv.focus();}catch(x4){}"
                    + "document.addEventListener('touchstart',function(ev){"
                    + "var t=ev.target;if(!t||t.tagName!=='CANVAS')return;"
                    + "var p=ev.touches&&ev.touches[0];if(!p)return;"
                    + "var tm=setTimeout(function(){"
                    + "var ce=new MouseEvent('contextmenu',{bubbles:true,cancelable:true,clientX:p.clientX,clientY:p.clientY});"
                    + "t.dispatchEvent(ce);"
                    + "},520);"
                    + "var clr=function(){clearTimeout(tm);t.removeEventListener('touchend',clr);t.removeEventListener('touchmove',clr);};"
                    + "t.addEventListener('touchend',clr);t.addEventListener('touchmove',clr);"
                    + "},{passive:true});"
                    + "var btns=document.querySelectorAll('a,button');"
                    + "for(var i=0;i<btns.length;i++){var b=btns[i];var h=(b.getAttribute('href')||'')+(b.getAttribute('onclick')||'');"
                    + "if(h.indexOf('..')>=0){b.style.display='none';}}"
                    + "})();";

    /** 在线页清洗：去掉对触屏无用的键盘提示条，避免干扰 */
    private static final String TRIM_JS =
            "(function(){try{"
                    + "var kw=['WASD','观众'];"
                    + "var els=document.querySelectorAll('div,span,p,footer');"
                    + "for(var i=0;i<els.length;i++){var el=els[i];"
                    + "if(el.childElementCount>3)continue;"
                    + "var t=(el.textContent||'').trim();if(!t||t.length>320)continue;"
                    + "for(var k=0;k<kw.length;k++){if(t.indexOf(kw[k])>=0){"
                    + "el.style.visibility='hidden';el.style.height='0';el.style.overflow='hidden';break;}}"
                    + "}"
                    + "}catch(e){}})();";

    /** 竖屏版式在横屏框内缩放适配 */
    private static final String ZOOM_JS = "(function(){try{document.documentElement.style.zoom='0.8';document.body.style.zoom='0.8';}catch(e){}})();";

    private HomeSkin skin;
    private int accent;
    private WebView web;
    private FrameLayout stage;

    /** 当前这一局：在线 or 本地；本地要带 meta 才能把手柄键翻译成游戏键 */
    private boolean curOnline = false;
    private String[] curMeta = null;
    private String curTitle = "";

    /** 改键对话框正在等哪个动作的按键（null 表示不在改键） */
    private String captureAction = null;
    private AlertDialog keyDlg = null;

    /** 摇杆方向状态，避免每帧重复打键 */
    private boolean jLeft = false, jRight = false, jUp = false, jDown = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SystemBarsV2.apply(getWindow());
        SharedPreferences sp = getSharedPreferences(GameStats.PREFS, MODE_PRIVATE);
        skin = HomeSkin.get(sp.getInt("gamer_theme", 0));
        accent = skin.primary;
        buildHall();
        if (getIntent() != null && getIntent().getBooleanExtra("keymap", false)) {
            openKeyMap();
            return;
        }
        String g = getIntent() == null ? null : getIntent().getStringExtra("game");
        if (g != null && g.length() > 0) {
            String[] lm = findLocal(g);
            if (lm != null) playLocal(g, lm[1]);
            else if (g.matches("\\d+")) playOnline(g, titleOf(g, ONLINE));
        }
    }

    private String titleOf(String id, String[][] set) {
        for (String[] x : set) if (x[0].equals(id)) return x[1];
        return "游戏";
    }

    private String[] findLocal(String id) {
        for (String[] x : LOCAL) if (x[0].equals(id)) return x;
        return null;
    }

    // ================= 街机厅 =================

    private void buildHall() {
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(0xFF05080D);
        sc.setVerticalScrollBarEnabled(false);

        LinearLayout hall = new LinearLayout(this);
        hall.setOrientation(LinearLayout.VERTICAL);
        hall.setPadding(dp(26), dp(14), dp(26), dp(26));
        sc.addView(hall, new LinearLayout.LayoutParams(-1, -2));
        setContentView(sc);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        hall.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout tbox = new LinearLayout(this);
        tbox.setOrientation(LinearLayout.VERTICAL);
        top.addView(tbox, new LinearLayout.LayoutParams(0, -2, 1));
        TextView t1 = new TextView(this);
        t1.setText("怀旧街机厅");
        t1.setTextColor(0xFFF2FAFF);
        t1.setTextSize(22);
        t1.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tbox.addView(t1);
        TextView t2 = new TextView(this);
        t2.setText("ARCADE · 在线 1635 款 + 本地离线开源");
        t2.setTextColor(withAlpha(accent, 0xCC));
        t2.setTextSize(11);
        t2.setTypeface(Typeface.MONOSPACE);
        tbox.addView(t2);

        TextView back = pill("返回桌面", false);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        top.addView(back);

        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(14);
        hall.addView(sectionTitle("小霸王在线 · FC / SFC / GBC",
                "需联网 · 内嵌官方游玩页 · 自带触屏手柄"), slp);

        hall.addView(grid(ONLINE, true));

        TextView all = actionButton("查看全部 1635 款游戏 ›", accent);
        all.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openWeb(ALL_URL, "全部游戏");
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(10);
        hall.addView(all, alp);

        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(-1, -2);
        slp2.topMargin = dp(18);
        hall.addView(sectionTitle("本地离线 · 开源小游戏",
                "断网也能玩 · 内置原生虚拟手柄"), slp2);

        hall.addView(grid(LOCAL, false));
    }

    private TextView sectionTitle(String title, String sub) {
        TextView t = new TextView(this);
        t.setText(title + "\n" + sub);
        t.setTextColor(0xFFF2FAFF);
        t.setTextSize(15);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setLineSpacing(dp(3), 1f);
        return t;
    }

    private LinearLayout grid(String[][] set, boolean online) {
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(8);
        rows.setLayoutParams(rlp);
        int n = set.length;
        for (int r = 0; r * 2 < n; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            rows.addView(row, new LinearLayout.LayoutParams(-1, -2));
            for (int c = 0; c < 2; c++) {
                int i = r * 2 + c;
                if (i >= n) {
                    View blank = new View(this);
                    row.addView(blank, new LinearLayout.LayoutParams(0, 1, 1f));
                    break;
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                lp.rightMargin = dp(10);
                lp.bottomMargin = dp(10);
                row.addView(gameCard(set[i], online), lp);
            }
        }
        return rows;
    }

    private View gameCard(String[] g, final boolean online) {
        final String id = g[0];
        final String title = g[1];
        final int col = (int) Long.parseLong(g[3].substring(2), 16) | 0xFF000000;

        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{withAlpha(col, 0x22), 0xFF0A1017});
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), withAlpha(col, 0x77));
        c.setBackground(bg);
        c.setPadding(dp(16), dp(13), dp(14), dp(13));
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (online) playOnline(id, title);
                else playLocal(id, title);
            }
        });

        View barStrip = new View(this);
        barStrip.setBackground(round(col, 2, 0, col));
        c.addView(barStrip, new LinearLayout.LayoutParams(dp(3), -1));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), 0, 0, 0);
        c.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(head, new LinearLayout.LayoutParams(-1, -2));

        TextView badge = new TextView(this);
        badge.setText(online ? "▣" : "▚");
        badge.setTextSize(24);
        badge.setTextColor(col);
        head.addView(badge);

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1);
        nlp.leftMargin = dp(10);
        head.addView(names, nlp);
        TextView n = new TextView(this);
        n.setText(title);
        n.setTextColor(0xFFF0F8FF);
        n.setTextSize(17);
        n.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        names.addView(n);
        TextView d = new TextView(this);
        d.setText(g[2]);
        d.setTextColor(0xFF8FA3B4);
        d.setTextSize(11);
        names.addView(d);

        TextView play = pill("开玩", true);
        play.setTextColor(0xFF06121B);
        play.setBackground(round(col, 9, 0, col));
        c.addView(play);

        return c;
    }

    // ================= 开局 =================

    private void playOnline(String id, String title) {
        curOnline = true;
        curMeta = null;
        openWeb(HOST + id, title);
    }

    private void openWeb(String url, String title) {
        curOnline = true;
        curMeta = null;
        buildStage(title, "在线 · 联网可玩", null);
        web.loadUrl(url);
        setContentView(stage);
    }

    private void playLocal(String id, String title) {
        String[] meta = findLocal(id);
        curOnline = false;
        curMeta = meta;
        buildStage(title, "本地 · 离线可玩", meta);
        web.loadUrl("file:///android_asset/arcade2/" + id + ".html");
        setContentView(stage);
    }

    private void buildStage(String title, String hint, String[] meta) {
        curTitle = title;
        curMeta = meta;
        boolean portraitFirst = meta != null && meta.length > 6 && "1".equals(meta[6]);
        final boolean zoomFit = portraitFirst;
        stage = new FrameLayout(this);
        stage.setBackgroundColor(0xFF020407);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        stage.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF070C12);
        bar.setPadding(dp(12), dp(6), dp(14), dp(6));
        bar.setMinimumHeight(dp(40));
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        TextView back = pill("← 街机厅", false);
        back.setBackground(round(0xFF101A24, 9, 1, withAlpha(accent, 0x99)));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                closeGame();
            }
        });
        bar.addView(back);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, -2, 1);
        mlp.leftMargin = dp(14);
        bar.addView(mid, mlp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xFFF2FAFF);
        t.setTextSize(15);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mid.addView(t);

        TextView s = new TextView(this);
        s.setText("  " + hint);
        s.setTextColor(withAlpha(accent, 0xBB));
        s.setTextSize(10.5f);
        s.setTypeface(Typeface.MONOSPACE);
        mid.addView(s);

        // 外设状态 + 改键入口：手柄/键盘接入后就地显示，一眼能看到现在是什么在操控
        if (InputRig.ready && (InputRig.padOn || InputRig.kbOn)) {
            TextView dev = new TextView(this);
            String dn = InputRig.padOn ? InputRig.padName : InputRig.kbName;
            dev.setText("  ⟡ " + InputRig.flags() + " " + InputRig.tagName(dn));
            dev.setTextColor(withAlpha(accent, 0xEE));
            dev.setTextSize(10);
            dev.setTypeface(Typeface.MONOSPACE);
            mid.addView(dev);
        }

        TextView keyBtn = pill("⌨ 键位", false);
        keyBtn.setBackground(round(0xFF101A24, 9, 1, withAlpha(accent, 0x99)));
        keyBtn.setTextSize(12);
        keyBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openKeyMap();
            }
        });
        bar.addView(keyBtn);

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);
        ws.setAllowFileAccessFromFileURLs(true);
        ws.setAllowUniversalAccessFromFileURLs(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setJavaScriptCanOpenWindowsAutomatically(true);
        ws.setSupportMultipleWindows(false);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setUserAgentString("Mozilla/5.0 (Linux; Android 11; Pixel 5) AppleWebKit/537.36"
                + " (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
        if (Build.VERSION.SDK_INT >= 21) ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= 21) CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setBackgroundColor(0xFF020407);
        // 手柄/键盘要投递真实按键事件，WebView 必须先拿到焦点
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.requestFocus();
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return false;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                // 在线页也要注入：手柄/键盘的按键统一走 __xyKey 打给页面
                v.evaluateJavascript(KEY_JS, null);
                v.evaluateJavascript(TRIM_JS, null);
                if (zoomFit) v.evaluateJavascript(ZOOM_JS, null);
                v.postDelayed(new Runnable() {
                    public void run() {
                        if (web != null) {
                            web.evaluateJavascript(KEY_JS, null);
                            if (zoomFit) web.evaluateJavascript(ZOOM_JS, null);
                        }
                    }
                }, 1200);
                v.postDelayed(new Runnable() {
                    public void run() {
                        if (web != null) {
                            web.evaluateJavascript("(function(){return (typeof window.__xyKey)"
                                            + "+'|c'+document.querySelectorAll('canvas').length"
                                            + "+'|f'+document.querySelectorAll('iframe').length;})()",
                                    new android.webkit.ValueCallback<String>() {
                                        public void onReceiveValue(String s) {
                                            android.util.Log.i("XYKEY", "probe=" + s);
                                        }
                                    });
                        }
                    }
                }, 3200);
            }
        });
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        if (portraitFirst && dm.widthPixels > dm.heightPixels * 1.25f) {
            // 这些开源游戏是竖屏手机版式：横屏时放进居中的竖屏框，避免内容被裁
            LinearLayout holder = new LinearLayout(this);
            holder.setOrientation(LinearLayout.HORIZONTAL);
            holder.setGravity(Gravity.CENTER);
            holder.setBackgroundColor(0xFF020407);
            int w = Math.min((int) (dm.heightPixels * 0.56f), dm.widthPixels);
            holder.addView(web, new LinearLayout.LayoutParams(w, -1));
            // 竖屏版式的开源游戏：用 CSS zoom 适配横屏框（stub 里没有 setInitialScale）
            col.addView(holder, new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            col.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));
        }

        if (meta != null) {
            String dir = meta[4];
            String func = meta[5];
            boolean hasDir = dir != null && dir.trim().length() > 0;
            boolean hasFunc = func != null && func.trim().length() > 0;
            if (hasDir || hasFunc) {
                col.addView(padView(hasDir ? dir.trim().split(" ") : null, hasFunc ? func : ""),
                        new LinearLayout.LayoutParams(-1, dp(96)));
            }
        }
    }

    /** 原生虚拟手柄：方向十字 + 功能键 */
    private View padView(final String[] dirKeys, String funcSpec) {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.HORIZONTAL);
        pad.setGravity(Gravity.CENTER_VERTICAL);
        pad.setBackgroundColor(0xF005080D);
        pad.setPadding(dp(18), dp(6), dp(18), dp(6));

        LinearLayout cross = new LinearLayout(this);
        cross.setOrientation(LinearLayout.VERTICAL);
        pad.addView(cross, new LinearLayout.LayoutParams(dp(184), -1));

        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            cross.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
            for (int c = 0; c < 3; c++) {
                boolean isMid = (r == 1 && c == 1);
                String label = null;
                String key = null;
                if (dirKeys != null) {
                    if (r == 0 && c == 1) { label = "▲"; key = dirKeys[0]; }
                    else if (r == 1 && c == 0) { label = "◀"; key = dirKeys[2]; }
                    else if (r == 1 && c == 2) { label = "▶"; key = dirKeys[3]; }
                    else if (r == 2 && c == 1) { label = "▼"; key = dirKeys[1]; }
                }
                if (isMid || label == null || "x".equals(key) || key == null || key.length() == 0) {
                    View sp = new View(this);
                    row.addView(sp, new LinearLayout.LayoutParams(0, -1, 1f));
                    continue;
                }
                row.addView(padKey(label, key, accent, 20), new LinearLayout.LayoutParams(0, -1, 1f));
            }
        }

        LinearLayout fs = new LinearLayout(this);
        fs.setOrientation(LinearLayout.HORIZONTAL);
        fs.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, -1, 1);
        flp.leftMargin = dp(18);
        pad.addView(fs, flp);

        if (funcSpec != null && funcSpec.trim().length() > 0) {
            String[] parts = funcSpec.split(";");
            for (String p : parts) {
                if (p == null || p.trim().length() == 0) continue;
                String[] kv = p.split("\\|");
                String label = kv.length > 0 ? kv[0] : "键";
                String key = kv.length > 1 ? kv[1] : " ";
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(58), 1f);
                lp.leftMargin = dp(8);
                fs.addView(padKey(label, key, accent, 13), lp);
            }
        } else {
            TextView tip = new TextView(this);
            tip.setText("方向键 / 滑动");
            tip.setTextColor(0xFF55636F);
            tip.setTextSize(11);
            fs.addView(tip);
        }
        return pad;
    }

    private TextView padKey(String label, final String key, int col, int textSize) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(textSize);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(0xFFE4F1FA);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(withAlpha(col, 0x22));
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), withAlpha(col, 0x88));
        b.setBackground(bg);
        b.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                if (key == null) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        pressKey(key, "keydown");
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        pressKey(key, "keyup");
                        return true;
                    default:
                        return true;
                }
            }
        });
        return b;
    }

    // ================= 硬件手柄 / 键盘 =================

    @Override
    public boolean dispatchKeyEvent(KeyEvent ev) {
        if (web == null) return super.dispatchKeyEvent(ev);
        int code = ev.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_VOLUME_UP
                || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE
                || code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_APP_SWITCH) {
            return super.dispatchKeyEvent(ev);
        }
        String act = ArcadePad.actionOf(this, code);
        if (act == null) return super.dispatchKeyEvent(ev);
        if (ev.getAction() == KeyEvent.ACTION_DOWN) {
            if (ev.getRepeatCount() > 0) return true;
            fireAct(act, true);
            return true;
        }
        if (ev.getAction() == KeyEvent.ACTION_UP) {
            fireAct(act, false);
            return true;
        }
        return true;
    }

    /** 摇杆 / 十字摇杆轴：转成方向动作，状态变化时才打键 */
    @Override
    public boolean onGenericMotionEvent(MotionEvent ev) {
        if (web == null) return super.onGenericMotionEvent(ev);
        int src = ev.getSource();
        if ((src & InputDevice.SOURCE_JOYSTICK) == 0 && (src & InputDevice.SOURCE_GAMEPAD) == 0) {
            return super.onGenericMotionEvent(ev);
        }
        if (ev.getAction() != MotionEvent.ACTION_MOVE) return super.onGenericMotionEvent(ev);
        float x = 0, y = 0;
        try {
            x = ev.getAxisValue(MotionEvent.AXIS_X);
            y = ev.getAxisValue(MotionEvent.AXIS_Y);
            float hx = ev.getAxisValue(MotionEvent.AXIS_HAT_X);
            float hy = ev.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if (Math.abs(hx) > 0.5f) x = hx;
            if (Math.abs(hy) > 0.5f) y = hy;
        } catch (Throwable ignore) {
        }
        boolean l = x < -0.5f, r = x > 0.5f, u = y < -0.5f, d = y > 0.5f;
        if (l != jLeft) { jLeft = l; fireAct("LEFT", l); }
        if (r != jRight) { jRight = r; fireAct("RIGHT", r); }
        if (u != jUp) { jUp = u; fireAct("UP", u); }
        if (d != jDown) { jDown = d; fireAct("DOWN", d); }
        return true;
    }

    /** 每个动作最近一次按下的时间：给极短的点按补一段最小保持时间，避免模拟器掉帧漏读 */
    private final java.util.HashMap<String, Long> actDownAt = new java.util.HashMap<String, Long>();
    private final android.os.Handler actH = new android.os.Handler(android.os.Looper.getMainLooper());

    private void fireAct(final String act, boolean down) {
        final String gk = keyFor(act);
        if (gk == null) return;
        if (down) {
            actDownAt.put(act, System.currentTimeMillis());
            sendKey(gk, "keydown");
        } else {
            Long t = actDownAt.get(act);
            long held = t == null ? 999 : System.currentTimeMillis() - t;
            long need = 110 - held;
            if (need > 6) {
                // FC 模拟器按帧采样键盘状态，瞬时按下会被漏掉：补足最小保持时间
                actH.postDelayed(new Runnable() {
                    public void run() {
                        sendKey(gk, "keyup");
                    }
                }, need);
            } else {
                sendKey(gk, "keyup");
            }
        }
    }

    /**
     * 打一个游戏键：优先投递「真实」Android 按键事件给 WebView —— 页面收到的是 isTrusted 的原生
     * keydown（在线 FC 模拟器只认真实输入），WebView 拿不到焦点或键名映射不出来时才退回 JS 注入。
     */
    private void sendKey(final String gameKey, final String type) {
        if (web == null) return;
        final String k = gameKey.equals("Space") ? " " : gameKey;
        int code = keyToAndroid(gameKey);
        // 在线页的模拟器在 shadow DOM 里：真事件 + 穿影子根注入 两条通道同时打，任一条通就行
        if (curOnline && code != 0) realKey(gameKey, type);
        String js = "(function(){try{if(window.__xyKey){window.__xyKey("
                + jsStr(k) + "," + jsStr(type) + ");return '1';}}catch(e){}return '0';})();";
        try {
            if (Build.VERSION.SDK_INT >= 19) {
                web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                    public void onReceiveValue(String v) {
                        if (v != null && v.indexOf('1') >= 0) return;
                        android.util.Log.i("XYKEY", "no hook, real fallback key=" + k);
                        realKey(k, type);
                    }
                });
            } else {
                web.loadUrl("javascript:" + js);
            }
        } catch (Throwable t) {
            realKey(k, type);
        }
    }

    /** 直接给 WebView 投递真实按键事件（前提是 WebView 处于聚焦状态） */
    private void realKey(String gameKey, String type) {
        if (web == null) return;
        int code = keyToAndroid(gameKey);
        if (code == 0) return;
        try {
            if (!web.hasFocus()) web.requestFocus();
            int act = "keydown".equals(type) ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP;
            KeyEvent ke = new KeyEvent(act, code);
            try {
                // 不标 source 的合成事件会被 Chromium 当无来源输入丢掉
                ke.setSource(InputDevice.SOURCE_KEYBOARD);
            } catch (Throwable ignore) {
            }
            boolean ok = web.dispatchKeyEvent(ke);
            android.util.Log.i("XYKEY", "real key=" + gameKey + " code=" + code
                    + " act=" + act + " ok=" + ok + " focus=" + web.hasFocus());
        } catch (Throwable ignore) {
        }
    }

    /** 游戏键名 → Android KeyEvent keyCode（0 表示不认识，交给 JS） */
    private static int keyToAndroid(String k) {
        if (k == null) return 0;
        if ("ArrowUp".equals(k)) return KeyEvent.KEYCODE_DPAD_UP;
        if ("ArrowDown".equals(k)) return KeyEvent.KEYCODE_DPAD_DOWN;
        if ("ArrowLeft".equals(k)) return KeyEvent.KEYCODE_DPAD_LEFT;
        if ("ArrowRight".equals(k)) return KeyEvent.KEYCODE_DPAD_RIGHT;
        if (" ".equals(k) || "Space".equals(k)) return KeyEvent.KEYCODE_SPACE;
        if ("Enter".equals(k)) return KeyEvent.KEYCODE_ENTER;
        if ("Escape".equals(k)) return KeyEvent.KEYCODE_ESCAPE;
        if ("Tab".equals(k)) return KeyEvent.KEYCODE_TAB;
        if (k.length() == 1) {
            char c = Character.toUpperCase(k.charAt(0));
            if (c >= 'A' && c <= 'Z') return KeyEvent.KEYCODE_A + (c - 'A');
            if (c >= '0' && c <= '9') return KeyEvent.KEYCODE_0 + (c - '0');
        }
        return 0;
    }

    /**
     * 语义动作 → 这个游戏真正认的键。
     * 在线 FC 页认键盘 WASD / J K 动作 / F 选择 / G 开始；
     * 本地开源游戏各自有一张方向键与功能键表（LOCAL 表第 5、6 列）。
     */
    private String keyFor(String act) {
        if (act == null) return null;
        if (curOnline) {
            if ("UP".equals(act)) return "w";
            if ("DOWN".equals(act)) return "s";
            if ("LEFT".equals(act)) return "a";
            if ("RIGHT".equals(act)) return "d";
            if ("A".equals(act)) return "j";
            if ("B".equals(act)) return "k";
            if ("C".equals(act)) return "k";
            if ("START".equals(act)) return "g";
            if ("SELECT".equals(act)) return "f";
            return null;
        }
        if (curMeta == null) return null;
        String dir = curMeta.length > 4 && curMeta[4] != null ? curMeta[4].trim() : "";
        String func = curMeta.length > 5 && curMeta[5] != null ? curMeta[5] : "";
        int di = -1;
        if ("UP".equals(act)) di = 0;
        else if ("DOWN".equals(act)) di = 1;
        else if ("LEFT".equals(act)) di = 2;
        else if ("RIGHT".equals(act)) di = 3;
        if (di >= 0) {
            String[] dk = dir.length() == 0 ? new String[0] : dir.split(" ");
            if (di >= dk.length) return null;
            String k = dk[di];
            if (k == null || "x".equals(k) || k.length() == 0) return null;
            return k;
        }
        if ("A".equals(act)) return funcKeyNth(func, 0);
        if ("B".equals(act)) return funcKeyNth(func, 1);
        if ("C".equals(act)) return funcKeyNth(func, 2);
        if ("START".equals(act)) {
            String k = funcKeyByWord(func, "开始");
            if (k != null) return k;
            k = funcKeyByWord(func, "重开");
            if (k != null) return k;
            return funcKeyByWord(func, "Enter");
        }
        if ("SELECT".equals(act)) {
            String k = funcKeyByWord(func, "暂停");
            if (k != null) return k;
            return funcKeyByWord(func, "p");
        }
        return null;
    }

    /** funcSpec 形如 "开始|Enter;落底|Space;暂停|p"，取第 idx 个功能键 */
    private String funcKeyNth(String spec, int idx) {
        if (spec == null || spec.trim().length() == 0) return null;
        String[] parts = spec.split(";");
        int n = 0;
        for (String p : parts) {
            if (p == null || p.trim().length() == 0) continue;
            if (n == idx) {
                String[] kv = p.split("\\|");
                if (kv.length < 2) return null;
                String k = kv[1].trim();
                return k.length() == 0 ? null : k;
            }
            n++;
        }
        return null;
    }

    /** 按标签（或键名）里含的关键字找功能键 */
    private String funcKeyByWord(String spec, String word) {
        if (spec == null || spec.trim().length() == 0) return null;
        String[] parts = spec.split(";");
        for (String p : parts) {
            if (p == null) continue;
            String[] kv = p.split("\\|");
            if (kv.length < 2) continue;
            if (kv[0].contains(word) || kv[1].trim().equalsIgnoreCase(word)) {
                String k = kv[1].trim();
                return k.length() == 0 ? null : k;
            }
        }
        return null;
    }

    /** 键位面板：手柄/键盘统一改键 */
    private void openKeyMap() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));

        TextView tip = new TextView(this);
        tip.setText("点一行 → 再按手柄或键盘上的键，就地绑定。\n"
                + "当前局：" + (curOnline ? "在线 FC（页面认 WASD · J/K · F · G）" : "本地开源游戏（按各游戏键表翻译）")
                + "\n原按键：" + ArcadePad.describe(this));
        tip.setTextColor(0xFF8FA3B4);
        tip.setTextSize(11.5f);
        tip.setLineSpacing(dp(3), 1f);
        box.addView(tip);

        for (int i = 0; i < ArcadePad.ACTIONS.length; i++) {
            final String act = ArcadePad.ACTIONS[i];
            int[] codes = ArcadePad.codesFor(this, act);
            StringBuilder keys = new StringBuilder();
            for (int j = 0; j < Math.min(codes.length, 3); j++) {
                if (keys.length() > 0) keys.append(" / ");
                keys.append(ArcadePad.nameOf(codes[j]));
            }
            if (codes.length > 3) keys.append(" …");

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(11), dp(10), dp(11));
            row.setBackground(round(0xFF0C141D, 9, 1, withAlpha(accent, 0x44)));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(6);
            box.addView(row, rlp);

            TextView l = new TextView(this);
            l.setText(ArcadePad.LABELS[i]);
            l.setTextColor(0xFFE6F3FA);
            l.setTextSize(12.5f);
            row.addView(l, new LinearLayout.LayoutParams(0, -2, 1));

            TextView k = new TextView(this);
            k.setText(keys.length() == 0 ? "未绑定" : keys.toString());
            k.setTextColor(withAlpha(accent, 0xFF));
            k.setTextSize(12);
            k.setTypeface(Typeface.MONOSPACE);
            row.addView(k);

            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    captureAction = act;
                    if (keyDlg != null) keyDlg.setTitle("请按键 → " + act);
                }
            });
        }

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("街机厅键位");
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(box, new FrameLayout.LayoutParams(-1, -2));
        b.setView(sv);
        b.setPositiveButton("关闭", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                captureAction = null;
                keyDlg = null;
            }
        });
        b.setNegativeButton("恢复默认", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                ArcadePad.resetAll(ArcadeActivity.this);
                captureAction = null;
                keyDlg = null;
                toast("键位已恢复默认");
            }
        });
        AlertDialog dlg = b.create();
        keyDlg = dlg;
        dlg.setOnKeyListener(new DialogInterface.OnKeyListener() {
            public boolean onKey(DialogInterface d, int keyCode, KeyEvent ev) {
                if (captureAction == null) return false;
                if (ev.getAction() != KeyEvent.ACTION_DOWN) return true;
                if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_VOLUME_UP
                        || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return false;
                String which = captureAction;
                ArcadePad.bind(ArcadeActivity.this, which, keyCode);
                captureAction = null;
                toast(which + " → " + ArcadePad.nameOf(keyCode));
                if (keyDlg != null) {
                    keyDlg.dismiss();
                    keyDlg = null;
                }
                openKeyMap();
                return true;
            }
        });
        dlg.show();
    }

    private void toast(String s) {
        try {
            android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignore) {
        }
    }

    private void pressKey(String key, String type) {
        if (web == null) return;
        String k = key.equals("Space") ? " " : key;
        String js = "window.__xyKey&&window.__xyKey(" + jsStr(k) + "," + jsStr(type) + ");";
        if (Build.VERSION.SDK_INT >= 19) web.evaluateJavascript(js, null);
        else web.loadUrl("javascript:" + js);
    }

    private static String jsStr(String s) {
        StringBuilder sb = new StringBuilder("'");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'' || c == '\\') sb.append('\\').append(c);
            else if (c == '\n') sb.append("\\n");
            else sb.append(c);
        }
        return sb.append("'").toString();
    }

    private void closeGame() {
        if (web != null) {
            try {
                web.stopLoading();
                web.loadUrl("about:blank");
                web.destroy();
            } catch (Throwable ignore) {
            }
            web = null;
        }
        buildHall();
    }

    @Override
    public void onBackPressed() {
        if (web != null) {
            closeGame();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            try {
                web.destroy();
            } catch (Throwable ignore) {
            }
        }
        super.onDestroy();
    }

    // ================= 小工具 =================

    private TextView pill(String label, boolean primary) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(9), dp(16), dp(9));
        if (primary) {
            t.setTextColor(0xFF06121B);
            t.setBackground(round(accent, 9, 0, accent));
        } else {
            t.setTextColor(0xFFDCEBF6);
            t.setBackground(round(0xFF131C27, 9, 1, withAlpha(skin.panelEdge, 0x99)));
        }
        return t;
    }

    private TextView actionButton(String label, int col) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13.5f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(13), 0, dp(13));
        t.setTextColor(withAlpha(col, 0xFF));
        t.setBackground(round(withAlpha(col, 0x16), 11, 1, withAlpha(col, 0x77)));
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

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }
}
