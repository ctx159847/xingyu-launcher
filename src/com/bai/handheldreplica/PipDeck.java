package com.bai.handheldreplica;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * 桌面画中画：把别的应用以系统自由窗口（freeform）开在桌面上的指定槽位里。
 * 用的是 shell 侧的 am start --windowingMode 5 与 am task resize，
 * 所以要有 ROOT 或 Shizuku 通道；两条都没有就只提示，不乱开。
 */
public class PipDeck {

    public static final String PREFS = "handheld_replica_prefs";
    public static final String K_PKG = "pipdeck_pkg";
    public static final String K_LABEL = "pipdeck_label";
    public static final String K_POS = "pipdeck_pos";
    public static final String K_SIZE = "pipdeck_size";

    /** 9 个槽位：左上 上中 右上 左中 居中 右中 左下 下中 右下 */
    public static final String[] POS_NAMES = {"左上", "上中", "右上", "左中", "居中", "右中", "左下", "下中", "右下"};
    public static final String[] SIZE_NAMES = {"迷你", "小窗", "中窗", "大窗", "巨幕"};
    /** 宽度占屏比例，五档都保持 16:9 —— 组件大小随便挑，位置仍旧锁死 */
    private static final float[] SIZE_RATIO = {0.22f, 0.30f, 0.38f, 0.46f, 0.56f};

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean channelOk() {
        return Priv.mode == Priv.ROOT || (Priv.shizukuAlive && Priv.shizukuGranted);
    }

    /** 槽位矩形，返回 {left, top, right, bottom}，单位像素 */
    public static int[] bounds(Context c, int pos, int size, int screenW, int screenH) {
        float ratio = SIZE_RATIO[Math.max(0, Math.min(SIZE_RATIO.length - 1, size))];
        int w = (int) (screenW * ratio);
        int h = (int) (w * 9f / 16f);
        if (h > screenH * 0.56f) {
            h = (int) (screenH * 0.56f);
            w = (int) (h * 16f / 9f);
        }
        int pad = (int) (12 * c.getResources().getDisplayMetrics().density);
        int p = Math.max(0, Math.min(8, pos));
        int col = p % 3, row = p / 3;
        int left, top;
        if (col == 0) left = pad;
        else if (col == 1) left = (screenW - w) / 2;
        else left = screenW - w - pad;
        if (row == 0) top = pad + pad / 2;
        else if (row == 1) top = (screenH - h) / 2;
        else top = screenH - h - pad - pad / 2;
        return new int[]{left, top, left + w, top + h};
    }

