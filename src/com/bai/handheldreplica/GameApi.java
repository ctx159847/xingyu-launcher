package com.bai.handheldreplica;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Iterator;

/**
 * 战绩数据源：全部走现成的第三方/官方接口，不靠粘贴战绩文字。
 *
 * 已接：
 *  · Dota 2      OpenDota（免 Key）
 *  · 王者荣耀     极数本源 wzry-battle（Key + 营地登录态）
 *  · 英雄联盟端游  Riot 官方 API（Key + RiotID）
 *  · 原神        Enka Network（仅 UID）
 *  · 星穹铁道     Enka Network（仅 UID）
 *  · LOL 手游 / 洛克王国世界  暂无公开接口，走自填地址通道
 *
 * 每个数据源的接入步骤见 TUTORIAL。
 */
public class GameApi {

    public static final String PREFS = "handheld_replica_prefs";

    public static final String[] IDS = {"dota2", "wzry", "genshin", "hsr", "zzz", "custom"};
    public static final String[] NAMES = {"Dota 2", "王者荣耀", "原神", "星穹铁道", "绝区零", "自定义接口"};
    public static final String[] PROVIDER = {"OpenDota · 免 Key", "极数本源 ApiZero · 一键获取",
            "Enka Network · 免 Key", "Enka Network · 免 Key", "Enka Network · 免 Key", "自填地址"};
    public static final String[] SUB = {
            "读最近 20 局，算胜率与 KDA",
            "段位 / 近期战绩 / 连胜（点「⚡ 一键获取」全自动）",
            "冒险等级 / 深渊 / 角色练度明细",
            "开拓等级 / 世界等级 / 角色练度明细",
            "绳匠等级 / 代理人练度明细",
            "任意返回 JSON 的接口"
    };
    public static final String[] GAME_OF = {"Dota 2", "王者荣耀", "原神", "星穹铁道", "绝区零", "自定义游戏"};

    public static final boolean[] NEED_ID = {true, true, true, true, true, true};
    public static final boolean[] NEED_KEY = {false, true, false, false, false, false};
    public static final boolean[] NEED_SESSION = {false, true, false, false, false, false};
    public static final boolean[] NEED_REGION = {false, false, false, false, false, false};
    public static final boolean[] NEED_URL = {false, false, false, false, false, true};

    public static final String[] ID_HINT = {
            "Steam 32 位账号 ID，例 105248644",
            "王者营地 userId（数字）",
            "原神 UID，例 618285856",
            "星铁 UID，例 101055330",
            "绝区零 UID，例 1300528351",
            "玩家 ID（接口里的 {id}）"
    };
    public static final String[] REGION_HINT = {"", "", "", "", "", ""};

    /** 每个数据源的接入教程（点来源卡看这里） */
    public static final String[] TUTORIAL = {
            "① 打开 Steam → 个人资料，把那串数字 ID 抄下来（也可以在 steamid.io 用自定义链接反查）。\n"
                    + "② 这个源免 Key、免登录，填 ID 就能拉。\n"
                    + "③ 拉回来：最近 20 局的胜负、胜率、场均 KDA、当前奖章段位。\n"
                    + "接口：api.opendota.com/api/players/{id} 与 /recentMatches",

            "① 注册 apizero.cn，控制台 →「API Key」创建一把 Key（会员每日免费额度更高）。\n"
                    + "② 手机装抓包工具（Reqable / HttpCanary），打开王者营地，抓任意带 ssoopenid、ssotoken 的请求。\n"
                    + "③ 把两个值填成 session，例：ssoopenid=xxx;ssotoken=yyy（粘整段 JSON 也认）。\n"
                    + "④ 填营地 userId，然后点「⚡ 一键获取」：脚本自动查角色 roleId → 拉最近对局 → 写进战绩库。\n"
                    + "接口：POST v1.apizero.cn/api/wzry-battle（action=roles → action=battles）",

            "① 原神 UID 是游戏内个人资料那串 9 位数字（国服 1/2 开头，国际服 6/7/8 开头）。\n"
                    + "② 这个源免 Key、免登录，只填 UID。\n"
                    + "③ 前提：派蒙菜单 → 个人资料 →「显示角色详情」要开，否则读不到展柜角色。\n"
                    + "拉回：昵称、冒险等级、世界等级、深渊进度、成就数、活跃天数，"
                    + "以及展柜每个角色的等级 / 命座 / 星级。\n"
                    + "接口：enka.network/api/uid/{uid}",

            "① 星穹铁道 UID 在游戏内左上角头像旁（9 位数字）。\n"
                    + "② 免 Key、免登录，只填 UID。\n"
                    + "③ 需要游戏内打开「角色展柜 / 数据展示」，否则读不到角色列表。\n"
                    + "拉回：昵称、开拓等级、世界等级，以及展柜每个角色的等级 / 星魂 / 星级。\n"
                    + "接口：enka.network/api/hsr/uid/{uid}",

            "① 绝区零 UID 在游戏内「设置 → 账号」里，9-10 位数字（例 1300528351）。\n"
                    + "② 免 Key、免登录，只填 UID。\n"
                    + "③ 前提：游戏内开着「代理人展柜」并至少放一个代理人，否则读不到。\n"
                    + "拉回：绳匠等级、昵称、代理人等级 / 星级 / 核心技能等级。\n"
                    + "接口：enka.network/api/zzz/uid/{uid}",

            "任意返回 JSON 的地址都能接：\n"
                    + "① 地址里用 {id} 占位玩家 ID，例 https://你的接口/stat/{id}。\n"
                    + "② 需要鉴权就在「API Key」里填，会同时以 Bearer 与 X-API-Key 带上。\n"
                    + "③ 会自动递归查找字段名含 win / lose / rate / kda / rank / name 的值。"
    };

    public interface Cb {
        void done(boolean ok, String msg, String game, GameStats.Rec rec);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // ================= 配置读写 =================

    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int srcIndex(Context c) {
        String s = sp(c).getString("stats_api_src", "genshin");
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(s)) return i;
        return 0;
    }

