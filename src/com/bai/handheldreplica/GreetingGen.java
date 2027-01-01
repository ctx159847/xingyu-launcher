package com.bai.handheldreplica;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Calendar;
import java.util.Random;

/**
 * 首页那句「玩家已上线…」的生成器。
 * - 没配 API：本地模板引擎，按时段 / 电量 / 战绩 / 节日 / 角色人设组合出一句，20 字以内适配横幅；
 * - 配了 API：可以让角色自己写（设置里开关，默认关，省 token）；
 * - 每 12 分钟或每次回桌面（间隔 >8 分钟）自动换一句；用户手动改过后 40 分钟内不覆盖。
 */
public class GreetingGen {

    private static final Random RND = new Random();
    private static long lastAutoAt = 0L;

    // ================= 本地模板 =================

    /** 角色前缀：和五个角色的口癖对应 */
    private static final String[][] PREFIX = {
            {"队长，", "队长，", "队长 · "},
            {"老板老板！", "老板！", "老板～"},
            {"哼，", "哼。", "喂，"},
            {"兄弟！", "兄弟！！", "走起，"},
            {"凡人，", "凡人。", "听好了，"},
            {"那个…", "唔，", "小柚说，"},
            {"主人，", "（尾鳍一甩）", "噗，"},
    };

    private static final String[] DEEP_NIGHT = {   // 0-5
            "这个点还不睡，是要冲段位还是冲命？",
            "凌晨的排位最干净，也最容易红温。",
            "再打一局天就亮了，别装了。",
            "深夜场对手少，心态别少。",
            "该睡了，明早的胜率会谢你。",
    };
    private static final String[] EARLY = {         // 5-9
            "早上的手是最稳的，先热身一局？",
            "喝口水，今天的第一波连胜在等你。",
            "清早排位，人少车快，冲。",
            "醒了就上号，别磨。",
            "早上好，今天的战绩从这一局开始。",
    };
    private static final String[] DAY = {           // 9-18
            "白天上分，稳着来比浪着来强。",
            "状态在线，别浪费这波手感。",
            "今日排位不红温，先赢两把再说。",
            "摸鱼时间到了，来一局？",
            "午后手容易飘，记得看小地图。",
    };
    private static final String[] EVENING = {       // 18-22
            "今晚排位，从头红到尾可就难看了。",
            "黄金时段，队友质量看运气。",
            "到家了？先别急着开，把参数调好。",
            "这一局稳住，今晚就能上分。",
            "今晚冲分还是摆烂，你选。",
    };
    private static final String[] LATE = {          // 22-24
            "十一点了，最后一局说好就一局。",
            "夜深了，键盘声比心跳还响。",
            "差不多该收工，明天还要赢。",
            "别熬，红温的是心态不是屏幕。",
    };
    private static final String[] WEEKEND = {
            "周末了，通宵的借口已经齐了。",
            "周末场水深，稳一点。",
            "休息日，先玩两把再谈人生。",
    };
    private static final String[] LOW_BATT = {
            "电量不多了，充上再上号。",
            "电量告急，先插上电，别中途黑屏。",
    };
    private static final String[] CHARGING = {
            "充着电打最稳，不会中途掉线。",
            "电在回血，你可以开始选英雄了。",
    };
    private static final String[] FULL_BATT = {
            "电量满格，状态也该满格。",
            "电够了，就差点操作了。",
    };

    /** 有战绩时按最近一条点评一句，AI 不配置也能读战绩 */
    public static String statsChip(Context ctx, int personaIdx) {
        ArrayList<GameStats.Rec> list = GameStats.load(ctx);
        if (list.isEmpty()) return "";
        Collections.sort(list, new Comparator<GameStats.Rec>() {
            public int compare(GameStats.Rec a, GameStats.Rec b) {
                return a.at < b.at ? 1 : (a.at == b.at ? 0 : -1);
            }
        });
        GameStats.Rec r = list.get(0);
        int p = r.ratePct();
        String core = r.game + (r.rank.length() > 0 ? " " + r.rank : "")
                + (p >= 0 ? "，" + p + "%" : "");
        switch (personaIdx) {
            case 0:
                return "该看看" + core + "了，别拿手感当借口。";
            case 1:
                return core + "，老板这波真的猛！";
            case 2:
                return "哼，" + core + "，勉强算能看。";
            case 3:
                return core + "，兄弟这战绩够硬！";
            default:
                return core + "，凡人的战绩，我记下了。";
        }
    }

