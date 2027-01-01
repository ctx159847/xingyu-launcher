package com.bai.handheldreplica;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;

/**
 * 界面音效：不依赖音频文件，现场合成 PCM 播放。
 * 受设置里的「切换音效」开关与「音效音量」滑块控制（sound_enabled / sound_volume）。
 */
public class Fx {

    private static final int RATE = 44100;
    private static final Handler H = new Handler(Looper.getMainLooper());

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE);
    }

    private static boolean on(Context c) {
        if (c == null) return false;
        try {
            return sp(c).getBoolean("sound_enabled", true);
        } catch (Throwable t) {
            return false;
        }
    }

    private static float vol(Context c) {
        try {
            float v = sp(c).getFloat("sound_volume", 0.9f);
            return Math.max(0f, Math.min(1f, v));
        } catch (Throwable t) {
            return 0.9f;
        }
    }

    // ================= 对外音效 =================

    /** 启动应用：低频起、高频收的上滑音，尾巴带一点金属感 */
    public static void launch(Context c) {
        if (!on(c)) return;
        float[] a = sweep(430f, 1160f, 105, 0.55f, 0.9f, 0.35f);
        float[] b = sweep(1160f, 1560f, 55, 0.35f, 0.7f, 0.18f);
        play(c, join(a, b), 0.9f);
    }

    /** 选中 / 轻点：极短的高频点击 */
    public static void tap(Context c) {
        if (!on(c)) return;
        play(c, sweep(1500f, 1180f, 26, 0.2f, 0.6f, 0.05f), 0.55f);
    }

    /** 返回 / 收起：下行音 */
    public static void off(Context c) {
        if (!on(c)) return;
        play(c, sweep(980f, 430f, 90, 0.35f, 0.85f, 0.2f), 0.7f);
    }

    /** 提示 / 完成：两声短促上行 */
    public static void done(Context c) {
        if (!on(c)) return;
        float[] a = sweep(880f, 880f, 45, 0.15f, 0.7f, 0.1f);
        float[] b = sweep(1320f, 1320f, 70, 0.15f, 0.8f, 0.12f);
        play(c, join(join(a, silence(20)), b), 0.7f);
    }

    // ================= 合成 =================

    /** 频率从 f0 扫到 f1，ms 毫秒，attack/decay 为包络比例，ring 为叠一层五度的量 */
    private static float[] sweep(float f0, float f1, int ms, float attack, float decay, float ring) {
        int n = Math.max(1, RATE * ms / 1000);
        float[] out = new float[n];
        double phase = 0, phase2 = 0;
        int atk = Math.max(1, (int) (n * Math.max(0.01f, attack)));
        for (int i = 0; i < n; i++) {
            float t = i / (float) n;
            double f = f0 + (f1 - f0) * t;
            phase += 2 * Math.PI * f / RATE;
            phase2 += 2 * Math.PI * (f * 1.5) / RATE;
            // 三角波 + 少量方波，听起来更“电子”
            double tri = 2.0 / Math.PI * Math.asin(Math.sin(phase));
            double sq = Math.signum(Math.sin(phase2)) * 0.12;
            double env = i < atk ? (i / (double) atk) : Math.pow(1.0 - (i - atk) / (double) Math.max(1, n - atk), 1.0 + decay * 2);
            out[i] = (float) ((tri + sq * ring) * env);
        }
        return out;
    }

    private static float[] silence(int ms) {
        return new float[Math.max(1, RATE * ms / 1000)];
    }

    private static float[] join(float[] a, float[] b) {
        float[] out = new float[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static void play(final Context c, float[] data, float gain) {
        try {
            float v = vol(c) * gain;
            if (v <= 0.01f) return;
            short[] pcm = new short[data.length];
            for (int i = 0; i < data.length; i++) {
                float s = data[i] * v;
                if (s > 1f) s = 1f;
                if (s < -1f) s = -1f;
                pcm[i] = (short) (s * 26000);
            }
            final AudioTrack t = new AudioTrack(AudioManager.STREAM_MUSIC, RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    pcm.length * 2, AudioTrack.MODE_STATIC);
            t.write(pcm, 0, pcm.length);
            t.play();
            H.postDelayed(new Runnable() {
                public void run() {
                    try {
                        t.stop();
                    } catch (Throwable ignore) {
                    }
                    try {
                        t.release();
                    } catch (Throwable ignore) {
                    }
                }
            }, 800);
        } catch (Throwable ignore) {
        }
    }
}
