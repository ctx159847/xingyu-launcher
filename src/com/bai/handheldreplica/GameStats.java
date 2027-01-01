package com.bai.handheldreplica;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 战绩中心数据层。
 * 官方战绩接口都要账号授权，客户端不好直接拉，所以这里做两条路：
 * 1) 粘贴营地/营地的分享文案，本地正则解析成结构化战绩；
 * 2) 手动登记（段位、胜负、KDA）。
 * 桌面问候语、AI 评论、战绩面板都读这里。
 */
public class GameStats {

    public static final String PREFS = "handheld_replica_prefs";
    public static final String KEY = "game_records_v1";

    /** 支持的常驻游戏（用于面板默认卡片与解析识别） */
    public static final String[] GAMES = {
            "王者荣耀", "和平精英", "英雄联盟手游", "金铲铲之战", "原神", "永劫无间", "无畏契约", "CS2"
    };

    public static class Rec {
        public String game = "";
        public String rank = "";
        public int wins = 0;
        public int losses = 0;
        public float kd = 0f;
        public int rate = -1;          // 胜率百分比，-1 表示未知
        public String recent = "";      // 最近一场：胜 / 负
        public String note = "";
        public String extra = "";      // 非胜负类数据（原神/星铁这类练度摘要）
        public String detail = "";     // 多行明细：角色/代理人列表等
        public String src = "";        // 数据来源标记，例：Enka · 原神
        public long at = 0L;

        public int total() {
            return wins + losses;
        }

        /** 胜率优先用显式值，否则按胜负算 */
        public int ratePct() {
            if (rate >= 0) return rate;
            int t = total();
            if (t <= 0) return -1;
            return Math.round(wins * 100f / t);
        }

        public String rateText() {
            int r = ratePct();
            return r < 0 ? "胜率待录入" : ("胜率 " + r + "%");
        }

        public String recordText() {
            if (total() <= 0) return "暂无场次";
            return wins + "胜 " + losses + "负";
        }

        public String kdText() {
            return kd <= 0 ? "" : String.format(java.util.Locale.US, "KDA %.2f", kd);
        }

        public String line() {
            if (extra != null && extra.length() > 0) {
                StringBuilder sb = new StringBuilder(game);
                if (rank.length() > 0) sb.append(" · ").append(rank);
                sb.append(" · ").append(extra);
                return sb.toString();
            }
            StringBuilder sb = new StringBuilder(game);
            if (rank.length() > 0) sb.append(" · ").append(rank);
            sb.append(" · ").append(recordText());
            int r = ratePct();
            if (r >= 0) sb.append(" · 胜率 ").append(r).append("%");
            if (kd > 0) sb.append(" · ").append(kdText());
            return sb.toString();
        }
    }

    // ================= 读写 =================