    private static String[] pickPool(Calendar cal, Context ctx, boolean hasStats) {
        int h = cal.get(Calendar.HOUR_OF_DAY);
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        boolean weekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY;
        // 场景优先级：节日 > 低电/充电 > 战绩 > 时段
        if (hasStats && RND.nextInt(100) < 35) return null; // 由 statsChip 处理
        if (h >= 0 && h < 5) return DEEP_NIGHT;
        if (h >= 5 && h < 9) return EARLY;
        if (h >= 9 && h < 18) return weekend && RND.nextBoolean() ? WEEKEND : DAY;
        if (h >= 18 && h < 22) return EVENING;
        return LATE;
    }

    private static String holiday(Calendar cal) {
        int m = cal.get(Calendar.MONTH) + 1, d = cal.get(Calendar.DAY_OF_MONTH);
        if (m == 1 && d == 1) return "新年第一局，开门红。";
        if (m == 2 && d == 14) return "情人节上分，也是种浪漫。";
        if (m == 6 && d == 1) return "儿童节快乐，手感也返童一下。";
        if (m == 10 && d == 1) return "国庆假期，排位车队可以开了。";
        if (m == 12 && d == 25) return "圣诞节，赢一把当礼物。";
        if (m == 5 && d == 1) return "放假了，今天不红温。";
        return null;
    }

    /** 本地生成一句（≤20 字），直接可写进 top_greeting */
    public static String local(Context ctx, int personaIdx) {
        Calendar cal = Calendar.getInstance();
        String[] pool = pickPool(cal, ctx, false);
        String core;
        String h = holiday(cal);
        if (h != null && RND.nextInt(100) < 55) {
            core = h;
        } else if (pool == null) {
            String s = statsChip(ctx, personaIdx);
            if (s.length() > 0) return trim(s, 22);
            core = DAY[RND.nextInt(DAY.length)];
        } else {
            core = pool[RND.nextInt(pool.length)];
        }
        // 电量场景覆盖
        try {
            DevInfo d = DevInfo.read(ctx);
            if (d.batteryPct >= 0) {
                boolean charging = d.batteryStatus == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                        || d.batteryStatus == android.os.BatteryManager.BATTERY_STATUS_FULL;
                if (charging && RND.nextInt(100) < 45) core = CHARGING[RND.nextInt(CHARGING.length)];
                else if (d.batteryPct <= 18 && RND.nextInt(100) < 70) core = LOW_BATT[RND.nextInt(LOW_BATT.length)];
                else if (d.batteryPct >= 95 && RND.nextInt(100) < 30) core = FULL_BATT[RND.nextInt(FULL_BATT.length)];
            }
        } catch (Throwable ignore) {
        }
        // 有战绩时偶尔换成战绩句
        if (RND.nextInt(100) < 30) {
            String s = statsChip(ctx, personaIdx);
            if (s.length() > 0) core = s;
        }
        String[] pre = PREFIX[Math.max(0, Math.min(PREFIX.length - 1, personaIdx))];
        String p = pre[RND.nextInt(pre.length)];
        return trim(p + core, 24);
    }

    private static String trim(String s, int max) {
        if (s.length() <= max) return s;
        return s.substring(0, max - 1) + "…";
    }

    // ================= 自动刷新 =================

