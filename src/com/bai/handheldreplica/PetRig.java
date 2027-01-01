package com.bai.handheldreplica;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * 立绘骨骼（程序化 2D 蒙皮）。
 *
 * 不换素材也能让立绘真的"动骨骼"：把整张立绘按 6×12 的网格切块，
 * 每个网格顶点按它在身体上的位置分配骨骼权重（头 / 颈 / 躯干 / 双臂 / 裙摆 / 落脚），
 * 再按关节角度算出位移，用 drawBitmapMesh 做网格蒙皮。
 *
 * 于是同一张 PNG 可以做到：呼吸起伏、脊柱左右摇摆、点头、摇头、招手、
 * 裙摆滞后抖动、走路时的躯干扭动 —— 六个角色各有一套骨骼参数，动作幅度互不相同。
 */
public class PetRig {

    public static final int MW = 6;   // 横向网格
    public static final int MH = 12;  // 纵向网格

    /**
     * 六个角色的骨骼参数：
     * [0] 头顶权重（头多大） [1] 颈部位置(0~1，越小脖子越高)
     * [2] 呼吸幅度(px，设计稿单位) [3] 摇摆幅度 [4] 点头幅度
     * [5] 手臂摆幅 [6] 裙摆幅度 [7] 相位偏移
     */
    private static final float[][] RIG = {
            // 星岚：冷静重心稳，动作小
            {0.26f, 0.30f, 2.2f, 2.4f, 3.0f, 5.0f, 2.0f, 0.0f},
            // 小柠：活泼，晃得最明显
            {0.27f, 0.31f, 3.4f, 4.2f, 4.6f, 7.5f, 3.4f, 1.1f},
            // 金曜：端得住，上半身稳、裙摆小
            {0.25f, 0.29f, 2.0f, 2.0f, 2.6f, 4.0f, 1.6f, 2.2f},
            // 阿焰：幅度最大，像总在蹦
            {0.28f, 0.32f, 4.0f, 5.2f, 5.4f, 8.5f, 4.2f, 3.3f},
            // 夜幽：慢，几乎只是呼吸
            {0.26f, 0.30f, 1.6f, 1.6f, 2.2f, 3.4f, 1.2f, 4.4f},
            // 小柚：圆滚滚，裙摆抖得勤
            {0.29f, 0.33f, 3.0f, 3.4f, 4.0f, 6.0f, 4.6f, 5.5f},
            // 小肥：大裙摆加鲸尾，摆得慢但幅度不小
            {0.27f, 0.31f, 2.6f, 3.0f, 3.0f, 5.0f, 6.4f, 6.6f},
    };

    private final float[] verts = new float[(MW + 1) * (MH + 1) * 2];

    private float[] rig(int who) {
        int i = Math.max(0, Math.min(RIG.length - 1, who));
        return RIG[i];
    }

