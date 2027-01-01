package com.bai.handheldreplica;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/**
 * 星屿桌面 · 系统栏处理
 *
 * 三次踩过的坑都在这里：
 *  1) 先把状态栏与导航栏一起 hide()：手势导航下导航栏被隐藏，返回手势被吃掉；
 *  2) 后来改成导航栏保持显示但透明底：三键的白色图标叠在浅色主题上等于看不见；
 *  3) 再后来「三键模式」下 hideNav 仍会被打开，直接把三键藏没。
 *
 * 现在的规则只有一条：本应用永不隐藏、也不透明化导航栏，只隐藏状态栏保持满屏。
 */
public final class SystemBarsV2 {

    private SystemBarsV2() {
    }

    public static void apply(Window window) {
        if (window == null) return;
        // 说明：导航栏一律不由本应用隐藏，也不做透明底。
        // 早期版本在「三键模式」下会隐藏导航栏、并把导航栏设成透明，
        // 结果三键按钮被藏掉/在浅色背景上看不见，用户侧表现就是"三键用不了"。
        Context ctx = window.getContext();
        SharedPreferences sp = ctx.getSharedPreferences("handheld_replica_prefs", Context.MODE_PRIVATE);
        // 这个开关现在只决定顶部状态栏是否隐藏，碰不到导航栏
        boolean hideStatus = sp.getBoolean("auto_hide_system_bars", true);

        try {
            window.setStatusBarColor(Color.TRANSPARENT);
            // 导航栏给一层深色实底 + 白色图标：
            // 早前这里是透明底（0x00000000），三键的白色图标叠在浅色主题背景上等于看不见，
            // 表现就是"三键也没了"。给实底后三键任何主题下都清晰可点。
            window.setNavigationBarColor(0xE60B1420);
            if (Build.VERSION.SDK_INT >= 29) {
                window.setNavigationBarContrastEnforced(false);
                window.setNavigationBarDividerColor(0x00000000);
                window.setStatusBarContrastEnforced(false);
            }
            View decor = window.getDecorView();
            if (decor != null) {
                // 不再 LAYOUT_HIDE_NAVIGATION：内容不伸进导航栏区，导航栏保留自己的底
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
                WindowInsetsController c = decor.getWindowInsetsController();
                if (c != null) {
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_DEFAULT);
                    // 清掉"浅色导航栏"标志，强制白色三键图标
                    c.setSystemBarsAppearance(0,
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                    if (hideStatus) {
                        c.hide(WindowInsets.Type.statusBars());
                    } else {
                        c.show(WindowInsets.Type.statusBars());
                    }
                    c.show(WindowInsets.Type.navigationBars());
                }
            }
        } catch (Throwable ignore) {
        }
    }
}
