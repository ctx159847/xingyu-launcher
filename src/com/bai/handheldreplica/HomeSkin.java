package com.bai.handheldreplica;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * 星屿桌面 · 五套电竞皮肤配色与背景装饰层
 * 皮肤只负责「氛围」：配色、光环、网格、粒子、扫描线。
 */
public final class HomeSkin {

    public final String name;
    public final String tag;
    public final int primary;      // 主强调色
    public final int secondary;    // 次强调色
    public final int hot;          // 高亮/警示色
    public final int textMain;
    public final int textDim;
    public final int panel;        // 面板底色（带透明）
    public final int panelEdge;    // 面板描边
    public final int deepFill;     // 更深的面板底

    public final int motif;        // 0 网格地平线 1 极光 2 电路 3 熔岩 4 故障 5 樱花
    public final boolean round;    // true 用圆角软面板，false 用切角霓虹面板

    HomeSkin(String name, String tag, int primary, int secondary, int hot,
             int textMain, int textDim, int panel, int panelEdge, int deepFill, int motif) {
        this(name, tag, primary, secondary, hot, textMain, textDim, panel, panelEdge, deepFill, motif, false);
    }

    HomeSkin(String name, String tag, int primary, int secondary, int hot,
             int textMain, int textDim, int panel, int panelEdge, int deepFill, int motif, boolean round) {
        this.name = name;
        this.tag = tag;
        this.primary = primary;
        this.secondary = secondary;
        this.hot = hot;
        this.textMain = textMain;
        this.textDim = textDim;
        this.panel = panel;
        this.panelEdge = panelEdge;
        this.deepFill = deepFill;
        this.motif = motif;
        this.round = round;
    }

    public static final HomeSkin[] ALL = {
            new HomeSkin("深空默认", "ESPORTS NIGHT", 0xFF58E0FF, 0xFF2E9BD8, 0xFF7CFFCB,
                    0xFFE8F8FF, 0xFF7E98AB, 0xE6101C28, 0xFF27455A, 0xF00A121C, 0),
            new HomeSkin("Aurora 极光", "AURORA BOREALIS", 0xFF3FE0A0, 0xFF12A9A2, 0xFFB6FF5C,
                    0xFFE6FFF6, 0xFF7BA79A, 0xE60B1F1C, 0xFF1F5348, 0xF0071512, 1),
            new HomeSkin("Gold 暗金", "GOLDEN ARMORY", 0xFFFFC24B, 0xFFFF8E2E, 0xFFFFE79A,
                    0xFFFFF6E2, 0xFFB9A277, 0xE61F1710, 0xFF54401F, 0xF0120D07, 2),
            new HomeSkin("Magma 熔岩", "MAGMA CORE", 0xFFFF6B4A, 0xFFFF3B1F, 0xFFFFD24B,
                    0xFFFFEDE6, 0xFFC08A78, 0xE623120D, 0xFF5C2A1E, 0xF0140906, 3),
            new HomeSkin("Lumen 晨光", "LUMEN MORNING", 0xFFFFA45C, 0xFFF79AC0, 0xFFFFE29B,
                    0xFFFFF8F0, 0xFFC8A793, 0xE6FFF1E4, 0xFFF7C79A, 0xF0332018, 6, true),
            new HomeSkin("Sakura 樱花", "SAKURA MOE", 0xFFFF93BE, 0xFFC6A6FF, 0xFFFFE29B,
                    0xFFFFF4F8, 0xFFD6A8C2, 0xE6402438, 0xFFFFA8CB, 0xF02A1520, 5, true),
            new HomeSkin("DeepSeek 大肥鱼", "DEEPSEEK WHALE", 0xFF4D8DFF, 0xFF2A4BC4, 0xFF7FE3FF,
                    0xFFEAF2FF, 0xFF8FA6C4, 0xE60C1730, 0xFF2C4A7A, 0xF0060E1E, 7, true),
    };