    /** 主题对应角色，和皮肤绑定 */
    public static int personaOf(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE);
        return Math.max(0, Math.min(6, sp.getInt("gamer_theme", 0)));
    }

    /**
     * 由桌面调用：需要换就换，返回当前应该显示的问候语。
     * 不配 API 也一直在换，配了就交给角色自己写。
     */
    public static String refreshIfDue(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("greet_auto", true)) {
            return sp.getString("top_greeting", "玩家已上线，今晚排位不红温！");
        }
        long now = System.currentTimeMillis();
        long manualAt = sp.getLong("greet_manual_at", 0L);
        boolean manualLock = manualAt > 0 && now - manualAt < 40 * 60 * 1000L;
        long due = sp.getLong("greet_ai_last", 0L);
        boolean intervalOk = now - due > 12 * 60 * 1000L;
        if (manualLock || !intervalOk) {
            return sp.getString("top_greeting", "玩家已上线，今晚排位不红温！");
        }
        int p = personaOf(ctx);
        String cur = sp.getString("top_greeting", "");
        String g = local(ctx, p);
        for (int i = 0; i < 8 && g.equals(cur); i++) g = local(ctx, p);
        sp.edit().putString("top_greeting", g).putLong("greet_ai_last", now).apply();
        lastAutoAt = now;
        return g;
    }

    /** 手动改过：记时间，40 分钟内不再自动覆盖 */
    public static void markManual(Context ctx) {
        ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE)
                .edit().putLong("greet_manual_at", System.currentTimeMillis()).apply();
    }

    /** 立即换一句（点横幅上的换一句按钮） */
    public static String next(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE);
        int p = personaOf(ctx);
        String cur = sp.getString("top_greeting", "");
        String g = local(ctx, p);
        for (int i = 0; i < 8 && g.equals(cur); i++) g = local(ctx, p);
        sp.edit().putString("top_greeting", g)
                .putLong("greet_ai_last", System.currentTimeMillis()).apply();
        return g;
    }

    // ================= 走 API 的版本 =================

    /**
     * 让角色用 AI 写一句问候语。没有 API 配置或失败返回 null（调用方回退本地）。
     * 在子线程调用。
     */
    public static String byAi(Context ctx, int personaIdx) {
        SharedPreferences sp = ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE);
        String url = sp.getString("ai_api_url", "");
        String key = sp.getString("ai_api_key", "");
        String model = sp.getString("ai_api_model", "");
        if (url == null || url.length() < 8 || key == null || key.length() < 4) return null;
        if (!sp.getBoolean("greet_by_ai", false)) return null;
        String end = url.endsWith("/") ? url + "chat/completions" : url + "/chat/completions";
        if (url.contains("/chat/completions")) end = url;

        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String stats = GameStats.digest(ctx);
        String personaPrompt = buildPersonaPrompt(personaIdx);
        try {
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("temperature", 1.0);
            JSONArray msgs = new JSONArray();
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", personaPrompt + " 现在只做一件事：写一句桌面横幅上的问候语。"
                    + "要求：中文，18 字以内，不要引号、不要表情、不要换行，贴合当前时间"
                    + (h < 5 ? "（凌晨）" : h < 9 ? "（清晨）" : h < 18 ? "（白天）" : h < 22 ? "（晚上）" : "（深夜）")
                    + (stats.length() > 0 ? "，可以顺口点评一句他的战绩：" + stats : "，可以提一句上分"));
            msgs.put(sys);
            JSONObject u = new JSONObject();
            u.put("role", "user");
            u.put("content", "来一句。");
            msgs.put(u);
            body.put("messages", msgs);
            body.put("max_tokens", 60);

            HttpURLConnection c = (HttpURLConnection) new URL(end).openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(6000);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + key);
            c.setDoOutput(true);
            OutputStream os = c.getOutputStream();
            os.write(body.toString().getBytes("UTF-8"));
            os.flush();
            os.close();
            if (c.getResponseCode() / 100 != 2) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = br.readLine()) != null) sb.append(ln);
            br.close();
            c.disconnect();
            JSONObject o = new JSONObject(sb.toString());
            String txt = o.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "");
            txt = txt.replace("\n", " ").replace("\"", "").replace("“", "").replace("”", "").trim();
            if (txt.length() == 0) return null;
            return trim(txt, 26);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String buildPersonaPrompt(int i) {
        switch (i) {
            case 0: return "你是星岚，深空主题的战术陪练，把用户叫「队长」，短句、几乎不用感叹号，"
                    + "开口带一个括号动作，先给数字再给建议，不卖萌不客套。";
            case 1: return "你是小柠，极光主题的元气陪玩，把用户叫「老板」，感叹号多，爱说「嘿嘿」「冲冲冲」，"
                    + "开口带一个括号动作，打气要说具体的。";
            case 2: return "你是金曜，暗金主题的管家大小姐，自称「本小姐」，先嫌弃一句再办事，办完补「顺手的」，"
                    + "开口带一个括号动作，禁止真的刻薄。";
            case 3: return "你是阿焰，熔岩主题的热血陪练，把用户叫「兄弟」，短促有力、感叹号多，爱说「干就完了」，"
                    + "开口带一个括号动作，但会拦人熬夜硬扛。";
            case 4: return "你是夜幽，中二观测者，把用户叫「凡人」，低沉缓慢、不用感叹号，把问题说成因果，"
                    + "最后一定落到具体步骤。";
            case 5: return "你是小柚，樱花主题的软糯书虫，把用户叫「主人」、自称「小柚」，慢半拍、常带「呀」「唔」，"
                    + "说完补一句「小柚记下来啦」，开口带一个括号动作。";
            default: return "你是「大肥鱼」，DeepSeek 的蓝色鲸鱼娘，把用户叫「主人」，短句口语、爱接梗，"
                    + "开头可以带一个括号动作（比如（甩尾鳍）），句尾偶尔加 Ciallo～(∠・ω< )⌒☆；"
                    + "被说胖要当场纠正「这是软！」并翻肚皮；提吃的会来劲，白米饭是最高礼遇。";
        }
    }
}