    /** 拿包名对应的启动组件 "pkg/cls" */
    public static String componentOf(Context c, String pkg) {
        try {
            Intent it = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (it == null || it.getComponent() == null) return null;
            return it.getComponent().getPackageName() + "/" + it.getComponent().getClassName();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String taskIdSnippet(String pkg) {
        return "TID=$(dumpsys activity activities 2>/dev/null | grep 'A=[0-9]*:" + pkg
                + "' | grep 'mode=freeform' | grep -o '#[0-9]*' | head -1 | tr -d '#'); ";
    }

    private static String anyTaskSnippet(String pkg) {
        return "ANY=$(dumpsys activity activities 2>/dev/null | grep 'A=[0-9]*:" + pkg
                + "' | grep -o '#[0-9]*' | head -1 | tr -d '#'); ";
    }

    /**
     * 开进槽位：打开自由窗口开关 → 先回桌面 → 以 freeform 启动（这样窗口浮在桌面之上）
     * → 找到任务 → 摆到 l/t/r/b。一条命令一起跑，省得来回穿 shell。
     */
    public static String launchAndPlace(Context c, String pkg, int l, int t, int r, int b) {
        String comp = componentOf(c, pkg);
        if (comp == null) return "ERR 找不到启动入口";
        StringBuilder sb = new StringBuilder();
        sb.append("settings put global enable_freeform_support 1; ");
        sb.append("settings put global force_resizable_activities 1; ");
        // 顺序很重要：桌面在前时开的自由窗口才会留在桌面这层，否则一回桌面就被顶掉
        sb.append("input keyevent 3; ");
        sb.append("sleep 1; ");
        sb.append("am start --windowingMode 5 -n ").append(comp).append(" >/dev/null 2>&1; ");
        sb.append("sleep 1; ");
        sb.append(taskIdSnippet(pkg));
        sb.append(anyTaskSnippet(pkg));
        sb.append("if [ -z \"$TID\" ]; then TID=$ANY; fi; ");
        sb.append("echo TID=$TID ANY=$ANY; ");
        sb.append("if [ -n \"$TID\" ]; then am task resize $TID ").append(l).append(' ').append(t).append(' ')
                .append(r).append(' ').append(b).append("; fi");
        return Priv.exec(sb.toString());
    }

    /** 只挪位置：先回桌面，让窗口在眼前挪过去 */
    public static String resize(Context c, String pkg, int l, int t, int r, int b) {
        if (pkg == null || pkg.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("input keyevent 3; sleep 1; ");
        sb.append(taskIdSnippet(pkg));
        sb.append(anyTaskSnippet(pkg));
        sb.append("if [ -z \"$TID\" ]; then TID=$ANY; fi; ");
        sb.append("if [ -n \"$TID\" ]; then am task resize $TID ").append(l).append(' ').append(t).append(' ')
                .append(r).append(' ').append(b).append("; echo OK; else echo NOTASK; fi");
        return Priv.exec(sb.toString());
    }

    /** 关掉那个应用 */
    public static String close(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0) return "";
        return Priv.exec("am force-stop " + pkg + "; echo CLOSED");
    }

    /** 只塞进槽位，不按 home（桌面上纠偏时用） */
    public static String place(Context c, String pkg, int l, int t, int r, int b) {
        if (pkg == null || pkg.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(taskIdSnippet(pkg));
        sb.append(anyTaskSnippet(pkg));
        sb.append("if [ -z \"$TID\" ]; then TID=$ANY; fi; ");
        sb.append("if [ -n \"$TID\" ]; then am task resize $TID ").append(l).append(' ').append(t).append(' ')
                .append(r).append(' ').append(b).append("; echo OK; else echo NOTASK; fi");
        return Priv.exec(sb.toString());
    }

    /**
     * 窗口现在到底在哪：返回 {l,t,r,b}，没窗口就 null。
     * 用来把被手拖走的窗口拉回槽位——位置是钉死的，不是自由浮窗。
     */
    public static int[] liveBounds(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0 || !channelOk()) return null;
        String cmd = "dumpsys activity activities 2>/dev/null | grep -A2 'A=[0-9]*:" + pkg
                + "' | grep -o 'mBounds=Rect([0-9-]*, [0-9-]* - [0-9-]*, [0-9-]*)' | head -1";
        String out = Priv.exec(cmd);
        if (out == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("Rect\\((-?\\d+), (-?\\d+) - (-?\\d+), (-?\\d+)\\)").matcher(out);
        if (!m.find()) return null;
        int[] r = new int[4];
        for (int i = 0; i < 4; i++) {
            try {
                r[i] = Integer.parseInt(m.group(i + 1));
            } catch (Throwable t) {
                return null;
            }
        }
        if (r[2] <= r[0] || r[3] <= r[1]) return null;
        return r;
    }

    /** 槽位里那个应用是不是真在桌面上显示着（任务在、且 visible） */
    public static boolean alive(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0 || !channelOk()) return false;
        String cmd = "L=$(dumpsys activity activities 2>/dev/null | grep 'A=[0-9]*:" + pkg
                + "' | grep 'mode=freeform' | grep 'visible=true' | head -1); "
                + "if [ -n \"$L\" ]; then echo LIVE; else echo DEAD; fi";
        String out = Priv.exec(cmd);
        return out != null && out.contains("LIVE");
    }

    public static class App {
        public String pkg;
        public String label;
        public android.graphics.drawable.Drawable icon;

        App(String pkg, String label, android.graphics.drawable.Drawable icon) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
        }
    }

    /** 能当画中画用的应用：有启动图标的第三方应用 */
    public static List<App> apps(Context c) {
        List<App> out = new ArrayList<App>();
        PackageManager pm = c.getPackageManager();
        Intent it = new Intent(Intent.ACTION_MAIN);
        it.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(it, 0);
        String self = c.getPackageName();
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(self) || pkg.equals(Priv.SHIZUKU_PKG)) continue;
            String label;
            try {
                label = String.valueOf(ri.loadLabel(pm));
            } catch (Throwable t) {
                label = pkg;
            }
            android.graphics.drawable.Drawable ic;
            try {
                ic = ri.loadIcon(pm);
            } catch (Throwable t) {
                ic = null;
            }
            out.add(new App(pkg, label, ic));
        }
        return out;
    }
}