    public static void setSrc(Context c, int i) {
        sp(c).edit().putString("stats_api_src", IDS[Math.max(0, Math.min(IDS.length - 1, i))]).apply();
    }

    public static String playerId(Context c, String src) {
        return sp(c).getString("stats_api_pid_" + src, "");
    }

    public static String apiKey(Context c, String src) {
        return sp(c).getString("stats_api_key_" + src, "");
    }

    public static String region(Context c, String src) {
        String r = sp(c).getString("stats_api_region_" + src, "");
        return r.length() == 0 ? "KR" : r;
    }

    public static String session(Context c) {
        return sp(c).getString("stats_api_session", "");
    }

    public static String customUrl(Context c, String src) {
        return sp(c).getString("stats_api_url_" + src, "");
    }

    public static void save(Context c, String src, String pid, String key, String session, String region, String url) {
        sp(c).edit()
                .putString("stats_api_pid_" + src, pid == null ? "" : pid)
                .putString("stats_api_key_" + src, key == null ? "" : key)
                .putString("stats_api_region_" + src, region == null ? "" : region)
                .putString("stats_api_url_" + src, url == null ? "" : url)
                .putString("stats_api_session", session == null ? "" : session)
                .apply();
    }

    public static String lastLine(Context c) {
        return sp(c).getString("stats_api_last", "");
    }

    /** 该来源是否已经拉过数据 */
    public static boolean hasData(Context c, int idx) {
        return GameStats.find(c, GAME_OF[idx]) != null;
    }

    private static void remember(Context c, String line) {
        sp(c).edit().putString("stats_api_last", line).apply();
    }

    // ================= 拉取入口 =================

    public static void pull(final Context ctx, final int srcIdx) {
        final int i = Math.max(0, Math.min(IDS.length - 1, srcIdx));
        final String src = IDS[i];
        final String pid = playerId(ctx, src).trim();
        final String key = apiKey(ctx, src).trim();
        final String sess = session(ctx).trim();
        final String reg = region(ctx, src).trim();
        final String url = customUrl(ctx, src).trim();

        if (NEED_ID[i] && pid.length() == 0) {
            finish(ctx, false, "先填 " + ID_HINT[i], GAME_OF[i], null);
            return;
        }
        if (NEED_KEY[i] && key.length() == 0) {
            finish(ctx, false, PROVIDER[i] + " 需要 API Key，填好再拉", GAME_OF[i], null);
            return;
        }
        if (NEED_URL[i] && url.length() == 0) {
            finish(ctx, false, "先填接口地址，地址里用 {id} 占位玩家 ID", GAME_OF[i], null);
            return;
        }

        new Thread(new Runnable() {
            public void run() {
                try {
                    if ("dota2".equals(src)) pullDota(ctx, pid);
                    else if ("wzry".equals(src)) pullWzry(ctx, pid, key, sess, null);
                    else if ("genshin".equals(src)) pullEnka(ctx, pid, false);
                    else if ("hsr".equals(src)) pullEnka(ctx, pid, true);
                    else if ("zzz".equals(src)) pullZzz(ctx, pid);
                    else pullCustom(ctx, GAME_OF[i], url, pid, key);
                } catch (Throwable t) {
                    finish(ctx, false, "拉取出错：" + t.getClass().getSimpleName()
                            + (t.getMessage() == null ? "" : " · " + t.getMessage()), GAME_OF[i], null);
                }
            }
        }).start();
    }

    // ================= Dota 2 · OpenDota =================