    public static ArrayList<Rec> load(Context ctx) {
        ArrayList<Rec> out = new ArrayList<>();
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String raw = sp.getString(KEY, "");
            if (raw == null || raw.length() < 2) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Rec r = new Rec();
                r.game = o.optString("game", "");
                r.rank = o.optString("rank", "");
                r.wins = o.optInt("wins", 0);
                r.losses = o.optInt("losses", 0);
                r.kd = (float) o.optDouble("kd", 0);
                r.rate = o.optInt("rate", -1);
                r.recent = o.optString("recent", "");
                r.note = o.optString("note", "");
                r.extra = o.optString("extra", "");
                r.detail = o.optString("detail", "");
                r.src = o.optString("src", "");
                r.at = o.optLong("at", 0);
                if (r.game.length() > 0) out.add(r);
            }
        } catch (Throwable ignore) {
        }
        return out;
    }

    public static void save(Context ctx, ArrayList<Rec> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Rec r : list) {
                JSONObject o = new JSONObject();
                o.put("game", r.game);
                o.put("rank", r.rank);
                o.put("wins", r.wins);
                o.put("losses", r.losses);
                o.put("kd", (double) r.kd);
                o.put("rate", r.rate);
                o.put("recent", r.recent);
                o.put("note", r.note);
                o.put("extra", r.extra);
                o.put("detail", r.detail);
                o.put("src", r.src);
                o.put("at", r.at);
                arr.put(o);
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY, arr.toString()).apply();
        } catch (Throwable ignore) {
        }
    }

    /** 有则更新，无则新增 */
    public static void upsert(Context ctx, Rec r) {
        ArrayList<Rec> list = load(ctx);
        r.at = System.currentTimeMillis();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).game.equals(r.game)) {
                list.set(i, r);
                save(ctx, list);
                return;
            }
        }
        list.add(r);
        save(ctx, list);
    }

    public static void remove(Context ctx, String game) {
        ArrayList<Rec> list = load(ctx);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).game.equals(game)) list.remove(i);
        }
        save(ctx, list);
    }

    public static Rec find(Context ctx, String game) {
        for (Rec r : load(ctx)) if (r.game.equals(game)) return r;
        return null;
    }

    /** 桌面/问候语用的一句话摘要，最多三条 */
    public static String summaryLine(Context ctx) {
        ArrayList<Rec> list = load(ctx);
        if (list.isEmpty()) return "";
        Collections.sort(list, new Comparator<Rec>() {
            public int compare(Rec a, Rec b) {
                return a.at < b.at ? 1 : (a.at == b.at ? 0 : -1);
            }
        });
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Rec r : list) {
            if (n > 0) sb.append("　·　");
            sb.append(r.game);
            if (r.rank.length() > 0) sb.append(' ').append(r.rank);
            int p = r.ratePct();
            if (p >= 0) sb.append("（").append(p).append("%）");
            if (++n >= 3) break;
        }
        return sb.toString();
    }

    /** 给 AI 用的完整多行文本 */
    public static String digest(Context ctx) {
        ArrayList<Rec> list = load(ctx);
        if (list.isEmpty()) return "";
        Collections.sort(list, new Comparator<Rec>() {
            public int compare(Rec a, Rec b) {
                return a.at < b.at ? 1 : (a.at == b.at ? 0 : -1);
            }
        });
        StringBuilder sb = new StringBuilder();
        for (Rec r : list) {
            sb.append("· ").append(r.line());
            if (r.recent.length() > 0) sb.append("，最近一场").append(r.recent);
            if (r.note.length() > 0) sb.append("，备注：").append(r.note);
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    // ================= 分享文案解析 =================

    private static final Pattern RANK = Pattern.compile(
            "(倔强青铜|秩序白银|荣耀黄金|尊贵铂金|永恒钻石|至尊星耀|最强王者|青铜|白银|黄金|铂金|钻石|星耀|王者|大师|宗师|皇冠|王牌|不朽|传奇|战神|白银|白金|黄金)[\\s·]*[一二三四五1-5ⅠⅡⅢⅣⅤIViv]{0,2}\\s*[0-9]{0,2}\\s*星?");
    private static final Pattern RATE = Pattern.compile("胜率[^0-9]{0,4}([0-9]{1,3})\\s*%");
    private static final Pattern KD = Pattern.compile("(?:KDA|KD|击杀/死亡|场均击败)[^0-9]{0,4}([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern WL = Pattern.compile("([0-9]{1,3})\\s*胜\\s*([0-9]{1,3})\\s*[负败]");
    private static final Pattern GAMENAME = Pattern.compile("【?([^\\s【】]{2,8})】?");

    /**
     * 从一段粘贴文本里尽量抽干净战绩。
     * 支持「N胜M负」「胜率 56%」「KDA 5.2」「星耀二」「皇冠II」这类常见写法。
     */
    public static Rec parseShare(String text) {
        if (text == null) return null;
        String raw = text.trim();
        if (raw.length() < 3) return null;
        Rec r = new Rec();

        // 游戏名：先按已知游戏匹配，再退化为【xxx】里的内容
        for (String g : GAMES) {
            if (raw.contains(g)) {
                r.game = g;
                break;
            }
        }
        if (r.game.length() == 0) {
            Matcher m = Pattern.compile("【([^】]{2,10})】").matcher(raw);
            if (m.find()) r.game = m.group(1).trim();
        }
        if (r.game.length() == 0) r.game = "未知战绩";

        Matcher rm = RANK.matcher(raw);
        if (rm.find()) r.rank = rm.group().replaceAll("\\s+", "").trim();

        Matcher rate = RATE.matcher(raw);
        if (rate.find()) {
            try {
                r.rate = Math.max(0, Math.min(100, Integer.parseInt(rate.group(1))));
            } catch (Throwable ignore) {
            }
        }

        Matcher kd = KD.matcher(raw);
        if (kd.find()) {
            try {
                r.kd = Float.parseFloat(kd.group(1));
            } catch (Throwable ignore) {
            }
        }

        Matcher wl = WL.matcher(raw);
        if (wl.find()) {
            try {
                r.wins = Integer.parseInt(wl.group(1));
                r.losses = Integer.parseInt(wl.group(2));
            } catch (Throwable ignore) {
            }
        }

        if (raw.contains("失败") || raw.contains("告负") || raw.contains("惜败")) r.recent = "负";
        else if (raw.contains("胜利") || raw.contains("获胜") || raw.contains("吃鸡") || raw.contains("MVP")) r.recent = "胜";

        r.note = raw.length() > 60 ? raw.substring(0, 60) + "…" : raw;
        r.at = System.currentTimeMillis();
        return r;
    }
}