    /**
     * 把立绘画进一块 (-halfW,-h)~(halfW,0) 的本地坐标里（调用方已经做过平移/旋转/缩放）。
     *
     * @param now     uptimeMillis
     * @param who     角色序号 0..5
     * @param act     当前动作：0 待机 / 1 招手 / 2 跳 / 3 点头 / 4 抖 / 5 转身 / 6 走 / 7 呼吸 / 9 摇头
     * @param actAt   动作开始时间
     * @param press   被按下的程度 0..1（会压缩上身）
     * @param beat    音乐节拍强度 0..1（跟唱时叠加）
     */
    public void draw(Canvas c, Bitmap bm, float halfW, float h, Paint p,
                     long now, int who, int act, long actAt, float press, float beat) {
        if (bm == null) return;
        float[] g = rig(who);
        float headTop = g[0];          // 头部占的高度比例
        float neck = g[1];             // 颈部高度比例（1-v 方向）
        float bAmp = g[2];
        float swayAmp = g[3];
        float nodAmp = g[4];
        float armAmp = g[5];
        float skirtAmp = g[6];
        float phase = g[7];

        long t = now;

        // ---- 各关节的角度 ----
        float breath = (float) Math.sin(t / 780.0 + phase) * bAmp;
        float sway = (float) Math.sin(t / 2100.0 + phase * 0.7) * swayAmp;
        float nod = (float) Math.sin(t / 1500.0 + phase) * nodAmp * 0.4f;
        float armSwing = (float) Math.sin(t / 1400.0 + phase) * armAmp * 0.25f;
        float skirt = (float) Math.sin(t / 900.0 + phase * 1.3) * skirtAmp * 0.4f;
        float shake = 0f;

        float actP = -1f;
        if (act != 0 && actAt > 0) actP = (now - actAt) / 1000f;

        switch (act) {
            case 1: { // 招手：右臂抬起摆动 + 头轻侧 + 身体跟着晃
                float e = Math.min(1f, actP / 1.1f);
                float raise = (float) Math.sin(Math.PI * Math.min(1f, e * 1.6f));
                armSwing += (float) Math.sin(actP * 9.5) * armAmp * 1.5f * raise;
                sway += (float) Math.sin(actP * 5.5) * swayAmp * 0.8f * raise;
                nod += (float) Math.sin(actP * 4.0) * nodAmp * 0.7f * raise;
                skirt += (float) Math.sin(actP * 6.0) * skirtAmp * 0.9f * raise;
                break;
            }
            case 2: { // 跳：起跳时上身被拉长，落地压缩
                float e = Math.min(1f, actP / 0.72f);
                float up = (float) Math.sin(Math.PI * e);
                breath += up * bAmp * 2.2f;
                skirt += up * skirtAmp * 2.0f;
                break;
            }
            case 3: { // 点头：三下
                float e = Math.min(1f, actP / 0.9f);
                nod += (float) Math.sin(e * Math.PI * 3) * nodAmp * 1.8f;
                break;
            }
            case 4: { // 抖：高频小幅左右
                float e = Math.max(0f, 1f - actP / 1.7f);
                shake = (float) Math.sin(actP * 26.0) * swayAmp * 1.6f * e;
                break;
            }
            case 6: { // 走：躯干扭动 + 裙摆左右滞后
                float e = Math.min(1f, actP / 1.5f);
                float w = (float) Math.sin(actP * 8.0);
                sway += w * swayAmp * 1.6f * e;
                skirt += (float) Math.sin(actP * 8.0 - 0.8) * skirtAmp * 1.8f * e;
                armSwing += w * armAmp * 1.2f * e;
                break;
            }
            case 7: { // 深呼吸
                float e = Math.min(1f, actP / 1.25f);
                breath += (float) Math.sin(e * Math.PI) * bAmp * 3.0f;
                break;
            }
            case 9: { // 摇头
                float e = Math.min(1f, actP / 0.9f);
                nod += (float) Math.sin(e * Math.PI * 4) * nodAmp * 2.0f;
                break;
            }
            default:
        }

        // 跟唱：叠节拍
        if (beat > 0f) {
            sway += (float) Math.sin(t / 190.0) * swayAmp * 0.9f * beat;
            skirt += (float) Math.sin(t / 170.0) * skirtAmp * 1.1f * beat;
            breath += Math.abs((float) Math.sin(t / 190.0)) * bAmp * 0.6f * beat;
        }

        float compress = press * 0.06f;   // 被按：上身压一点
        float sx = 0f;
        int k = 0;
        for (int j = 0; j <= MH; j++) {
            float v = j / (float) MH;             // 0 顶 → 1 底
            float up = 1f - v;                    // 越靠头越大
            float bodyW = clamp((0.92f - v) / 0.92f, 0f, 1f);   // 腰以上参与躯干摆动
            float headW = v < neck ? (neck - v) / neck : 0f;     // 头部权重
            float skirtW = v > 0.62f ? (v - 0.62f) / 0.38f : 0f; // 裙摆权重
            for (int i = 0; i <= MW; i++) {
                float u = i / (float) MW;
                float x = -halfW + u * halfW * 2f;
                float y = -h + v * h;

                // 脊柱：腰以上整体摆，越靠上摆得越多
                sx = sway * bodyW + shake * (0.4f + 0.6f * bodyW);
                // 呼吸：整条躯干纵向起伏，脚底不动
                float sy = -breath * up;

                // 头部：点头（纵向）+ 侧倾（横向），以脖子为轴
                sx += nod * headW * 0.55f;
                sy += -Math.abs(nod) * headW * 0.25f;

                // 双臂：左右两侧中段的人形轮廓横向甩动
                float side = 0f;
                if (u < 0.22f) side = (0.22f - u) / 0.22f;
                else if (u > 0.78f) side = (u - 0.78f) / 0.22f;
                if (side > 0f) {
                    float bandV = (v > 0.22f && v < 0.62f) ? 1f - Math.abs(v - 0.42f) / 0.20f : 0f;
                    bandV = clamp(bandV, 0f, 1f);
                    sx += armSwing * side * bandV * (u > 0.5f ? 1f : -0.75f);
                }

                // 裙摆：下半身左右滞后，越往下越大（脚保持不动）
                float skirtFoot = skirtW * (1f - skirtW * 0.25f);
                sx += skirt * skirtFoot;
                sy += -Math.abs(skirt) * skirtFoot * 0.18f;

                // 被按：从上往下压，脚底不压
                sy += compress * h * up * up;
                // 头整体略缩（呼吸压迫感）
                if (v < headTop) sy += breath * 0.35f * headW;

                verts[k++] = x + sx;
                verts[k++] = y + sy;
            }
        }
        try {
            c.drawBitmapMesh(bm, MW, MH, verts, 0, null, 0, p);
        } catch (Throwable t2) {
            c.drawBitmap(bm, null, new android.graphics.RectF(-halfW, -h, halfW, 0), p);
        }
    }

    private static float clamp(float v, float a, float b) {
        return v < a ? a : (v > b ? b : v);
    }
}