    public static HomeSkin get(int index) {
        if (index < 0 || index >= ALL.length) index = 0;
        return ALL[index];
    }

    /** 背景装饰层：按皮肤画不同的氛围 */
    public void drawAtmosphere(Canvas c, float w, float h, long t) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float phase = (t % 9000L) / 9000f;
        switch (motif) {
            case 0: { // 星轨 + 地平线网格
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f);
                p.setColor(withAlpha(primary, 40));
                for (int i = 0; i < 3; i++) {
                    float r = w * (0.22f + i * 0.14f);
                    c.drawArc(new RectF(w * 0.5f - r, h * 0.62f - r, w * 0.5f + r, h * 0.62f + r),
                            -170 + phase * 22, 150, false, p);
                }
                drawHorizonGrid(c, w, h, 6, primary, 26);
                drawParticles(c, w, h, t, primary, 26);
                break;
            }
            case 1: { // 极光飘带
                for (int k = 0; k < 3; k++) {
                    Path path = new Path();
                    float baseY = h * (0.16f + k * 0.09f);
                    path.moveTo(-40, baseY);
                    for (int x = 0; x <= w + 40; x += 24) {
                        float y = baseY + (float) Math.sin(x / 190f + phase * 6.3 + k) * 26
                                + (float) Math.sin(x / 61f + k * 2) * 8;
                        path.lineTo(x, y);
                    }
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(22 - k * 6);
                    p.setColor(withAlpha(k == 0 ? primary : secondary, 26 - k * 6));
                    c.drawPath(path, p);
                }
                drawParticles(c, w, h, t, primary, 30);
                break;
            }
            case 2: { // 电路蜂窝
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f);
                p.setColor(withAlpha(primary, 30));
                float r = 26;
                for (int row = 0; row < 6; row++) {
                    for (int col = 0; col < 9; col++) {
                        if ((row + col) % 3 == 0) continue;
                        float cx = 80 + col * r * 1.9f + (row % 2) * r * 0.95f;
                        float cy = h * 0.72f + row * r * 0.86f;
                        c.drawPath(hexPath(cx, cy, r * 0.9f), p);
                    }
                }
                drawHorizonGrid(c, w, h, 5, secondary, 18);
                break;
            }
            case 3: { // 熔岩裂纹 + 火星
                p.setStyle(Paint.Style.STROKE);
                for (int k = 0; k < 5; k++) {
                    Path path = new Path();
                    float x = (k + 0.5f) * w / 5f;
                    path.moveTo(x, h * 0.52f);
                    float y = h * 0.52f;
                    while (y < h + 20) {
                        x += (float) Math.sin(y / 44f + k * 1.7f) * 26;
                        y += 26;
                        path.lineTo(x, y);
                    }
                    p.setStrokeWidth(2.4f);
                    p.setColor(withAlpha(k % 2 == 0 ? primary : secondary, 44));
                    c.drawPath(path, p);
                }
                Paint ember = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int i = 0; i < 34; i++) {
                    float yy = h - ((t * 0.05f + i * 53) % (h * 1.1f));
                    float xx = (i * 197 % (int) w) + (float) Math.sin(t / 700f + i) * 18;
                    ember.setColor(withAlpha(primary, 40 + (i % 4) * 22));
                    c.drawCircle(xx, yy, 1.6f + (i % 3), ember);
                }
                break;
            }
            case 5: { // 樱花夜：软云光团 + 花瓣飘落 + 小星星
                drawGlow(c, w * 0.22f, h * 0.20f, w * 0.42f, primary, 34);
                drawGlow(c, w * 0.80f, h * 0.34f, w * 0.36f, secondary, 28);
                drawGlow(c, w * 0.55f, h * 0.92f, w * 0.50f, hot, 16);
                Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int i = 0; i < 40; i++) {
                    float x = (i * 271 % 997) / 997f * w;
                    float y = (i * 419 % 991) / 991f * h * 0.75f;
                    float tw = 0.4f + 0.6f * (float) Math.abs(Math.sin(t / 1600f + i));
                    star.setColor(withAlpha(0xFFFFFFFF, (int) (70 * tw)));
                    c.drawCircle(x, y, 0.9f + (i % 3) * 0.6f, star);
                }
                Paint petal = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int i = 0; i < 30; i++) {
                    float px = (i * 173 % 941) / 941f * w + (float) Math.sin(t / 2600f + i * 1.3) * 28;
                    float py = (t * (0.028f + (i % 4) * 0.006f) + i * 121) % (h + 120) - 60;
                    float sz = 4.2f + (i % 5) * 1.7f;
                    float rot = (t / 14f + i * 41) % 360f;
                    int al = 70 + (i % 4) * 30;
                    petal.setColor(withAlpha(i % 3 == 0 ? secondary : primary, al));
                    c.save();
                    c.translate(px, py);
                    c.rotate(rot);
                    c.drawOval(new RectF(-sz, -sz * 0.52f, sz, sz * 0.52f), petal);
                    c.restore();
                }
                break;
            }
            case 6: { // 晨光：三团暖光 + 缓缓上升的光尘，没有扫描线和网格
                drawGlow(c, w * 0.18f, h * 0.16f, w * 0.46f, primary, 40);
                drawGlow(c, w * 0.84f, h * 0.26f, w * 0.38f, secondary, 30);
                drawGlow(c, w * 0.50f, h * 0.94f, w * 0.55f, hot, 20);
                Paint dust = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int i = 0; i < 34; i++) {
                    float dx = (i * 233 % 953) / 953f * w;
                    float dy = h - ((t * (0.010f + (i % 5) * 0.004f) + i * 97) % (h + 80));
                    float tw = 0.45f + 0.55f * (float) Math.abs(Math.sin(t / 2100f + i * 0.7));
                    dust.setColor(withAlpha(i % 3 == 0 ? secondary : hot, (int) (58 * tw)));
                    c.drawCircle(dx, dy, 1.1f + (i % 4) * 0.7f, dust);
                }
                break;
            }
            case 7: { // 深海：上浮气泡 + 水面折光 + 远处鲸影的冷光
                drawGlow(c, w * 0.50f, h * 0.04f, w * 0.64f, hot, 30);
                drawGlow(c, w * 0.14f, h * 0.70f, w * 0.36f, primary, 26);
                drawGlow(c, w * 0.88f, h * 0.82f, w * 0.30f, secondary, 22);
                Paint bubble = new Paint(Paint.ANTI_ALIAS_FLAG);
                bubble.setStyle(Paint.Style.STROKE);
                bubble.setStrokeWidth(1f);
                for (int i = 0; i < 26; i++) {
                    float bx = (i * 211 % 953) / 953f * w + (float) Math.sin(t / 1900f + i * 0.9) * 16;
                    float by = h + 30 - ((t * (0.030f + (i % 5) * 0.010f) + i * 113) % (h + 90));
                    bubble.setColor(withAlpha(0xFFFFFFFF, 44 + (i % 3) * 22));
                    c.drawCircle(bx, by, 2.0f + (i % 4) * 1.9f, bubble);
                }
                Paint wave = new Paint(Paint.ANTI_ALIAS_FLAG);
                wave.setStyle(Paint.Style.STROKE);
                for (int k = 0; k < 3; k++) {
                    wave.setStrokeWidth(6 - k * 1.6f);
                    wave.setColor(withAlpha(hot, 30 - k * 8));
                    Path up = new Path();
                    float y0 = h * (0.09f + k * 0.05f);
                    up.moveTo(-20, y0);
                    for (float x = 0; x <= w + 20; x += 20f) {
                        up.lineTo(x, y0 + (float) Math.sin(x / 150f + phase * 6.3f + k * 1.4f) * 12);
                    }
                    c.drawPath(up, wave);
                }
                drawParticles(c, w, h, t, primary, 24);
                break;
            }
            default: { // 故障扫描
                Paint g = new Paint();
                for (int i = 0; i < 4; i++) {
                    float yy = ((t * 0.09f + i * h / 4f) % h);
                    g.setColor(withAlpha(primary, 16));
                    c.drawRect(0, yy, w, yy + 3, g);
                }
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.1f);
                p.setColor(withAlpha(secondary, 34));
                for (int i = 0; i < 12; i++) {
                    float y = h * 0.55f + i * i * 3.4f;
                    c.drawLine(0, y, w, y, p);
                }
                for (int i = 0; i <= 14; i++) {
                    float x = w * 0.5f + (i - 7) * (w * 0.09f);
                    c.drawLine(w * 0.5f + (i - 7) * 26, h, x, h * 0.56f, p);
                }
                drawParticles(c, w, h, t, secondary, 22);
                break;
            }
        }
    }

    private void drawHorizonGrid(Canvas c, float w, float h, int rows, int color, int alpha) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setColor(withAlpha(color, alpha));
        float horizon = h * 0.74f;
        for (int i = 0; i < rows; i++) {
            float k = (i + 1f) / rows;
            float y = horizon + (h - horizon) * k * k;
            c.drawLine(0, y, w, y, p);
        }
        for (int i = -9; i <= 9; i++) {
            c.drawLine(w * 0.5f + i * w * 0.055f, horizon, w * 0.5f + i * w * 0.24f, h, p);
        }
    }

    private void drawParticles(Canvas c, float w, float h, long t, int color, int count) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < count; i++) {
            float x = (i * 173 % 997) / 997f * w + (float) Math.sin(t / 2400f + i) * 10;
            float y = (i * 311 % 991) / 991f * h;
            int a = 26 + (i % 5) * 16;
            p.setColor(withAlpha(color, a));
            c.drawCircle(x, y, 0.9f + (i % 3) * 0.7f, p);
        }
    }

    public static Path hexPath(float cx, float cy, float r) {
        Path path = new Path();
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 180 * (60 * i - 30);
            float x = cx + (float) Math.cos(a) * r;
            float y = cy + (float) Math.sin(a) * r;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static Path cutCornerRect(float l, float t, float r, float b, float cut) {
        Path p = new Path();
        p.moveTo(l + cut, t);
        p.lineTo(r - cut, t);
        p.lineTo(r, t + cut);
        p.lineTo(r, b - cut);
        p.lineTo(r - cut, b);
        p.lineTo(l + cut, b);
        p.lineTo(l, b - cut);
        p.lineTo(l, t + cut);
        p.close();
        return p;
    }

    /** 面板底：深色渐变 + 切角 + 霓虹描边；圆角皮肤换成软圆角 + 双层奶白描边 */
    public void drawPanel(Canvas c, RectF r, float cut, boolean strong) {
        if (round) {
            drawSoftPanel(c, r, cut, strong);
            return;
        }
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                strong ? 0xE8121E2A : panel, deepFill, Shader.TileMode.CLAMP));
        c.drawPath(cutCornerRect(r.left, r.top, r.right, r.bottom, cut), fill);

        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(strong ? 2f : 1.2f);
        edge.setColor(withAlpha(panelEdge, 200));
        c.drawPath(cutCornerRect(r.left, r.top, r.right, r.bottom, cut), edge);

        // 左上角霓虹角标
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(3f);
        glow.setColor(withAlpha(primary, 190));
        Path corner = new Path();
        corner.moveTo(r.left + cut * 0.4f, r.top + 1.5f);
        corner.lineTo(r.left + cut * 2.4f, r.top + 1.5f);
        c.drawPath(corner, glow);
        Path corner2 = new Path();
        corner2.moveTo(r.right - 1.5f, r.bottom - cut * 0.4f);
        corner2.lineTo(r.right - 1.5f, r.bottom - cut * 2.4f);
        c.drawPath(corner2, glow);
    }

    /** 圆角软面板：奶白半透底 + 樱粉描边 + 上沿高光，没有任何切角和霓虹 */
    private void drawSoftPanel(Canvas c, RectF r, float cut, boolean strong) {
        float rad = Math.max(8f, cut * 1.15f);
        Path body = new Path();
        body.addRoundRect(r, rad, rad, Path.Direction.CW);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                strong ? withAlpha(0xFFFFFFFF, 30) : panel,
                strong ? deepFill : withAlpha(deepFill, 210), Shader.TileMode.CLAMP));
        c.drawPath(body, fill);

        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(strong ? 1.8f : 1.2f);
        edge.setColor(withAlpha(panelEdge, strong ? 210 : 130));
        c.drawPath(body, edge);

        Paint hi = new Paint(Paint.ANTI_ALIAS_FLAG);
        hi.setStyle(Paint.Style.STROKE);
        hi.setStrokeWidth(2.4f);
        hi.setStrokeCap(Paint.Cap.ROUND);
        hi.setColor(withAlpha(0xFFFFFFFF, strong ? 60 : 34));
        c.drawLine(r.left + rad, r.top + 2.2f, r.right - rad, r.top + 2.2f, hi);

        // 左上角一颗小圆点，替代霓虹直角括号
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(withAlpha(primary, 190));
        c.drawCircle(r.left + rad * 0.85f, r.top + rad * 0.85f, 2.4f, dot);
        dot.setColor(withAlpha(secondary, 120));
        c.drawCircle(r.left + rad * 1.6f, r.top + rad * 0.85f, 1.7f, dot);
    }

    /** 顶部光带（横幅条幅）：圆角皮肤画成胶囊形，不带斜切 */
    public void drawRibbon(Canvas c, float cx, float cy, float w, float h) {
        if (round) {
            RectF r = new RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
            float rad = h / 2;
            Path path = new Path();
            path.addRoundRect(r, rad, rad, Path.Direction.CW);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(cx - w / 2, cy, cx + w / 2, cy,
                    withAlpha(primary, 110), withAlpha(secondary, 60), Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(1.2f);
            glow.setColor(withAlpha(0xFFFFFFFF, 90));
            c.drawPath(path, glow);
            return;
        }
        Path path = new Path();
        float skew = h * 0.55f;
        path.moveTo(cx - w / 2 + skew, cy - h / 2);
        path.lineTo(cx + w / 2 + skew, cy - h / 2);
        path.lineTo(cx + w / 2, cy + h / 2);
        path.lineTo(cx - w / 2, cy + h / 2);
        path.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(cx - w / 2, cy, cx + w / 2, cy,
                withAlpha(primary, 84), withAlpha(secondary, 20), Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(1.4f);
        glow.setColor(withAlpha(primary, 150));
        c.drawPath(path, glow);
    }

    /** 环形电量表 */
    public void drawRing(Canvas c, float cx, float cy, float radius, float progress, int color, float strokeW) {
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setStyle(Paint.Style.STROKE);
        bg.setStrokeWidth(strokeW);
        bg.setColor(0x33FFFFFF);
        c.drawCircle(cx, cy, radius, bg);
        Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        fg.setStyle(Paint.Style.STROKE);
        fg.setStrokeWidth(strokeW);
        fg.setStrokeCap(Paint.Cap.ROUND);
        fg.setColor(color);
        c.drawArc(new RectF(cx - radius, cy - radius, cx + radius, cy + radius), -90, 360 * progress, false, fg);
    }

    /** 径向光晕 */
    public void drawGlow(Canvas c, float cx, float cy, float radius, int color, int alpha) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(cx, cy, radius,
                withAlpha(color, alpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius, p);
    }
}
