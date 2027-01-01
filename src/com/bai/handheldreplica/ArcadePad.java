package com.bai.handheldreplica;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

/**
 * 街机厅的硬件键位表：把手柄 / 键盘按键映射成「语义动作」，
 * 再由 ArcadeActivity 按当前游戏翻译成它认得的那一个键。
 * 映射存 prefs.arcade_pad_map，用户可以自己改。
 */
public class ArcadePad {

    public static final String PREFS = "handheld_replica_prefs";
    public static final String KEY = "arcade_pad_map";

    /** 语义动作（顺序即界面展示顺序） */
    public static final String[] ACTIONS = {"UP", "DOWN", "LEFT", "RIGHT", "A", "B", "C", "START", "SELECT"};
    public static final String[] LABELS = {"方向上", "方向下", "方向左", "方向右",
            "A · 主键/跳/确认", "B · 副键/旋转/撤销", "C · 第三键/连发", "START · 开始", "SELECT · 选择/暂停"};

    /** 默认：手柄键 + 常用键盘键，逗号分隔的 KeyEvent keyCode */
    private static final String[] DEFAULTS = {
            "19,51",    // DPAD_UP + W
            "20,47",    // DPAD_DOWN + S
            "21,29",    // DPAD_LEFT + A
            "22,32",    // DPAD_RIGHT + D
            "96,62,23", // BUTTON_A + SPACE + DPAD_CENTER
            "97,54",    // BUTTON_B + Z
            "99,53,100",// BUTTON_X + X + BUTTON_Y
            "108,66",   // BUTTON_START + ENTER
            "109,44"    // BUTTON_SELECT + P
    };

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String rawFor(Context c, String action) {
        int i = indexOf(action);
        if (i < 0) return "";
        String v = sp(c).getString(KEY + "_" + action, null);
        return v == null ? DEFAULTS[i] : v;
    }

    public static int indexOf(String action) {
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i].equals(action)) return i;
        return -1;
    }

    /** 某个动作绑定的全部 keyCode */
    public static int[] codesFor(Context c, String action) {
        String raw = rawFor(c, action);
        if (raw.trim().length() == 0) return new int[0];
        String[] parts = raw.split(",");
        int[] out = new int[parts.length];
        int n = 0;
        for (String p : parts) {
            try {
                out[n++] = Integer.parseInt(p.trim());
            } catch (Throwable ignore) {
                n--;
            }
        }
        if (n == out.length) return out;
        int[] cut = new int[n];
        System.arraycopy(out, 0, cut, 0, n);
        return cut;
    }

    /** 按键 → 动作（找不到返回 null） */
    public static String actionOf(Context c, int keyCode) {
        for (String a : ACTIONS) {
            int[] codes = codesFor(c, a);
            for (int code : codes) if (code == keyCode) return a;
        }
        return null;
    }

    /** 绑定：把某个动作改为单键（用户改键后的结果） */
    public static void bind(Context c, String action, int keyCode) {
        sp(c).edit().putString(KEY + "_" + action, String.valueOf(keyCode)).apply();
    }

    public static void resetAll(Context c) {
        SharedPreferences.Editor e = sp(c).edit();
        for (String a : ACTIONS) e.remove(KEY + "_" + a);
        e.apply();
    }

    /** 人类可读的键名 */
    public static String nameOf(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: return "十字上";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "十字下";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "十字左";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "十字右";
            case KeyEvent.KEYCODE_DPAD_CENTER: return "十字中";
            case KeyEvent.KEYCODE_BUTTON_A: return "手柄A";
            case KeyEvent.KEYCODE_BUTTON_B: return "手柄B";
            case KeyEvent.KEYCODE_BUTTON_C: return "手柄C";
            case KeyEvent.KEYCODE_BUTTON_X: return "手柄X";
            case KeyEvent.KEYCODE_BUTTON_Y: return "手柄Y";
            case KeyEvent.KEYCODE_BUTTON_L1: return "手柄L1";
            case KeyEvent.KEYCODE_BUTTON_R1: return "手柄R1";
            case KeyEvent.KEYCODE_BUTTON_L2: return "手柄L2";
            case KeyEvent.KEYCODE_BUTTON_R2: return "手柄R2";
            case KeyEvent.KEYCODE_BUTTON_START: return "START";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "SELECT";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "左摇杆按下";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "右摇杆按下";
            case KeyEvent.KEYCODE_SPACE: return "空格";
            case KeyEvent.KEYCODE_ENTER: return "回车";
            case KeyEvent.KEYCODE_TAB: return "Tab";
            case KeyEvent.KEYCODE_SHIFT_LEFT: return "左Shift";
            default:
                String n = KeyEvent.keyCodeToString(keyCode);
                if (n == null) return "#" + keyCode;
                if (n.startsWith("KEYCODE_")) n = n.substring(8);
                return n;
        }
    }

    /** 一行摘要，给街机厅 / 设置页展示 */
    public static String describe(Context c) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ACTIONS.length; i++) {
            int[] codes = codesFor(c, ACTIONS[i]);
            if (codes.length == 0) continue;
            if (sb.length() > 0) sb.append("  ");
            sb.append(ACTIONS[i]).append('=').append(nameOf(codes[0]));
        }
        return sb.toString();
    }
}
