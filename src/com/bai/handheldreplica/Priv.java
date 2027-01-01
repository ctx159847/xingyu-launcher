package com.bai.handheldreplica;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

/**
 * 权限模式：ROOT / Shizuku / 普通。
 * Shizuku 走官方 API（rikka.shizuku:api），无 root 也能拿到 shell 级能力；
 * 拿不到就降级，绝不因为权限缺失而崩。
 */
public class Priv {

    public static final int NORMAL = 0;
    public static final int ROOT = 1;
    public static final int SHIZUKU = 2;

    public static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    public static volatile int mode = NORMAL;
    public static volatile String detail = "普通权限 · 部分功能降级";

    public static volatile boolean rootChecked = false;
    public static volatile boolean rootOk = false;

    public static volatile boolean shizukuInstalled = false;
    public static volatile boolean shizukuAlive = false;
    public static volatile boolean shizukuGranted = false;
    public static volatile int shizukuVer = -1;
    public static volatile String shizukuErr = "";
    public static volatile long checkedAt = 0;

    private static boolean hookInstalled = false;

    /** root 是否可用（su 探测，结果缓存） */
    public static boolean detectRoot() {
        if (rootChecked) return rootOk;
        boolean ok = false;
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
            java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getInputStream()));
            String line = br.readLine();
            br.close();
            try {
                p.waitFor();
            } catch (Throwable ignore) {
            }
            ok = line != null && line.contains("uid=0");
        } catch (Throwable t) {
            ok = false;
        }
        rootOk = ok;
        rootChecked = true;
        return ok;
    }

    /** 以 root 执行一条命令，返回 stdout（失败返回空串） */
    public static String execRoot(String cmd) {
        if (!detectRoot()) return "";
        StringBuilder sb = new StringBuilder();
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            br.close();
            p.waitFor();
        } catch (Throwable ignore) {
        }
        return sb.toString().trim();
    }

    /** 保存一份 application context，Shizuku 绑定用户服务要用 */
    private static Context appCtx = null;
    private static IUserShell shell = null;
    private static rikka.shizuku.Shizuku.UserServiceArgs shellArgs = null;
    private static android.content.ServiceConnection shellConn = null;

    private static rikka.shizuku.Shizuku.UserServiceArgs argsOf(Context c) {
        if (shellArgs == null) {
            shellArgs = new rikka.shizuku.Shizuku.UserServiceArgs(
                    new android.content.ComponentName(c, UserShellService.class))
                    .daemon(false)
                    .processNameSuffix("shell")
                    .debuggable(false)
                    .version(1);
        }
        return shellArgs;
    }

    /** 绑一次 Shizuku 用户服务（内部等最多 1.6 秒），拿到就以 shell 身份跑命令 */
    private static IUserShell bindShell(final Context c) {
        if (shell != null) return shell;
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final android.os.IBinder[] holder = new android.os.IBinder[1];
        shellConn = new android.content.ServiceConnection() {
            public void onServiceConnected(android.content.ComponentName name, android.os.IBinder binder) {
                holder[0] = binder;
                latch.countDown();
            }

            public void onServiceDisconnected(android.content.ComponentName name) {
                shell = null;
            }
        };
        rikka.shizuku.Shizuku.UserServiceArgs args = argsOf(c);
        try {
            rikka.shizuku.Shizuku.bindUserService(args, shellConn);
        } catch (Throwable t) {
            shizukuErr = "用户服务绑定失败：" + t.getClass().getSimpleName();
            return null;
        }
        try {
            latch.await(1600, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable ignore) {
        }
        if (holder[0] == null) {
            shizukuErr = "Shizuku 用户服务没连上";
            try {
                rikka.shizuku.Shizuku.unbindUserService(args, shellConn, true);
            } catch (Throwable ignore) {
            }
            shellConn = null;
            return null;
        }
        shell = IUserShell.Stub.asInterface(holder[0]);
        return shell;
    }

    /** 以任意可用通道执行一条 shell 命令：有 root 走 su，没 root 走 Shizuku 用户服务，都没有返回空串 */
    public static String exec(String cmd) {
        if (cmd == null || cmd.length() == 0) return "";
        if (detectRoot()) return execRoot(cmd);
        if (shizukuAlive && shizukuGranted && appCtx != null) {
            try {
                IUserShell s = bindShell(appCtx);
                if (s == null) return "";
                String out = s.run(cmd);
                return out == null ? "" : out;
            } catch (Throwable t) {
                shell = null;
                shizukuErr = "执行失败：" + t.getClass().getSimpleName();
                return "";
            }
        }
        return "";
    }

    public static boolean shizukuPackageInstalled(Context c) {
        try {
            if (c == null) return false;
            c.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 安装 Shizuku binder 回调（只需一次） */
    public static void hook() {
        if (hookInstalled) return;
        hookInstalled = true;
        try {
            rikka.shizuku.Shizuku.addBinderReceivedListenerSticky(new rikka.shizuku.Shizuku.OnBinderReceivedListener() {
                public void onBinderReceived() {
                    probeShizuku();
                }
            });
            rikka.shizuku.Shizuku.addBinderDeadListener(new rikka.shizuku.Shizuku.OnBinderDeadListener() {
                public void onBinderDead() {
                    shizukuAlive = false;
                    shizukuGranted = false;
                    shizukuErr = "Shizuku 服务已断开";
                    refreshMode(null);
                }
            });
            rikka.shizuku.Shizuku.addRequestPermissionResultListener(
                    new rikka.shizuku.Shizuku.OnRequestPermissionResultListener() {
                        public void onRequestPermissionResult(int requestCode, int grantResult) {
                            shizukuGranted = grantResult == PackageManager.PERMISSION_GRANTED;
                            shizukuErr = shizukuGranted ? "" : "授权被拒绝";
                            probeShizuku();
                            refreshMode(null);
                        }
                    });
        } catch (Throwable t) {
            shizukuErr = "Shizuku 库不可用";
        }
    }

    private static void probeShizuku() {
        try {
            shizukuAlive = rikka.shizuku.Shizuku.pingBinder();
            if (shizukuAlive) {
                try {
                    shizukuVer = rikka.shizuku.Shizuku.getVersion();
                } catch (Throwable ignore) {
                }
                try {
                    shizukuGranted = rikka.shizuku.Shizuku.checkSelfPermission()
                            == PackageManager.PERMISSION_GRANTED;
                } catch (Throwable t) {
                    shizukuGranted = false;
                    shizukuErr = "未授权";
                }
            }
        } catch (Throwable t) {
            shizukuAlive = false;
            shizukuErr = "Shizuku 未运行";
        }
    }

    /** 发起 Shizuku 授权请求（会弹 Shizuku 的授权框） */
    public static boolean requestShizuku(Context c) {
        hook();
        try {
            probeShizuku();
            if (shizukuGranted) return true;
            if (!shizukuAlive) {
                shizukuErr = "Shizuku 未运行，请先启动";
                return false;
            }
            rikka.shizuku.Shizuku.requestPermission(1001);
            return true;
        } catch (Throwable t) {
            shizukuErr = "请求失败：" + t.getClass().getSimpleName();
            return false;
        }
    }

    /** 打开 Shizuku 应用 */
    public static void openShizuku(Context c) {
        if (c == null) return;
        try {
            Intent it = c.getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
            if (it != null) {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(it);
            } else {
                Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(web);
            }
        } catch (Throwable ignore) {
        }
    }

    /** 重新计算当前模式与说明 */
    public static void refreshMode(Context c) {
        checkedAt = System.currentTimeMillis();
        if (c != null) shizukuInstalled = shizukuPackageInstalled(c);
        if (rootOk) {
            mode = ROOT;
            detail = "ROOT · 全功能接管";
            return;
        }
        if (shizukuAlive && shizukuGranted) {
            mode = SHIZUKU;
            detail = "Shizuku · 已授权（v" + (shizukuVer < 0 ? "?" : shizukuVer) + "）";
            return;
        }
        mode = NORMAL;
        if (shizukuInstalled) {
            detail = shizukuAlive ? "普通权限 · Shizuku 待授权" : "普通权限 · Shizuku 未运行";
        } else {
            detail = "普通权限 · 建议安装 Shizuku";
        }
    }

    /** 一次完整检测（耗时，放后台线程） */
    public static void detect(Context c) {
        if (c != null) appCtx = c.getApplicationContext();
        hook();
        if (!rootChecked) detectRoot();
        probeShizuku();
        refreshMode(c);
    }

    public static String modeTag() {
        switch (mode) {
            case ROOT:
                return "ROOT";
            case SHIZUKU:
                return "SHIZUKU";
            default:
                return "NORMAL";
        }
    }

    public static String deviceTag() {
        String s = (Build.BRAND + " " + Build.MODEL).trim();
        return s.length() > 0 ? s : "Android";
    }
}