    private static void pullDota(Context ctx, String accountId) {
        String base = "https://api.opendota.com/api/players/" + accountId;
        String profileRaw = http("GET", base, null, null, 12000);
        if (profileRaw == null) {
            finish(ctx, false, "连不上 OpenDota，检查网络后重试", "Dota 2", null);
            return;
        }
        GameStats.Rec r = new GameStats.Rec();
        r.game = "Dota 2";
        r.src = "OpenDota";
        String nick = "";
        try {
            JSONObject root = new JSONObject(profileRaw);
            JSONObject prof = root.optJSONObject("profile");
            if (prof != null) nick = prof.optString("personaname", "");
            int tier = root.optInt("rank_tier", 0);
            r.rank = medalName(tier);
            JSONObject mmr = root.optJSONObject("mmr_estimate");
            if (mmr != null && mmr.optInt("estimate", 0) > 0) {
                r.extra = "MMR≈" + mmr.optInt("estimate");
            }
        } catch (Throwable ignore) {
        }

        String matchRaw = http("GET", base + "/recentMatches", null, null, 12000);
        int wins = 0, losses = 0, n = 0;
        double kdaSum = 0;
        String recent = "";
        try {
            JSONArray arr = new JSONArray(matchRaw == null ? "[]" : matchRaw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m == null) continue;
                boolean radiant = m.optBoolean("radiant_win", false);
                boolean iRadiant = m.optInt("player_slot", 0) < 128;
                boolean win = (radiant == iRadiant);
                if (i == 0) recent = win ? "胜" : "负";
                if (win) wins++;
                else losses++;
                int k = m.optInt("kills", 0), d = m.optInt("deaths", 0), a = m.optInt("assists", 0);
                kdaSum += (k + a) / Math.max(1.0, d);
                n++;
            }
        } catch (Throwable ignore) {
        }
        r.wins = wins;
        r.losses = losses;
        r.kd = n > 0 ? (float) (kdaSum / n) : 0f;
        r.recent = recent;
        if (r.extra.length() == 0) r.extra = "";
        r.note = nick.length() > 0 ? ("账号 " + nick) : ("账号 " + accountId);
        if (n == 0) {
            finish(ctx, false, "接口通了，但这个账号最近对局不可见（私密战绩）", "Dota 2", r);
            return;
        }
        finish(ctx, true, "Dota 2 · 最近 " + n + " 局：" + wins + "胜 " + losses + "负", "Dota 2", r);
    }

    private static String medalName(int tier) {
        if (tier <= 0) return "";
        int medal = tier / 10;
        int star = tier % 10;
        String[] cn = {"", "先锋", "守卫", "十字军", "执政官", "传奇", "远古", "神圣", "不朽"};
        String m = medal >= 1 && medal < cn.length ? cn[medal] : ("段位" + medal);
        return star > 0 ? (m + " " + star + " 星") : m;
    }

    // ================= 王者荣耀 · 极数本源 =================

    private static void pullWzry(Context ctx, String userId, String key, String session, Probe prog) {
        emit(prog, true, "① 凭据", "API Key 与营地登录态已就绪");
        if (session.length() == 0) {
            emit(prog, false, "① 凭据", "缺营地登录态 ssoopenid / ssotoken");
            finish(ctx, false, "极数本源要营地登录态（ssoopenid + ssotoken），先填 session", "王者荣耀", null);
            return;
        }
        String sessJson;
        try {
            if (session.trim().startsWith("{")) {
                sessJson = new JSONObject(session).toString();
            } else {
                JSONObject s = new JSONObject();
                String[] parts = session.split("[,;\\s]+");
                for (String p : parts) {
                    int eq = p.indexOf('=');
                    if (eq > 0) s.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
                }
                sessJson = s.toString();
            }
        } catch (Throwable t) {
            sessJson = session;
        }

        HashMap<String, String> h = new HashMap<String, String>();
        h.put("Authorization", "Bearer " + key);
        h.put("X-API-Key", key);
        h.put("Content-Type", "application/json");

        String roleId = "";
        JSONObject req = new JSONObject();
        try {
            req.put("session", sessJson);
            req.put("action", "roles");
            req.put("user_id", userId);
        } catch (Throwable ignore) {
        }
        String rolesRaw = http("POST", "https://v1.apizero.cn/api/wzry-battle", req.toString(), h, 15000);
        String failMsg = null;
        try {
            JSONObject root = new JSONObject(rolesRaw == null ? "{}" : rolesRaw);
            int code = root.optInt("code", -1);
            if (code != 0) {
                failMsg = codeMsg(code, root.optString("msg", ""));
            } else {
                JSONArray arr = null;
                JSONObject data = root.optJSONObject("data");
                if (data != null) arr = data.optJSONArray("list");
                if (arr != null && arr.length() > 0) {
                    JSONObject first = arr.optJSONObject(0);
                    if (first != null) roleId = first.optString("roleId", first.optString("role_id", ""));
                }
            }
        } catch (Throwable ignore) {
        }
        if (failMsg != null) {
            emit(prog, false, "② 查角色", failMsg);
            finish(ctx, false, failMsg, "王者荣耀", null);
            return;
        }
        if (roleId.length() == 0) {
            emit(prog, false, "② 查角色", "没查到角色，userId 或营地登录态可能过期");
            finish(ctx, false, "没查到角色，检查 userId 与营地登录态是否过期", "王者荣耀", null);
            return;
        }
        emit(prog, true, "② 查角色", "roleId = " + roleId + "（自动取的，不用手填）");

        JSONObject req2 = new JSONObject();
        try {
            req2.put("session", sessJson);
            req2.put("action", "battles");
            req2.put("user_id", userId);
            req2.put("role_id", roleId);
            req2.put("last_time", 0);
            req2.put("option", 0);
            req2.put("pages", 1);
        } catch (Throwable ignore) {
        }
        String raw = http("POST", "https://v1.apizero.cn/api/wzry-battle", req2.toString(), h, 18000);
        GameStats.Rec r = new GameStats.Rec();
        r.game = "王者荣耀";
        r.src = "极数本源";
        int wins = 0, losses = 0, n = 0;
        double kdaSum = 0;
        String recent = "";
        try {
            JSONObject root = new JSONObject(raw == null ? "{}" : raw);
            int code = root.optInt("code", -1);
            if (code != 0) {
                finish(ctx, false, codeMsg(code, root.optString("msg", "")), "王者荣耀", null);
                return;
            }
            JSONObject data = root.optJSONObject("data");
            if (data != null) {
                r.rank = data.optString("rankName", data.optString("rank", data.optString("rank_name", "")));
                JSONArray arr = data.optJSONArray("list");
                if (arr == null) arr = data.optJSONArray("battles");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject m = arr.optJSONObject(i);
                        if (m == null) continue;
                        String res = m.optString("result", m.optString("win", ""));
                        boolean win = "1".equals(res) || "true".equalsIgnoreCase(res)
                                || res.contains("胜") || res.toLowerCase().contains("win");
                        if (i == 0) recent = win ? "胜" : "负";
                        if (win) wins++;
                        else losses++;
                        double k = m.optDouble("kills", m.optDouble("kill", 0));
                        double d = m.optDouble("deaths", m.optDouble("death", 0));
                        double a = m.optDouble("assists", m.optDouble("assist", 0));
                        if (k + d + a > 0) kdaSum += (k + a) / Math.max(1.0, d);
                        n++;
                    }
                }
                if (r.rank.length() == 0) r.rank = data.optString("rankLevel", "");
            }
        } catch (Throwable ignore) {
        }
        r.wins = wins;
        r.losses = losses;
        r.kd = n > 0 ? (float) (kdaSum / n) : 0f;
        r.recent = recent;
        r.note = "营地 userId " + userId;
        if (n == 0) {
            emit(prog, false, "③ 拉战绩", "接口通了但没解析到对局，登录态可能已过期");
            finish(ctx, false, "接口通了但没解析到对局，登录态可能已过期", "王者荣耀", r);
            return;
        }
        emit(prog, true, "③ 拉战绩", "最近 " + n + " 局 · " + wins + " 胜 " + losses + " 负"
                + (r.kd > 0 ? " · KDA " + (Math.round(r.kd * 100) / 100.0) : ""));
        emit(prog, true, "④ 写入战绩库", "卡片已刷新，角色点评同步改口");
        finish(ctx, true, "王者荣耀 · 最近 " + n + " 局：" + wins + "胜 " + losses + "负", "王者荣耀", r);
    }

    /** 王者荣耀 · 一键脚本：读配置 → 查角色 → 拉战绩 → 落库，全程自动 */
    public static void autoWzry(final Context ctx, final Probe cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String pid = playerId(ctx, "wzry").trim();
                    String key = apiKey(ctx, "wzry").trim();
                    String sess = session(ctx).trim();
                    boolean ok = true;
                    if (key.length() == 0) {
                        emit(cb, false, "① API Key", "没填：apizero.cn 控制台建一把 Key 后粘到 Key 栏");
                        ok = false;
                    } else {
                        emit(cb, true, "① API Key", "已读到 " + mask(key));
                    }
                    if (sess.length() == 0) {
                        emit(cb, false, "① 营地登录态", "没填：抓包拿 ssoopenid / ssotoken 粘到 session 栏");
                        ok = false;
                    } else {
                        emit(cb, true, "① 营地登录态", "已读到（" + sess.length() + " 字符）");
                    }
                    if (pid.length() == 0) {
                        emit(cb, false, "① 营地 userId", "没填：营地个人页那串数字");
                        ok = false;
                    } else {
                        emit(cb, true, "① 营地 userId", pid);
                    }
                    if (!ok) {
                        emit(cb, false, "结论", "缺配置，脚本停下；补齐后再点一次「⚡ 一键获取」");
                        return;
                    }
                    emit(cb, true, "② 请求角色列表", "POST v1.apizero.cn/api/wzry-battle · action=roles");
                    pullWzry(ctx, pid, key, sess, cb);
                } catch (Throwable t) {
                    emit(cb, false, "脚本异常", t.getClass().getSimpleName());
                }
            }
        }).start();
    }

    private static String mask(String s) {
        if (s == null || s.length() <= 8) return "••••";
        return s.substring(0, 4) + "••••" + s.substring(s.length() - 4);
    }

    private static String codeMsg(int code, String msg) {
        String base = msg == null || msg.length() == 0 ? "未知错误" : msg;
        switch (code) {
            case 4000: return "4000 · 参数错误（检查 userId / role_id）";
            case 4011: return "4011 · Key 无效或未开通该接口";
            case 4013: return "4013 · 额度不足，去控制台看套餐";
            case 4014: return "4014 · Key 被禁用";
            case 4015: return "4015 · 缺少 Key，先在下面填";
            case 4022: return "4022 · 登录态失效，重新抓 ssoopenid / ssotoken";
            case 4029: return "4029 · 请求太频繁，等一会儿再拉";
            case 4031: return "4031 · 该接口未开通，去控制台开通";
            default: return "接口返回 " + code + " · " + base;
        }
    }

    // ================= 英雄联盟端游 · Riot 官方 =================

    private static void pullLolPc(Context ctx, String riotId, String key, String platform) {
        String p = platform.toUpperCase().replace("{", "").replace("}", "").trim();
        if (p.length() == 0) p = "KR";
        String routing = routingOf(p);
        String name = riotId, tag = "";
        int hash = riotId.lastIndexOf('#');
        if (hash > 0) {
            name = riotId.substring(0, hash).trim();
            tag = riotId.substring(hash + 1).trim();
        } else {
            finish(ctx, false, "Riot ID 要带 TAG，格式 名字#TAG", "英雄联盟", null);
            return;
        }

        HashMap<String, String> h = new HashMap<String, String>();
        h.put("X-Riot-Token", key);

        GameStats.Rec r = new GameStats.Rec();
        r.game = "英雄联盟";
        r.src = "Riot API";

        String accUrl = "https://" + routing + ".api.riotgames.com/riot/account/v1/accounts/by-riot-id/"
                + enc(name) + "/" + enc(tag);
        String accRaw = http("GET", accUrl, null, h, 15000);
        if (accRaw == null) {
            finish(ctx, false, "Riot 账号接口没通：检查 Key（24 小时过期）与区域", "英雄联盟", null);
            return;
        }
        String puuid = "";
        try {
            puuid = new JSONObject(accRaw).optString("puuid", "");
        } catch (Throwable ignore) {
        }
        if (puuid.length() == 0) {
            finish(ctx, false, "没解析到 puuid，检查 Riot ID 写法", "英雄联盟", null);
            return;
        }

        String lgUrl = "https://" + p + ".api.riotgames.com/lol/league/v4/entries/by-puuid/" + puuid;
        String lgRaw = http("GET", lgUrl, null, h, 15000);
        try {
            JSONArray arr = new JSONArray(lgRaw == null ? "[]" : lgRaw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject e = arr.optJSONObject(i);
                if (e == null) continue;
                String q = e.optString("queueType", "");
                if (q.contains("RANKED_SOLO")) {
                    r.rank = cnTier(e.optString("tier", "")) + " " + e.optString("rank", "")
                            + " · " + e.optInt("leaguePoints", 0) + "LP";
                    r.wins = e.optInt("wins", 0);
                    r.losses = e.optInt("losses", 0);
                    break;
                }
            }
            if (r.rank.length() == 0 && arr.length() > 0) {
                JSONObject e = arr.optJSONObject(0);
                if (e != null) {
                    r.rank = cnTier(e.optString("tier", "")) + " " + e.optString("rank", "") + "（非单排）";
                    r.wins = e.optInt("wins", 0);
                    r.losses = e.optInt("losses", 0);
                }
            }
        } catch (Throwable ignore) {
        }

        String idsUrl = "https://" + routing + ".api.riotgames.com/lol/match/v5/matches/by-puuid/"
                + puuid + "/ids?count=5";
        String idsRaw = http("GET", idsUrl, null, h, 15000);
        String firstId = "";
        try {
            JSONArray ids = new JSONArray(idsRaw == null ? "[]" : idsRaw);
            if (ids.length() > 0) {
                firstId = ids.optString(0, "");
                r.extra = "最近 " + ids.length() + " 局可取";
            }
        } catch (Throwable ignore) {
        }
        if (firstId.length() > 0) {
            String mRaw = http("GET", "https://" + routing + ".api.riotgames.com/lol/match/v5/matches/" + firstId,
                    null, h, 15000);
            try {
                JSONObject m = new JSONObject(mRaw == null ? "{}" : mRaw);
                JSONObject info = m.optJSONObject("info");
                if (info != null) {
                    JSONArray ps = info.optJSONArray("participants");
                    if (ps != null) {
                        for (int i = 0; i < ps.length(); i++) {
                            JSONObject pt = ps.optJSONObject(i);
                            if (pt == null || !puuid.equals(pt.optString("puuid", ""))) continue;
                            r.recent = pt.optBoolean("win", false) ? "胜" : "负";
                            int k = pt.optInt("kills", 0), d = pt.optInt("deaths", 0), a = pt.optInt("assists", 0);
                            r.kd = (float) ((k + a) / Math.max(1.0, d));
                            break;
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        r.note = riotId + " · " + p;
        if (r.rank.length() == 0 && r.recent.length() == 0) {
            finish(ctx, false, "接口通了但没排位记录（可能还没打定级赛）", "英雄联盟", r);
            return;
        }
        finish(ctx, true, "英雄联盟 · " + (r.rank.length() > 0 ? r.rank : "无段位"), "英雄联盟", r);
    }

    private static String routingOf(String platform) {
        String p = platform.toUpperCase();
        if (p.startsWith("NA") || p.startsWith("BR") || p.startsWith("LA") || p.startsWith("OC")) return "americas";
        if (p.startsWith("EU") || p.startsWith("TR") || p.startsWith("RU") || p.startsWith("ME")) return "europe";
        return "asia";
    }

    private static String cnTier(String t) {
        if ("IRON".equals(t)) return "黑铁";
        if ("BRONZE".equals(t)) return "青铜";
        if ("SILVER".equals(t)) return "白银";
        if ("GOLD".equals(t)) return "黄金";
        if ("PLATINUM".equals(t)) return "铂金";
        if ("EMERALD".equals(t)) return "翡翠";
        if ("DIAMOND".equals(t)) return "钻石";
        if ("MASTER".equals(t)) return "大师";
        if ("GRANDMASTER".equals(t)) return "宗师";
        if ("CHALLENGER".equals(t)) return "王者";
        return t;
    }

    // ================= 原神 / 星穹铁道 · Enka =================

    private static void pullEnka(Context ctx, String uid, boolean hsr) {
        String url = hsr ? ("https://enka.network/api/hsr/uid/" + uid)
                : ("https://enka.network/api/uid/" + uid);
        HashMap<String, String> h = new HashMap<String, String>();
        h.put("User-Agent", "XingyuLauncher/1.27 (+android; stats)");
        String raw = http("GET", url, null, h, 18000);
        if (raw == null) {
            finish(ctx, false, "连不上 Enka Network，检查网络或稍后重试", hsr ? "星穹铁道" : "原神", null);
            return;
        }
        GameStats.Rec r = new GameStats.Rec();
        r.game = hsr ? "星穹铁道" : "原神";
        r.src = "Enka Network";
        try {
            JSONObject root = new JSONObject(raw);
            String code = root.optString("code", "");
            if (code.length() > 0 && root.optInt("code", -1) != 0) {
                finish(ctx, false, enkaErr(code), r.game, null);
                return;
            }
            if (hsr) {
                JSONObject d = root.optJSONObject("detailInfo");
                if (d == null) {
                    finish(ctx, false, "没读到数据：检查 UID，或游戏内关闭了角色展示", r.game, null);
                    return;
                }
                String nick = d.optString("nickname", "");
                r.rank = "开拓等级 " + d.optInt("level", 0) + " · 世界等级 " + d.optInt("worldLevel", 0);
                JSONArray av = d.optJSONArray("avatarDetailList");
                int cnt = av == null ? 0 : av.length();
                r.note = nick.length() > 0 ? ("账号 " + nick) : ("UID " + uid);
                buildHsrDetail(r, av, cnt);
            } else {
                JSONObject p = root.optJSONObject("playerInfo");
                if (p == null) {
                    finish(ctx, false, "没读到资料：游戏内「显示角色详情」可能关着", r.game, null);
                    return;
                }
                String nick = p.optString("nickname", "");
                r.rank = "冒险等级 " + p.optInt("level", 0) + " · 世界等级 " + p.optInt("worldLevel", 0);
                int floor = p.optInt("towerFloorIndex", 0), room = p.optInt("towerLevelIndex", 0);
                StringBuilder ex = new StringBuilder();
                if (floor > 0) ex.append("深渊 ").append(floor).append('-').append(room);
                int ach = p.optInt("finishAchievementNum", 0);
                if (ach > 0) ex.append(ex.length() > 0 ? " · " : "").append("成就 ").append(ach);
                int days = p.optInt("daysActive", 0);
                if (days > 0) ex.append(ex.length() > 0 ? " · " : "").append("活跃 ").append(days).append(" 天");
                r.note = nick.length() > 0 ? ("账号 " + nick) : ("UID " + uid);
                JSONArray av = root.optJSONArray("avatarInfoList");
                buildGiDetail(r, av, ex);
                if (av == null || av.length() == 0) {
                    ex.append(ex.length() > 0 ? " · " : "").append("展柜没开，读不到角色");
                }
                r.extra = ex.toString();
            }
        } catch (Throwable t) {
            finish(ctx, false, "返回解析失败：" + shorten(raw), r.game, null);
            return;
        }
        finish(ctx, true, r.game + " · " + r.rank, r.game, r);
    }

    /** 原神：展柜角色逐个算等级 / 命座 / 星级，汇总成多行明细 */
    private static void buildGiDetail(GameStats.Rec r, JSONArray av, StringBuilder ex) {
        if (av == null || av.length() == 0) return;
        int cnt = av.length(), sum = 0, max = 0, full = 0, five = 0, totalCons = 0;
        StringBuilder det = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < cnt; i++) {
            JSONObject a = av.optJSONObject(i);
            if (a == null) continue;
            String id = a.optString("avatarId", "");
            String name = UnitNames.gi(id);
            if (name == null || name.length() == 0) name = "角色" + id;
            int lv = 0;
            JSONObject pm = a.optJSONObject("propMap");
            if (pm != null) {
                JSONObject p1 = pm.optJSONObject("4001");
                if (p1 != null) lv = p1.optInt("ival", p1.optInt("val", 0));
            }
            JSONArray tal = a.optJSONArray("talentIdList");
            int cons = tal == null ? 0 : tal.length();
            int star = UnitNames.giStars(id);
            sum += lv;
            if (lv > max) max = lv;
            if (lv >= 90) full++;
            if (star >= 5) five++;
            totalCons += cons;
            if (shown < 7) {
                if (det.length() > 0) det.append('\n');
                det.append(name);
                if (star > 0) det.append(" ★").append(star);
                det.append(" Lv").append(lv);
                if (cons > 0) det.append(" · 命").append(cons);
                shown++;
            }
        }
        if (shown < cnt) det.append("\n… 另外 ").append(cnt - shown).append(" 个");
        r.detail = det.toString();
        ex.append(ex.length() > 0 ? " · " : "")
                .append("角色 ").append(cnt).append(" 个 · 五星 ").append(five)
                .append(" · 均 Lv").append(sum / Math.max(1, cnt))
                .append(" · 满级 ").append(full)
                .append(" · 命座合计 ").append(totalCons);
    }

    /** 星铁：展柜角色等级 / 星魂 / 星级 */
    private static void buildHsrDetail(GameStats.Rec r, JSONArray av, int cnt) {
        if (av == null || av.length() == 0) {
            r.extra = "展柜角色 0 个（游戏内没放角色或关了展示）";
            return;
        }
        int sum = 0, full = 0, five = 0, totalEido = 0;
        StringBuilder det = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < cnt; i++) {
            JSONObject a = av.optJSONObject(i);
            if (a == null) continue;
            String id = a.optString("avatarId", "");
            String name = UnitNames.hsr(id);
            if (name == null || name.length() == 0) name = "角色" + id;
            int lv = a.optInt("level", 0);
            int eido = a.optInt("rank", 0);
            int star = UnitNames.hsrStars(id);
            sum += lv;
            if (lv >= 80) full++;
            if (star >= 5) five++;
            totalEido += eido;
            if (shown < 7) {
                if (det.length() > 0) det.append('\n');
                det.append(name);
                if (star > 0) det.append(" ★").append(star);
                det.append(" Lv").append(lv);
                if (eido > 0) det.append(" · 魂").append(eido);
                shown++;
            }
        }
        if (shown < cnt) det.append("\n… 另外 ").append(cnt - shown).append(" 个");
        r.detail = det.toString();
        r.extra = "展柜角色 " + cnt + " 个 · 五星 " + five + " · 均 Lv"
                + (sum / Math.max(1, cnt)) + " · 满级 " + full + " · 星魂合计 " + totalEido;
    }

    // ================= 绝区零 · Enka Network =================

    private static void pullZzz(Context ctx, String uid) {
        HashMap<String, String> h = new HashMap<String, String>();
        h.put("User-Agent", "XingyuLauncher/1.27 (+android; stats)");
        String raw = http("GET", "https://enka.network/api/zzz/uid/" + uid, null, h, 18000);
        if (raw == null) {
            finish(ctx, false, "连不上 Enka Network，检查网络或稍后重试", "绝区零", null);
            return;
        }
        GameStats.Rec r = new GameStats.Rec();
        r.game = "绝区零";
        r.src = "Enka Network";
        try {
            JSONObject root = new JSONObject(raw);
            String code = root.optString("code", "");
            if (code.length() > 0 && root.optInt("code", -1) != 0) {
                finish(ctx, false, enkaErr(code), r.game, null);
                return;
            }
            JSONObject pi = root.optJSONObject("PlayerInfo");
            if (pi == null) pi = root.optJSONObject("playerInfo");
            if (pi == null) {
                finish(ctx, false, "没读到资料：检查 UID 或稍后重试", r.game, null);
                return;
            }
            String nick = "";
            int lv = 0;
            JSONObject social = pi.optJSONObject("SocialDetail");
            if (social != null) {
                JSONObject prof = social.optJSONObject("ProfileDetail");
                if (prof != null) {
                    nick = prof.optString("Nickname", "");
                    lv = prof.optInt("Level", 0);
                }
            }
            r.rank = lv > 0 ? ("绳匠等级 " + lv) : "绳匠等级待读";
            JSONObject sc = pi.optJSONObject("ShowcaseDetail");
            JSONArray av = sc == null ? null : sc.optJSONArray("AvatarList");
            int cnt = av == null ? 0 : av.length();
            r.note = nick.length() > 0 ? ("账号 " + nick) : ("UID " + uid);
            int sum = 0, full = 0, coreMax = 0, sRank = 0;
            StringBuilder det = new StringBuilder();
            int shown = 0;
            for (int i = 0; i < cnt; i++) {
                JSONObject a = av.optJSONObject(i);
                if (a == null) continue;
                String id = a.optString("Id", "");
                String name = UnitNames.zzz(id);
                if (name == null || name.length() == 0) name = "代理人" + id;
                int alv = a.optInt("Level", 0);
                int core = a.optInt("CoreSkillEnhancement", 0);
                int star = UnitNames.zzzStars(id);
                sum += alv;
                if (alv >= 60) full++;
                if (core > coreMax) coreMax = core;
                if (star >= 4) sRank++;
                if (shown < 7) {
                    if (det.length() > 0) det.append('\n');
                    det.append(name);
                    if (star > 0) det.append(star >= 4 ? " S" : " A");
                    det.append(" Lv").append(alv);
                    if (core > 0) det.append(" · 核心").append(core);
                    shown++;
                }
            }
            if (shown < cnt) det.append("\n… 另外 ").append(cnt - shown).append(" 个");
            r.detail = det.toString();
            r.extra = cnt == 0
                    ? "代理人展柜 0 个（游戏内没放代理人或关了展示）"
                    : ("代理人 " + cnt + " 个 · S 级 " + sRank + " · 均 Lv"
                    + (sum / Math.max(1, cnt)) + " · 满级 " + full + " · 核心最高 " + coreMax);
        } catch (Throwable t) {
            finish(ctx, false, "返回解析失败：" + shorten(raw), r.game, null);
            return;
        }
        finish(ctx, true, "绝区零 · " + r.rank, "绝区零", r);
    }

    private static String enkaErr(String code) {
        if ("wrong_uid".equals(code)) return "UID 格式不对，检查位数";
        if ("not_found".equals(code)) return "查不到这个 UID（服务器上没有这个玩家）";
        if ("profile_unavailable".equals(code)) return "玩家存在但没开放资料，游戏里打开角色详情";
        if ("maintenance".equals(code)) return "游戏维护中，过一会儿再试";
        if ("upstream_busy".equals(code)) return "上游限流，等几十秒再试";
        return "Enka 返回 " + code;
    }

    // ================= 自定义 / 自填地址 =================

    private static void pullCustom(Context ctx, String game, String urlTpl, String pid, String key) {
        String url = urlTpl.replace("{id}", enc(pid)).replace("{player}", enc(pid));
        HashMap<String, String> h = new HashMap<String, String>();
        if (key.length() > 0) {
            h.put("Authorization", "Bearer " + key);
            h.put("X-API-Key", key);
        }
        String raw = http("GET", url, null, h, 15000);
        if (raw == null) {
            finish(ctx, false, "请求失败，检查地址、鉴权与网络", game, null);
            return;
        }
        GameStats.Rec r = new GameStats.Rec();
        r.game = game;
        r.src = "自填接口";
        HashMap<String, String> bag = new HashMap<String, String>();
        try {
            Object root = raw.trim().startsWith("[") ? (Object) new JSONArray(raw) : (Object) new JSONObject(raw);
            harvest(root, bag, 0);
        } catch (Throwable t) {
            finish(ctx, false, "返回不是 JSON：" + shorten(raw), game, null);
            return;
        }
        r.rank = pick(bag, "rank");
        r.wins = (int) number(pick(bag, "wins"));
        r.losses = (int) number(pick(bag, "losses"));
        float kd = (float) number(pick(bag, "kd"));
        if (kd > 0) r.kd = kd;
        int rate = (int) number(pick(bag, "rate"));
        if (rate > 0 && rate <= 100) r.rate = rate;
        r.recent = pick(bag, "recent");
        String name = pick(bag, "name");
        r.note = name.length() > 0 ? ("账号 " + name) : "";
        if (r.wins + r.losses == 0 && r.rank.length() == 0 && r.kd <= 0) {
            finish(ctx, false, "返回里没找到段位/胜负字段，检查接口字段名", game, null);
            return;
        }
        finish(ctx, true, game + " · 已从自填接口取到数据", game, r);
    }

    private static void harvest(Object node, HashMap<String, String> bag, int depth) {
        if (node == null || depth > 5) return;
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = o.opt(k);
                if (v instanceof JSONObject || v instanceof JSONArray) {
                    harvest(v, bag, depth + 1);
                    continue;
                }
                if (v == null || v == JSONObject.NULL) continue;
                String lk = k.toLowerCase();
                String sv = String.valueOf(v);
                if (!bag.containsKey("rate") && (lk.contains("winrate") || lk.contains("win_rate") || lk.equals("rate"))) {
                    bag.put("rate", sv);
                } else if (!bag.containsKey("wins") && (lk.equals("wins") || lk.equals("win")
                        || lk.equals("total_wins") || lk.contains("wincount") || lk.contains("win_count"))) {
                    bag.put("wins", sv);
                } else if (!bag.containsKey("losses") && (lk.equals("losses") || lk.equals("lose")
                        || lk.equals("loss") || lk.equals("total_losses") || lk.contains("losecount"))) {
                    bag.put("losses", sv);
                } else if (!bag.containsKey("kd") && (lk.equals("kda") || lk.equals("kd")
                        || lk.equals("rating") || lk.contains("kd_ratio"))) {
                    bag.put("kd", sv);
                } else if (!bag.containsKey("rank") && (lk.equals("rank") || lk.contains("rankname")
                        || lk.contains("tier") || lk.contains("段位") || lk.equals("level"))) {
                    if (!(v instanceof Number)) bag.put("rank", sv);
                } else if (!bag.containsKey("name") && (lk.equals("name") || lk.equals("nickname")
                        || lk.contains("personaname") || lk.contains("playername"))) {
                    bag.put("name", sv);
                } else if (!bag.containsKey("recent") && (lk.equals("result") || lk.equals("recent")
                        || lk.equals("lastresult"))) {
                    bag.put("recent", sv.contains("胜") || sv.contains("win") ? "胜" : "负");
                }
            }
        } else if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < Math.min(a.length(), 12); i++) harvest(a.opt(i), bag, depth + 1);
        }
    }

    private static String pick(HashMap<String, String> bag, String k) {
        String v = bag.get(k);
        return v == null ? "" : v.replace("\"", "").trim();
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s.replaceAll("[^0-9.\\-]", ""));
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String shorten(String s) {
        String t = s == null ? "" : s.replaceAll("\\s+", " ").trim();
        return t.length() > 90 ? t.substring(0, 90) + "…" : t;
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (Throwable t) {
            return s;
        }
    }

    // ================= 结果落库 =================

    private static void finish(Context ctx, boolean ok, String msg, String game, GameStats.Rec rec) {
        final boolean fok = ok;
        final String fmsg = msg;
        final String fgame = game;
        final GameStats.Rec frec = rec;
        final Context app = ctx.getApplicationContext();
        if (ok && rec != null) GameStats.upsert(app, rec);
        remember(app, (ok ? "✓ " : "✕ ") + msg);
        MAIN.post(new Runnable() {
            public void run() {
                try {
                    GameStatsActivity.onApiResult(fok, fmsg, fgame, frec);
                } catch (Throwable ignore) {
                }
            }
        });
    }

    // ================= 一键探测 =================

    /** 一键探测：逐个数据源测连通 + 检查本地凭据是否齐 */
    public interface Probe {
        void line(String text);

        void done();
    }

    private static void emit(final Probe cb, final boolean ok, final String src, final String msg) {
        if (cb == null) return;
        MAIN.post(new Runnable() {
            public void run() {
                cb.line((ok ? "✓ " : "✕ ") + src + " · " + msg);
            }
        });
    }

    public static void probeAll(final Context ctx, final Probe cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    // Dota 2 · OpenDota
                    String pid = playerId(ctx, "dota2").trim();
                    String du = pid.length() > 0
                            ? "https://api.opendota.com/api/players/" + pid
                            : "https://api.opendota.com/api/health";
                    String dc = httpCode("GET", du, null, 9000);
                    emit(cb, "200".equals(dc), "Dota 2", "200".equals(dc)
                            ? (pid.length() > 0 ? "OpenDota 通，账号可查" : "OpenDota 通（未填账号 ID）")
                            : "OpenDota 返回 " + dc);

                    // 王者荣耀 · 极数本源
                    String wzc = httpCode("GET", "https://v1.apizero.cn/", null, 9000);
                    boolean reach = "200".equals(wzc) || "404".equals(wzc) || "401".equals(wzc)
                            || "405".equals(wzc);
                    boolean ready = apiKey(ctx, "wzry").trim().length() > 0
                            && session(ctx).trim().length() > 0
                            && playerId(ctx, "wzry").trim().length() > 0;
                    emit(cb, reach, "王者荣耀", (reach ? "apizero 可达" : "apizero 返回 " + wzc)
                            + (ready ? " · Key / 营地登录态 / userId 齐了" : " · 还差 API Key、营地登录态或 userId"));

                    // 英雄联盟端游 · Riot（已下线，仅保留代码不再探测）

                    // 原神 · Enka
                    String gf = playerId(ctx, "genshin").trim();
                    String gfc = httpCode("GET",
                            "https://enka.network/api/uid/" + (gf.length() > 0 ? gf : "618285856") + "/?info",
                            null, 12000);
                    emit(cb, "200".equals(gfc), "原神", "200".equals(gfc)
                            ? (gf.length() > 0 ? "Enka 通，UID " + gf + " 可读" : "Enka 通（用示例 UID 测的）")
                            : "Enka 返回 " + gfc);

                    // 星穹铁道 · Enka
                    String hs = playerId(ctx, "hsr").trim();
                    String hsc = httpCode("GET",
                            "https://enka.network/api/hsr/uid/" + (hs.length() > 0 ? hs : "101055330"),
                            null, 12000);
                    emit(cb, "200".equals(hsc), "星穹铁道", "200".equals(hsc)
                            ? (hs.length() > 0 ? "Enka 通，UID " + hs + " 可读" : "Enka 通（用示例 UID 测的）")
                            : "Enka 返回 " + hsc);

                    // 绝区零 · Enka
                    String zz = playerId(ctx, "zzz").trim();
                    String zzc = httpCode("GET",
                            "https://enka.network/api/zzz/uid/" + (zz.length() > 0 ? zz : "1300528351"),
                            null, 12000);
                    emit(cb, "200".equals(zzc), "绝区零", "200".equals(zzc)
                            ? (zz.length() > 0 ? "Enka 通，UID " + zz + " 可读" : "Enka 通（用示例 UID 测的）")
                            : "Enka 返回 " + zzc);

                    // 自填地址通道
                    String[] self = {"custom"};
                    String[] selfName = {"自定义接口"};
                    for (int i = 0; i < self.length; i++) {
                        String u = customUrl(ctx, self[i]).trim();
                        if (u.length() == 0) {
                            emit(cb, false, selfName[i], "未填接口地址（官方没开放，要自抓）");
                            continue;
                        }
                        String id = playerId(ctx, self[i]).trim();
                        String real = u.replace("{id}", id.length() > 0
                                ? URLEncoder.encode(id, "UTF-8") : "1");
                        String sc = httpCode("GET", real, null, 12000);
                        emit(cb, "200".equals(sc), selfName[i],
                                "200".equals(sc) ? "自建接口 200，可以拉" : "接口返回 " + sc);
                    }
                } catch (Throwable t) {
                    emit(cb, false, "探测", "异常 " + t.getClass().getSimpleName());
                }
                MAIN.post(new Runnable() {
                    public void run() {
                        if (cb != null) cb.done();
                    }
                });
            }
        }).start();
    }

    private static String httpCode(String method, String urlStr,
                                   HashMap<String, String> headers, int timeoutMs) {
        HttpURLConnection c = null;
        try {
            URL u = new URL(urlStr);
            c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setRequestProperty("User-Agent", "XingyuLauncher/1.26 (+android)");
            c.setRequestProperty("Accept", "application/json");
            if (headers != null) {
                Iterator<String> it = headers.keySet().iterator();
                while (it.hasNext()) {
                    String k = it.next();
                    c.setRequestProperty(k, headers.get(k));
                }
            }
            return String.valueOf(c.getResponseCode());
        } catch (Throwable t) {
            return "ERR";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ================= HTTP =================

    public static String http(String method, String urlStr, String body,
                              HashMap<String, String> headers, int timeoutMs) {
        HttpURLConnection c = null;
        try {
            URL u = new URL(urlStr);
            c = (HttpURLConnection) u.openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setRequestProperty("User-Agent", "XingyuLauncher/1.24 (+android)");
            c.setRequestProperty("Accept", "application/json");
            if (headers != null) {
                Iterator<String> it = headers.keySet().iterator();
                while (it.hasNext()) {
                    String k = it.next();
                    c.setRequestProperty(k, headers.get(k));
                }
            }
            if (body != null) {
                c.setDoOutput(true);
                byte[] bytes = body.getBytes("UTF-8");
                c.setFixedLengthStreamingMode(bytes.length);
                OutputStream os = c.getOutputStream();
                os.write(bytes);
                os.flush();
                os.close();
            }
            int code = c.getResponseCode();
            InputStream in = code / 100 == 2 ? c.getInputStream() : c.getErrorStream();
            if (in == null) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            br.close();
            String text = sb.toString();
            if (code / 100 != 2) android.util.Log.i("XYSTATS", "http " + code + " " + shorten(text));
            return text;
        } catch (Throwable t) {
            android.util.Log.i("XYSTATS", "http fail " + urlStr + " · " + t.getClass().getSimpleName());
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
