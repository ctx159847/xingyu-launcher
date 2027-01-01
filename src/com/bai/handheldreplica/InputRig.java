package com.bai.handheldreplica;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Build;
import android.view.InputDevice;

import java.util.Set;

/**
 * 外设识别：手柄 / 键盘 / 鼠标，支持热插拔（OTG 有线、蓝牙无线）。
 * 只做检测与描述，具体操控逻辑在 HomeView 的按键分发里。
 */
public class InputRig implements InputManager.InputDeviceListener {

    public static volatile boolean ready = false;
    public static volatile boolean padOn = false;
    public static volatile boolean kbOn = false;
    public static volatile boolean mouseOn = false;

    public static volatile String padName = "";
    public static volatile String kbName = "";
    public static volatile String mouseName = "";
    public static volatile String padLink = "";
    public static volatile String kbLink = "";

    public static volatile int padCount = 0;
    public static volatile int kbCount = 0;

    public static volatile long changedAt = 0;
    public static volatile boolean justChanged = false;

    private static InputRig inst;
    private static Context app;

    public static void init(Context c) {
        android.content.Context appCtx = c == null ? null : c.getApplicationContext();
        app = appCtx;
        if (inst == null) {
            try {
                inst = new InputRig();
                InputManager im = (InputManager) appCtx.getSystemService(Context.INPUT_SERVICE);
                if (im != null) im.registerInputDeviceListener(inst, null);
            } catch (Throwable ignore) {
                inst = null;
            }
        }
        scan();
    }

    private static void scan() {
        int pads = 0, kbs = 0;
        String pn = "", pl = "", kn = "", kl = "", mn = "";
        boolean mo = false;
        try {
            int[] ids = InputDevice.getDeviceIds();
            for (int i = 0; i < ids.length; i++) {
                InputDevice d = InputDevice.getDevice(ids[i]);
                if (d == null || d.isVirtual()) continue;
                int src = d.getSources();
                String name = d.getName() == null ? "" : d.getName();
                boolean hasPad = (src & InputDevice.SOURCE_GAMEPAD) != 0
                        || (src & InputDevice.SOURCE_JOYSTICK) != 0;
                boolean hasKb = (src & InputDevice.SOURCE_KEYBOARD) != 0
                        && (src & InputDevice.SOURCE_TOUCHSCREEN) == 0;
                boolean pointer = (src & InputDevice.SOURCE_MOUSE) != 0
                        || (src & InputDevice.SOURCE_TOUCHPAD) != 0;
                // 很多键盘/一体机也会带上 JOYSTICK 标记，先按名字判定，再按 source 兜底
                String lower = name.toLowerCase();
                boolean namePad = lower.contains("gamepad") || lower.contains("controller")
                        || lower.contains("joystick") || lower.contains("xbox")
                        || lower.contains("dualshock") || lower.contains("dualsense")
                        || lower.contains("switch") || lower.contains("手柄") || lower.contains("摇杆");
                boolean nameKb = lower.contains("keyboard") || lower.contains("键盘")
                        || lower.contains("kbd") || lower.contains("虚拟键");
                boolean gamepad;
                boolean keyboard;
                if (namePad) {
                    gamepad = hasPad || true;
                    keyboard = false;
                } else if (nameKb) {
                    gamepad = false;
                    keyboard = true;
                } else if (hasKb) {
                    gamepad = false;
                    keyboard = true;
                } else {
                    gamepad = hasPad || hasKb;
                    keyboard = false;
                }
                if (pointer && !gamepad && !keyboard) {
                    mo = true;
                    if (mn.length() == 0) mn = name;
                    continue;
                }
                if (gamepad) {
                    pads++;
                    if (pn.length() == 0) {
                        pn = name;
                        pl = linkOf(name);
                    }
                } else if (keyboard) {
                    kbs++;
                    if (kn.length() == 0) {
                        kn = name;
                        kl = linkOf(name);
                    }
                } else if (pointer) {
                    mo = true;
                    if (mn.length() == 0) mn = name;
                }
            }
        } catch (Throwable ignore) {
        }
        boolean padNow = pads > 0;
        boolean changed = padNow != padOn || kbs > 0 != kbOn;
        padCount = pads;
        kbCount = kbs;
        padOn = padNow;
        kbOn = kbs > 0;
        mouseOn = mo;
        padName = pn;
        padLink = pl;
        kbName = kn;
        kbLink = kl;
        mouseName = mn;
        ready = true;
        if (changed) {
            changedAt = System.currentTimeMillis();
            justChanged = true;
        }
    }

    /** 蓝牙已配对同名设备 → 无线，否则当有线 */
    private static String linkOf(String name) {
        if (name == null || name.length() == 0) return "未知";
        try {
            BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
            if (ba != null && ba.isEnabled()) {
                Set<BluetoothDevice> bonded = ba.getBondedDevices();
                if (bonded != null) {
                    for (BluetoothDevice bd : bonded) {
                        String bn = bd.getName();
                        if (bn != null && (bn.equalsIgnoreCase(name) || name.contains(bn)
                                || bn.contains(name))) {
                            return "蓝牙无线";
                        }
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return "USB / OTG 有线";
    }

    public void onInputDeviceAdded(int deviceId) {
        scan();
    }

    public void onInputDeviceRemoved(int deviceId) {
        scan();
    }

    public void onInputDeviceChanged(int deviceId) {
        scan();
    }

    /** 一句话摘要，给桌面 HUD 用 */
    public static String summary() {
        if (!ready) return "外设检测中…";
        if (padOn) return "手柄 · " + tagName(padName) + "（" + padLink + "）";
        if (kbOn) return "键盘 · " + tagName(kbName) + "（" + kbLink + "）";
        if (mouseOn) return "鼠标 · " + tagName(mouseName);
        return "未接外设 · 触屏操控";
    }

    /** MuMu/雷电这类模拟器会自造 "Xiaomi Joystick (US)" 之类虚拟设备，标注出来别当真实手柄 */
    static String tagName(String n) {
        if (n == null) return "";
        if (n.contains("(US)") || n.contains("(Virtual)") || n.toLowerCase().contains("virtual"))
            return n.replace("(US)", "（模拟器虚拟设备）") + " · 仅演示";
        return n;
    }

    public static String flags() {
        StringBuilder sb = new StringBuilder();
        if (padOn) sb.append("PAD×").append(padCount).append(' ');
        if (kbOn) sb.append("KB×").append(kbCount).append(' ');
        if (mouseOn) sb.append("MOUSE ");
        if (sb.length() == 0) sb.append("TOUCH");
        return sb.toString().trim();
    }

    public static boolean anyPad() {
        return padOn;
    }

    public static boolean anyKey() {
        return kbOn;
    }

    public static String describeAll() {
        StringBuilder sb = new StringBuilder();
        sb.append("手柄：").append(padOn ? (padCount + " 个 · " + tagName(padName) + " · " + padLink) : "未接入").append('\n');
        sb.append("键盘：").append(kbOn ? (kbCount + " 个 · " + tagName(kbName) + " · " + kbLink) : "未接入").append('\n');
        sb.append("鼠标/触控板：").append(mouseOn ? tagName(mouseName) : "未接入");
        return sb.toString();
    }
}
