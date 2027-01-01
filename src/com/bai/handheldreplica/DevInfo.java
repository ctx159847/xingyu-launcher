package com.bai.handheldreplica;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;

import java.util.Locale;

/**
 * 设备状态读取：存储空间、内存、电量、温度、开机时长。
 * 供桌面宠物台词、AI 系统提示、战术状态栏共用。
 */
public class DevInfo {

    public long storageTotal = 0, storageFree = 0;
    public long ramTotal = 0, ramFree = 0;
    public int batteryPct = -1;
    public int batteryStatus = -1;
    public float batteryTemp = 0f;
    public long uptimeMs = 0;

    public static DevInfo read(Context ctx) {
        DevInfo d = new DevInfo();
        try {
            StatFs sf = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long bs = sf.getBlockSizeLong();
            d.storageTotal = bs * sf.getBlockCountLong();
            d.storageFree = bs * sf.getAvailableBlocksLong();
        } catch (Throwable ignore) {
        }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            d.ramTotal = mi.totalMem;
            d.ramFree = mi.availMem;
        } catch (Throwable ignore) {
        }
        try {
            Intent it = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (it != null) {
                int level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) d.batteryPct = Math.round(level * 100f / scale);
                d.batteryStatus = it.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                d.batteryTemp = it.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            }
        } catch (Throwable ignore) {
        }
        d.uptimeMs = SystemClock.elapsedRealtime();
        return d;
    }

    public static String gb(long bytes) {
        if (bytes <= 0) return "—";
        return String.format(Locale.US, "%.1f", bytes / 1073741824.0);
    }

    public static String gb2(long bytes) {
        if (bytes <= 0) return "—";
        return String.format(Locale.US, "%.0f", bytes / 1073741824.0);
    }

    public boolean charging() {
        return batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING
                || batteryStatus == BatteryManager.BATTERY_STATUS_FULL;
    }

    public int ramUsedPct() {
        if (ramTotal <= 0) return -1;
        return (int) Math.round((ramTotal - ramFree) * 100.0 / ramTotal);
    }

    public int storageUsedPct() {
        if (storageTotal <= 0) return -1;
        return (int) Math.round((storageTotal - storageFree) * 100.0 / storageTotal);
    }

    /** 给 AI 注入的一段设备实况。 */
    public String forAi() {
        StringBuilder sb = new StringBuilder();
        sb.append("当前设备：").append(Build.BRAND).append(' ').append(Build.MODEL)
                .append(" / Android ").append(Build.VERSION.RELEASE).append('\n');
        sb.append("存储：总 ").append(gb(storageTotal)).append("GB，剩余 ")
                .append(gb(storageFree)).append("GB（已用 ").append(storageUsedPct()).append("%）\n");
        sb.append("内存：总 ").append(gb(ramTotal)).append("GB，可用 ")
                .append(gb(ramFree)).append("GB（已用 ").append(ramUsedPct()).append("%）\n");
        sb.append("电量：").append(batteryPct).append('%')
                .append(charging() ? "（充电中）" : "（放电中）")
                .append("，温度 ").append(String.format(Locale.US, "%.1f", batteryTemp)).append("℃\n");
        sb.append("开机已 ").append(uptimeMs / 3600000L).append(" 小时 ")
                .append((uptimeMs % 3600000L) / 60000L).append(" 分钟\n");
        sb.append("回答涉及设备空间、电量、温度的问题时必须使用上面这些真实数字，不要编。\n");
        return sb.toString();
    }

    /** 一句话实况，给宠物台词用。 */
    public String brief() {
        return "存储剩 " + gb(storageFree) + "GB / 内存已用 " + ramUsedPct() + "%";
    }
}
