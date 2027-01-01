package com.bai.handheldreplica;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 默认桌面切换器：
 * 「星屿桌面」与原系统桌面互相抢 HOME 身份。
 * 有 root 用 cmd role 静默切换；没有 root 退回系统「主屏幕应用」选择页 / RoleManager 授权框。
 */
public class HomeSwitcher {

    static final String PREFS = "handheld_replica_prefs";
    public static final int REQ_ROLE = 0x9101;

    private static boolean askedThisProcess;

    static Intent homeIntent() {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_HOME);
        return i;
    }

    private static void post(Runnable r) {
        try {
            new Handler(Looper.getMainLooper()).post(r);
        } catch (Throwable t) {
            try {
                r.run();
            } catch (Throwable ignore) {
            }
        }
    }

    private static void say(Context c, String s) {
        try {
            Toast.makeText(c.getApplicationContext(), s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignore) {
        }
    }

    /** 当前默认桌面包名 */
    public static String currentHome(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            ResolveInfo ri = pm.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) return ri.activityInfo.packageName;
        } catch (Throwable ignore) {
        }
        return "";
    }

    public static boolean isSelfHome(Context c) {
        return c.getPackageName().equals(currentHome(c));
    }

    /** 所有声明了 HOME 的应用（去掉系统兜底桌面与本应用） */
    public static List<String> homeApps(Context c) {
        List<String> out = new ArrayList<String>();
        try {
            PackageManager pm = c.getPackageManager();
            List<ResolveInfo> list = pm.queryIntentActivities(homeIntent(), 0);
            for (int i = 0; i < list.size(); i++) {
                ResolveInfo ri = list.get(i);
                if (ri == null || ri.activityInfo == null) continue;
                String p = ri.activityInfo.packageName;
                if (p == null || p.length() == 0) continue;
                if ("com.android.settings".equals(p)) continue;
                if (p.equals(c.getPackageName())) continue;
                if (!out.contains(p)) out.add(p);
            }
        } catch (Throwable ignore) {
        }
        return out;
    }

    /** 原系统桌面包名（记下第一次发现的那个） */
    public static String originalHome(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = sp.getString("orig_home", "");
        List<String> all = homeApps(c);
        if (saved != null && saved.length() > 0 && all.contains(saved)) return saved;
        for (int i = 0; i < all.size(); i++) {
            String p = all.get(i);
            sp.edit().putString("orig_home", p).apply();
            return p;
        }
        return "";
    }

    /** root 静默改默认桌面 */
    static boolean silentSetHome(String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        if (!isSelfHomeCheckSafe()) return false;
        try {
            RootUtil.Result r = RootUtil.setDefaultHome(pkg);
            if (r == null) return false;
            String out = r.output == null ? "" : r.output.toLowerCase();
            if (out.contains("exception") || out.contains("denied") || out.contains("permission")
                    || out.contains("not found")) return false;
            return r.ok() || r.exit == 0;
        } catch (Throwable ignore) {
        }
        return false;
    }

    /**
     * 没有 root 时的静默改默认桌面：走 Shizuku 的 shell 身份执行 cmd role。
     * Shizuku 拿到的是 shell uid，具备 MANAGE_ROLE_HOLDERS，能直接点名把角色挂上。
     * 注意命令参数顺序：--user 必须写在角色名前面，写后面会被当成数字解析而报错。
     * 命令有没有回话以「系统实际解析到的默认桌面」为准，由调用方再确认一次。
     */
    static boolean shizukuSetHome(String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        if (!Priv.shizukuAlive || !Priv.shizukuGranted) return false;
        String[] cmds = {
                "cmd role add-role-holder --user 0 android.app.role.HOME " + pkg,
                "cmd role add-role-holder android.app.role.HOME " + pkg,
        };
        for (int i = 0; i < cmds.length; i++) {
            try {
                String out = Priv.exec(cmds[i]);
                String low = out == null ? "" : out.toLowerCase();
                if (low.contains("exception") || low.contains("error") || low.contains("denied")) {
                    continue;
                }
                return low.length() == 0 || low.contains("success");
            } catch (Throwable ignore) {
            }
        }
        return false;
    }

    /** 静默抢默认桌面（ROOT 优先，其次 Shizuku），返回是否真的成了；全程不弹框 */
    public static boolean trySilentTakeOver(Context c) {
        if (c == null) return false;
        if (isSelfHome(c)) return true;
        if (silentTakeOver(c)) return isSelfHome(c);
        if (shizukuSetHome(c.getPackageName())) return isSelfHome(c);
        return false;
    }

    /** RootUtil 里没有 su 时会直接抛异常，这里提前挡一下，省得 bash 卡住 */
    private static boolean isSelfHomeCheckSafe() {
        try {
            return RootUtil.isRoot();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 把自己设成默认桌面（有 root 才行） */
    static boolean silentTakeOver(Context c) {
        if (isSelfHome(c)) return true;
        if (!isSelfHomeCheckSafe()) return false;
        return silentSetHome(c.getPackageName());
    }

    /** 让系统弹「设为默认主屏幕」授权框（RoleManager 只能给自己申请） */
    public static boolean requestSelfRole(Activity a) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Object o = a.getSystemService("role");
                if (o instanceof RoleManager) {
                    RoleManager rm = (RoleManager) o;
                    if (rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                        a.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE);
                        return true;
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        return false;
    }

    /** 系统「主屏幕应用」选择页（没有 root 时只能走这一步） */
    public static void openHomeSettings(Activity a) {
        try {
            a.startActivityForResult(new Intent(Settings.ACTION_HOME_SETTINGS), REQ_ROLE);
            return;
        } catch (Throwable ignore) {
        }
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            return;
        } catch (Throwable ignore) {
        }
        try {
            Intent ch = Intent.createChooser(homeIntent(), "选择桌面");
            ch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(ch);
        } catch (Throwable ignore) {
        }
    }

    /** 跳到某个桌面 */
    public static void launchHome(Context c, String pkg) {
        Intent i = homeIntent();
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (pkg != null && pkg.length() > 0) i.setPackage(pkg);
        try {
            c.startActivity(i);
        } catch (Throwable t) {
            try {
                c.startActivity(homeIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignore) {
            }
        }
    }

    public static String appName(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    /**
     * 一键切回原桌面：把原桌面重新设成默认主屏幕，然后跳过去。
     * 有 root 静默完成；没有 root 打开系统选择页等一次确认。
     * 可以在任意线程调用。
     */
    public static void switchToOriginal(final Activity a) {
        final String target = originalHome(a);
        if (target == null || target.length() == 0) {
            post(new Runnable() {
                public void run() {
                    say(a, "没找到其他桌面应用，打开系统选择页");
                    openHomeSettings(a);
                }
            });
            return;
        }
        final String name = appName(a, target);
        boolean done = silentSetHome(target)
                || (shizukuSetHome(target) && target.equals(currentHome(a)));
        if (done) {
            post(new Runnable() {
                public void run() {
                    launchHome(a, target);
                    say(a, "已切回「" + name + "」，并已设为默认桌面");
                }
            });
            return;
        }
        post(new Runnable() {
            public void run() {
                openHomeSettings(a);
                say(a, "系统需要确认：选「" + name + "」，之后按 Home 就回原桌面");
            }
        });
    }

    /**
     * 从原桌面点「星屿桌面」图标进来后，把默认桌面身份要回来。
     * 只在这两种情况下接管：用户主动开了「自动接管」开关，或是首次使用；
     * 其余时候一律不动 —— 否则用户点了「切回原桌面」，一碰图标又被抢回来。
     * 有 root 静默拿；没有 root 弹一次系统授权框（每个进程只问一次）。
     */
    public static void takeOver(Activity a) {
        if (isSelfHome(a)) return;
        SharedPreferences sp = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean auto = sp.getBoolean("auto_home_takeover", false);
        boolean first = !sp.getBoolean("home_first_done", false);
        if (!auto && !first) return;
        sp.edit().putBoolean("home_first_done", true).apply();
        if (silentTakeOver(a)) {
            say(a, "星屿桌面已设为默认桌面");
            return;
        }
        if (askedThisProcess) return;
        if (requestSelfRole(a)) askedThisProcess = true;
    }

    /** 设置页里点「设为默认桌面」用：不看开关，直接拿 */
    public static void forceTakeOver(Activity a) {
        if (a == null) return;
        a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("home_first_done", true).apply();
        takeOver(a);
    }
}
