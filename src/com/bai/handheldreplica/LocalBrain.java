package com.bai.handheldreplica;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.BatteryManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * 不接 API 也能用的本地大脑。
 * 纯本地规则 + 模板：时间/电量/存储/温度/设备、四则运算、抽签骰子、人设闲聊、
 * 战绩点评、音乐状态、功德数，以及一堆本机动作（开应用、开战绩面板、开街机、换主题…）。
 * 需要联网的只有天气一项，超时就降级成本地话术。
 */
public class LocalBrain {

    private static final Random RND = new Random();

    public static class Result {
        public String text = "";
        public String action = null;      // 动作说明（用于气泡后面那行小字）
        public boolean didAction = false; // 是否真的动了本机
        public Result(String t) {
            text = t;
        }
    }

    // ================= 入口 =================

    public static Result answer(Context ctx, int pid, String input, boolean allowAction) {
        String q = input == null ? "" : input.trim();
        if (q.length() == 0) return new Result(need(ctx, pid));
        String low = q.toLowerCase(Locale.US);

        // 0) 「开个番茄钟」不是应用名，别让下面的打开应用分支把它吃掉
        if (hit(low, "番茄钟", "专注", "番茄")) return new Result(focusLine(ctx, pid));

        // 1) 本机动作类（AGENT 模式或直接说「打开…」都放行）
        Result act = tryAction(ctx, pid, q, allowAction);
        if (act != null) return act;

        // 2) 问答类
        if (hit(low, "几点", "什么时间", "现在时间", "几号", "日期", "星期几", "周几"))
            return new Result(timeLine(pid));
        if (hit(low, "电量", "电池", "还有电", "充电", "续航", "掉电"))
            return new Result(batteryLine(ctx, pid));
        if (hit(low, "存储", "空间", "内存", "剩余", "占用", "硬盘"))
            return new Result(memLine(ctx, pid));
        if (hit(low, "温度", "发热", "烫", "降频", "散热"))
            return new Result(tempLine(ctx, pid));
        if (hit(low, "天气", "下雨", "气温", "冷", "热不热", "带伞"))
            return new Result(weatherLine(ctx, pid));
        if (hit(low, "战绩", "段位", "胜率", "上分", "输赢", "几胜", "kd", "kda"))
            return new Result(statsLine(ctx, pid));
        if (hit(low, "在听", "什么歌", "歌词", "音乐", "歌名"))
            return new Result(musicLine(pid));
        if (hit(low, "功德", "木鱼"))
            return new Result(meritLine(ctx, pid));
        if (hit(low, "什么手机", "型号", "安卓版本", "系统版本", "root", "shizuku", "配置"))
            return new Result(deviceLine(ctx, pid));
        if (hit(low, "计算", "算一下", "等于", "多少", "＋", "+", "×", "*", "÷", "/"))
        {
            String calc = tryCalc(q);
            if (calc != null) return new Result(calc);
        }
        // 下面这些都是纯离线能力：换算、进制、密码、便签、倒计时、角色档案
        if (hit(low, "换算", "等于多少米", "多少米", "多少厘米", "多少公里", "多少斤", "多少公斤",
                "多少克", "多少英寸", "多少英尺", "多少尺", "多少磅", "多少两")) {
            String u = unitLine(q);
            if (u != null) return new Result(u);
        }
        if (hit(low, "十六进制", "二进制", "八进制")) {
            String b = baseLine(q);
            if (b != null) return new Result(b);
        }
        if (hit(low, "密码", "口令")) return new Result(passLine());
        if (hit(low, "今年", "第几天", "还剩几天", "剩几天", "离过年", "距离过年"))
            return new Result(yearLine(q));
        if (hit(low, "便签", "备忘", "记住", "记一下")) return new Result(noteLine(ctx, q));
        if (hit(low, "倒计时", "提醒我", "叫我")) {
            String t = timerLine(ctx, q);
            if (t != null) return new Result(t);
        }
        if (hit(low, "你的爱好", "喜欢什么", "爱好", "人设", "档案", "你喜欢"))
            return new Result(profileLine(pid));
        if (hit(low, "抽签", "骰子", "掷", "随机", "选一个", "抛硬币", "硬币", "决定"))
            return new Result(randomLine(pid, q));
        // 以下这批是新增的基础功能：口算、古诗、成语、运势、番茄钟、英语单词
        if (hit(low, "口算", "出题", "算术题", "做几道题", "算题"))
            return new Result(quizLine(pid));
        if (hit(low, "古诗", "背诗", "唐诗", "夜读"))
            return new Result(poemLine(pid));
        if (hit(low, "成语"))
            return new Result(idiomLine(pid));
        if (hit(low, "运势", "运气", "手气"))
            return new Result(fortuneLine(ctx, pid));
        if (hit(low, "单词", "英语"))
            return new Result(wordLine(pid));
        if (hit(low, "笑话", "逗我", "讲个", "搞笑", "开心一下"))
            return new Result(jokeLine(pid));
        if (hit(low, "安慰", "难过", "累", "烦", "压力", "想哭", "输了", "连败"))
            return new Result(comfortLine(pid));
        if (hit(low, "夸我", "厉害吗", "牛不牛", "评价我"))
            return new Result(praiseLine(ctx, pid));
        if (hit(low, "你是谁", "你叫什么", "介绍一下自己", "你能干什么", "会什么", "功能"))
            return new Result(capabilityLine(pid));
        if (hit(low, "晚安", "睡了", "睡觉"))
            return new Result(need(ctx, pid) + "\n早点睡，明天的排位要你的手。");
        if (hit(low, "早安", "早", "起床"))
            return new Result(need(ctx, pid) + "\n早，先把状态调到满格。");
        if (hit(low, "你好", "在吗", "hi", "hello", "哈喽"))
            return new Result(need(ctx, pid));
        if (hit(low, "谢谢", "谢了", "感谢", "3q"))
            return new Result(thanksLine(pid));

        // 3) 兜底：人设化 + 提示能干什么
        return new Result(fallbackLine(ctx, pid));
    }

    private static boolean hit(String low, String... keys) {
        for (String k : keys) if (low.contains(k)) return true;
        return false;
    }

    private static int idx(int pid) {
        return Math.max(0, Math.min(6, pid));
    }

    private static String need(Context ctx, int pid) {
        switch (idx(pid)) {
            case 0: return "队长，我在。";
            case 1: return "老板！我在我在！";
            case 2: return "哼，本小姐在，说吧。";
            case 3: return "兄弟！说！";
            case 4: return "……凡人，我在。";
            case 5: return "唔…小柚在呀，主人说。";
            case 6: return "（尾鳍一甩）在的在的，主人叫我干什么呀～";
            default: return "队长，我在。";
        }
    }

    // ================= 查类 =================

    private static String timeLine(int pid) {
        Calendar c = Calendar.getInstance();
        String wd;
        switch (c.get(Calendar.DAY_OF_WEEK)) {
            case Calendar.MONDAY: wd = "周一"; break;
            case Calendar.TUESDAY: wd = "周二"; break;
            case Calendar.WEDNESDAY: wd = "周三"; break;
            case Calendar.THURSDAY: wd = "周四"; break;
            case Calendar.FRIDAY: wd = "周五"; break;
            case Calendar.SATURDAY: wd = "周六"; break;
            default: wd = "周日";
        }
        String t = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        String date = (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日";
        String tail;
        int h = c.get(Calendar.HOUR_OF_DAY);
        if (h < 5) tail = "这个点还没睡，明天的手会抖。";
        else if (h < 9) tail = "早上状态最好，先热身。";
        else if (h < 18) tail = "白天上分，稳着打。";
        else if (h < 22) tail = "黄金时段，队友看运气。";
        else tail = "夜深了，再打一局就别再打了。";
        switch (idx(pid)) {
            case 1: tail = "冲冲冲！"; break;
            case 2: tail = "别拿这个来烦本小姐…算了，告诉你。"; break;
            case 3: tail = "记好了兄弟！"; break;
            case 6:
                tail = h < 5 ? "这么晚还不睡…尾巴借你枕着。"
                        : h < 9 ? "早上好，先吃口饭再干活。"
                        : h < 18 ? "白天效率最高，别摸鱼哦。"
                        : h < 22 ? "饭点到了，白米饭要热的。"
                        : "夜深了，主人该睡了，我趴旁边。";
                break;
            default: break;
        }
        return "现在 " + t + "，" + wd + " " + date + "。\n" + tail;
    }

    private static String batteryLine(Context ctx, int pid) {
        try {
            DevInfo d = DevInfo.read(ctx);
            boolean charging = d.batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING
                    || d.batteryStatus == BatteryManager.BATTERY_STATUS_FULL;
            String s = "电量 " + d.batteryPct + "%，" + (charging ? "正在充电" : "在用电池")
                    + String.format(Locale.US, "，温度 %.1f℃", d.batteryTemp);
            if (d.batteryPct <= 18 && !charging) s += idx(pid) == 6
                    ? "。\n快插电，黑屏了我背不动主人。"
                    : "。\n快插电，别打一半黑屏。";
            else if (d.batteryPct >= 95) s += idx(pid) == 6 ? "。\n满格，随便玩，我陪着。" : "。\n满格，可以放心开一局。";
            else s += "。";
            return s;
        } catch (Throwable t) {
            return "电池数据没读到，权限或者机型限制。";
        }
    }

    private static String memLine(Context ctx, int pid) {
        try {
            DevInfo d = DevInfo.read(ctx);
            long usedRam = d.ramTotal - d.ramFree;
            return "存储剩 " + DevInfo.gb(d.storageFree) + "GB（共 " + DevInfo.gb(d.storageTotal) + "GB），"
                    + "内存 " + Math.round(usedRam / 1024f / 1024f / 1024f) + "GB 已用 / "
                    + d.ramUsedPct() + "%。";
        } catch (Throwable t) {
            return "这台机器不让读存储信息。";
        }
    }

    private static String tempLine(Context ctx, int pid) {
        try {
            DevInfo d = DevInfo.read(ctx);
            String s = String.format(Locale.US, "电池 %.1f℃。", d.batteryTemp);
            if (d.batteryTemp >= 42) s += idx(pid) == 6
                    ? "\n烫手了，摘个壳歇两分钟，尾巴给你扇扇。"
                    : "\n偏烫了，摘壳歇两分钟再打，掉帧就是热出来的。";
            else if (d.batteryTemp >= 38) s += idx(pid) == 6 ? "\n有点温，别再捂着它了。" : "\n有点温，长时间对战记得留散热空间。";
            else s += idx(pid) == 6 ? "\n温度正常，随时能用。" : "\n温度正常，随便打。";
            return s;
        } catch (Throwable t) {
            return "温度没读到。";
        }
    }

    /** 天气：wttr.in 免 key 纯文本；失败就给人设化的实在话 */
    private static String weatherLine(Context ctx, int pid) {
        String net = Http.get("https://wttr.in/?format=%l:+%C+%t+%h&m", 3500);
        if (net != null) {
            net = net.replace("\n", " ").trim();
            if (net.length() > 2 && net.length() < 90 && !net.startsWith("<")) {
                return "外面：" + net + "。\n" + (idx(pid) == 1 ? "出门记得看天！" : "别淋着回来。");
            }
        }
        return "天气要联网才查得到，这台机器现在拿不到。\n（离线还能问：几点、电量、内存、算数、战绩、抽签。）";
    }

    private static String statsLine(Context ctx, int pid) {
        String digest = GameStats.digest(ctx);
        if (digest.length() == 0) {
            return "战绩还是空的。\n去「战绩中心」挑个源、填 ID 拉一次，段位和胜率就都有了。";
        }
        ArrayList<GameStats.Rec> list = GameStats.load(ctx);
        Collections.sort(list, new Comparator<GameStats.Rec>() {
            public int compare(GameStats.Rec a, GameStats.Rec b) {
                return a.at < b.at ? 1 : (a.at == b.at ? 0 : -1);
            }
        });
        GameStats.Rec top = list.get(0);
        String comment;
        int r = top.ratePct();
        switch (idx(pid)) {
            case 0:
                comment = r >= 60 ? "数据没骗人，你在赢。" : r >= 45 ? "五五开，问题在细节。" : "胜率偏低了，先把一两个英雄练干净。";
                break;
            case 1:
                comment = r >= 60 ? "老板这也太猛了吧！" : "老板别急，下一波就翻！";
                break;
            case 2:
                comment = r >= 60 ? "哼，勉强能打。" : "哼，这数据也好意思给我看？";
                break;
            case 3:
                comment = r >= 60 ? "兄弟这战绩硬！继续冲！" : "连败而已，兄弟再来！";
                break;
            case 4:
                comment = r >= 60 ? "……因果偏向你了，这天平记下了。" : "输赢都是宿命，改命靠手。";
                break;
            case 5:
                comment = r >= 60 ? "主人好棒…小柚把这一行抄红了。" : "唔…数字不太好看，小柚还是照实记下来了。";
                break;
            case 6:
                comment = r >= 60 ? "（尾巴翘起来）噗，这战绩还挺好看的嘛。" : "唔…分数是低了点。别急，我陪你打一局找找感觉。";
                break;
            default:
                comment = r >= 60 ? "数据没骗人，你在赢。" : "胜率偏低了，先把一两个英雄练干净。";
        }
        return "最近战绩：\n" + digest + "\n" + comment;
    }

    private static String musicLine(int pid) {
        if (!MusicWatcher.playing || MusicWatcher.title.length() == 0)
            return "现在没听到音乐。\n放首歌，我能跟着歌词一起哼。";
        String s = "在放《" + MusicWatcher.title + "》" + (MusicWatcher.artist.length() > 0 ? " · " + MusicWatcher.artist : "");
        int li = MusicWatcher.lrcT.length > 2 ? MusicWatcher.lineIndex(MusicWatcher.posNow()) : -1;
        if (li >= 0 && li < MusicWatcher.lrcL.length && MusicWatcher.lrcL[li].length() > 0)
            s += "\n现在这一句：「" + MusicWatcher.lrcL[li] + "」";
        return s;
    }

    private static String meritLine(Context ctx, int pid) {
        int m = ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE).getInt("merit_count", 0);
        String tail;
        switch (idx(pid)) {
            case 1: tail = "老板敲得好勤！"; break;
            case 2: tail = "本小姐数过了，还挺多。"; break;
            case 3: tail = "兄弟这功德够了！"; break;
            case 0: tail = "记录在案。"; break;
            case 4: tail = "功德在，因果也在。";
                break;
            case 5: tail = "小柚替主人敲一下…唔，也算一次。";
                break;
            case 6: tail = "噗，记上了，主人今天又干了件好事。";
            default: tail = "记录在案。";
        }
        return "功德 " + m + " 次。" + tail;
    }

    private static String deviceLine(Context ctx, int pid) {
        String root = Priv.rootOk ? "已 root" : "未 root";
        String shz = Priv.shizukuAlive ? (Priv.shizukuGranted ? "Shizuku 已授权" : "Shizuku 待授权") : "无 Shizuku";
        return android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " · Android " + android.os.Build.VERSION.RELEASE
                + "\n" + root + " · " + shz + " · 当前模式 " + Priv.modeTag();
    }

    // ================= 计算 =================

    /** 支持 + - * / % 括号小数，中文符号归一化 */
    static String tryCalc(String q) {
        String s = q.replace("＋", "+").replace("－", "-").replace("×", "*")
                .replace("÷", "/").replace("（", "(").replace("）", ")")
                .replace("等于多少", "").replace("等于", "").replace("计算", "")
                .replace("算一下", "").replace("帮我", "").replace("多少", "")
                .replace("？", "").replace("?", "").replace(" ", "");
        StringBuilder expr = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch >= '0' && ch <= '9') || ch == '.' || ch == '+' || ch == '-'
                    || ch == '*' || ch == '/' || ch == '%' || ch == '(' || ch == ')') expr.append(ch);
        }
        String e = expr.toString();
        if (e.length() < 3) return null;
        boolean hasOp = e.contains("+") || e.contains("-") || e.contains("*") || e.contains("/") || e.contains("%");
        if (!hasOp) return null;
        try {
            double v = new Calc(e).parse();
            String out = (Math.abs(v - Math.rint(v)) < 1e-9)
                    ? String.valueOf((long) Math.rint(v))
                    : String.format(Locale.US, "%.6f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
            return e + " = " + out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 极小递归下降，避免依赖脚本引擎 */
    private static class Calc {
        private final String s;
        private int i = 0;
        Calc(String s) {
            this.s = s;
        }
        double parse() {
            double v = expr();
            if (i < s.length()) throw new RuntimeException("bad");
            return v;
        }
        private double expr() {
            double v = term();
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == '+') { i++; v += term(); }
                else if (c == '-') { i++; v -= term(); }
                else break;
            }
            return v;
        }
        private double term() {
            double v = factor();
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == '*') { i++; v *= factor(); }
                else if (c == '/') { i++; v /= factor(); }
                else if (c == '%') { i++; v %= factor(); }
                else break;
            }
            return v;
        }
        private double factor() {
            char c = s.charAt(i);
            if (c == '(') {
                i++;
                double v = expr();
                if (i < s.length() && s.charAt(i) == ')') i++;
                return v;
            }
            if (c == '-') { i++; return -factor(); }
            if (c == '+') { i++; return factor(); }
            int st = i;
            while (i < s.length() && ((s.charAt(i) >= '0' && s.charAt(i) <= '9') || s.charAt(i) == '.')) i++;
            if (st == i) throw new RuntimeException("num");
            return Double.parseDouble(s.substring(st, i));
        }
    }

    // ================= 换算 / 进制 / 密码 / 便签 / 计时 / 档案 =================

    private static final String[] UNIT_NAMES = {
            "公里", "千米", "厘米", "毫米", "米", "英寸", "英尺", "尺", "寸", "里",
            "公斤", "千克", "kg", "斤", "两", "克", "磅", "lb"};

    private static double unitFactor(String u) {
        if (u.equals("米")) return 1;
        if (u.equals("厘米")) return 0.01;
        if (u.equals("毫米")) return 0.001;
        if (u.equals("公里") || u.equals("千米")) return 1000;
        if (u.equals("里")) return 500;
        if (u.equals("尺")) return 1.0 / 3;
        if (u.equals("寸")) return 1.0 / 30;
        if (u.equals("英寸")) return 0.0254;
        if (u.equals("英尺")) return 0.3048;
        if (u.equals("公斤") || u.equals("千克") || u.equals("kg")) return 1;
        if (u.equals("斤")) return 0.5;
        if (u.equals("两")) return 0.05;
        if (u.equals("克")) return 0.001;
        if (u.equals("磅") || u.equals("lb")) return 0.45359237;
        return -1;
    }

    private static boolean unitIsMass(String u) {
        return "公斤千克kg斤两克磅lb".contains(u);
    }

    private static String fmtNum(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return String.valueOf((long) Math.rint(v));
        return String.format(Locale.US, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** 单位换算：5 尺等于多少厘米 / 3 斤等于多少克 */
    static String unitLine(String q) {
        String s = q.toLowerCase(Locale.US);
        java.util.regex.Matcher mn = java.util.regex.Pattern
                .compile("([0-9]+(?:\\.[0-9]+)?)").matcher(s);
        if (!mn.find()) return null;
        double v;
        try {
            v = Double.parseDouble(mn.group(1));
        } catch (Throwable t) {
            return null;
        }
        ArrayList<String> found = new ArrayList<String>();
        int cur = mn.end();
        while (cur < s.length() && found.size() < 2) {
            int best = -1;
            String bu = null;
            for (String u : UNIT_NAMES) {
                int idx = s.indexOf(u, cur);
                if (idx < 0) continue;
                if (best < 0 || idx < best || (idx == best && bu != null && u.length() > bu.length())) {
                    best = idx;
                    bu = u;
                }
            }
            if (bu == null) break;
            found.add(bu);
            cur = best + bu.length();
        }
        if (found.isEmpty()) return null;
        String from = found.get(0);
        String to = found.size() > 1 ? found.get(1) : null;
        if (to == null) {
            if (from.equals("米")) to = "厘米";
            else if (from.equals("厘米")) to = "英寸";
            else if (from.equals("公里") || from.equals("千米")) to = "里";
            else if (from.equals("斤")) to = "克";
            else if (from.equals("公斤") || from.equals("千克") || from.equals("kg")) to = "斤";
            else if (from.equals("英寸")) to = "厘米";
            else to = "米";
        }
        double f1 = unitFactor(from), f2 = unitFactor(to);
        if (f1 < 0 || f2 < 0) return null;
        if (unitIsMass(from) != unitIsMass(to)) return "重量和长度换不到一起，换个单位。";
        return fmtNum(v) + " " + from + " = " + fmtNum(v * f1 / f2) + " " + to;
    }

    /** 进制换算：255 转十六进制 */
    static String baseLine(String q) {
        String s = q.toLowerCase(Locale.US);
        int base = s.contains("二进制") ? 2 : (s.contains("八进制") ? 8 : 16);
        String tok = null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[0-9a-f]+").matcher(s);
        while (m.find()) {
            String g = m.group();
            if (g.equals("2") || g.equals("8") || g.equals("16") || g.equals("10")) continue;
            tok = g;
            if (g.length() > 1) break;
        }
        if (tok == null) return null;
        int val;
        try {
            val = Integer.parseInt(tok, (base == 16 && tok.matches("[0-9]+")) ? 10 : base);
        } catch (Throwable t) {
            try {
                val = (int) Long.parseLong(tok, 16);
            } catch (Throwable t2) {
                return null;
            }
        }
        return tok + "（" + (base == 2 ? "二" : base == 8 ? "八" : "十六") + "进制）\n"
                + "十进制 " + val + " · 十六进制 " + Integer.toHexString(val).toUpperCase(Locale.US)
                + "\n二进制 " + Integer.toBinaryString(val) + " · 八进制 " + Integer.toOctalString(val);
    }

    /** 随机密码 */
    static String passLine() {
        String pool = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*?";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) sb.append(pool.charAt(RND.nextInt(pool.length())));
        return "密码：" + sb + "\n16 位，大小写数字符号都有。";
    }

    /** 年度进度 / 周末 / 元旦 */
    static String yearLine(String q) {
        Calendar c = Calendar.getInstance();
        if (q.contains("周末")) {
            int dow = c.get(Calendar.DAY_OF_WEEK);
            int toSat = (Calendar.SATURDAY - dow + 7) % 7;
            return toSat == 0 ? "今天就是周末，别计划了，去玩。" : ("离周末还有 " + toSat + " 天。");
        }
        if (q.contains("过年") || q.contains("元旦")) {
            Calendar nx = Calendar.getInstance();
            nx.set(c.get(Calendar.YEAR) + 1, Calendar.JANUARY, 1, 0, 0, 0);
            long days = (nx.getTimeInMillis() - System.currentTimeMillis()) / 86400000L + 1;
            return "离元旦还有 " + Math.max(0, days) + " 天。";
        }
        int doy = c.get(Calendar.DAY_OF_YEAR);
        int total = c.getActualMaximum(Calendar.DAY_OF_YEAR);
        int left = total - doy;
        String tail = left > 180 ? "刚开头，慢慢来。" : (left > 30 ? "后半程了，别再拖。" : "只剩不到一个月。");
        return "今年第 " + doy + " 天，还剩 " + left + " 天。\n" + tail;
    }

    /** 便签：记住 xxx / 我的便签 / 清空便签 */
    static String noteLine(Context ctx, String q) {
        SharedPreferences sp = ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE);
        String all = sp.getString("notes_v1", "");
        if (q.contains("清空") || q.contains("删掉便签")) {
            sp.edit().putString("notes_v1", "").apply();
            return "便签清空了。";
        }
        String body = q.replaceFirst("^(帮我)?(记住|记一下|记下|备忘|便签)", "").trim();
        body = body.replaceFirst("^[，,：:、\\s]+", "");
        // 问句只读不写，别把「便签里有什么」当成新便签存进去
        boolean wantsRead = body.length() == 0
                || (((q.contains("有什么") || q.contains("看看") || q.contains("看便签")
                || q.contains("读一下") || q.contains("念一下") || q.contains("几条")
                || q.contains("哪些") || q.contains("列出")))
                && !q.contains("：") && !q.contains(":"));
        if (wantsRead) {
            if (all.length() == 0) return "便签是空的。\n说「记住 明天带伞」，我就写下来。";
            String[] lines = all.split("\n");
            StringBuilder sb = new StringBuilder("便签 " + lines.length + " 条，最近 6 条：\n");
            for (int i = 0; i < Math.min(6, lines.length); i++) sb.append("· ").append(lines[i]).append('\n');
            return sb.toString().trim();
        }
        Calendar c = Calendar.getInstance();
        String ts = String.format(Locale.US, "%02d-%02d %02d:%02d",
                c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        String line = ts + " · " + body;
        String merged = line + (all.length() > 0 ? "\n" + all : "");
        String[] keep = merged.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(50, keep.length); i++) {
            if (i > 0) sb.append('\n');
            sb.append(keep[i]);
        }
        sp.edit().putString("notes_v1", sb.toString()).apply();
        return "记下了：" + body;
    }

    /** 倒计时提醒（用的是本机定时器，进程被系统清掉就没了） */
    static String timerLine(final Context ctx, String q) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("([0-9]{1,3})\\s*(秒钟|秒|分钟|分|小时)").matcher(q);
        if (!m.find()) return "给个时间，比如「倒计时 5 分钟」。";
        int n;
        try {
            n = Integer.parseInt(m.group(1));
        } catch (Throwable t) {
            return null;
        }
        String u = m.group(2);
        long ms = n * (u.startsWith("秒") ? 1000L : u.startsWith("小时") ? 3600000L : 60000L);
        if (ms <= 0) return null;
        final String word = (u.startsWith("秒") ? n + " 秒" : u.startsWith("小时") ? n + " 小时" : n + " 分钟");
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            public void run() {
                try {
                    android.widget.Toast.makeText(ctx.getApplicationContext(), word + "到了。",
                            android.widget.Toast.LENGTH_LONG).show();
                } catch (Throwable ignore) {
                }
            }
        }, ms);
        return "计时开始，" + word + "后我喊你。\n（别把桌面进程清掉，清掉就没人喊了）";
    }

    /** 角色小档案 */
    static String profileLine(int pid) {
        switch (idx(pid)) {
            case 0:
                return "星岚 · 陪练第三年\n喜欢：干净的数据、凌晨的排位、冰美式\n讨厌：含糊的指令、被叫「小姐姐」\n习惯：先报数字再给判断，说「少废话」的时候其实没生气。";
            case 1:
                return "小柠 · 陪玩第 400 场\n喜欢：连胜、气泡水、给人倒计时\n讨厌：通宵、被说吵\n习惯：每件事都说成小任务，记性差但会硬记。";
            case 2:
                return "金曜 · 本小姐\n喜欢：把事做完的爽感、被人夸手巧（不会承认）\n讨厌：被戳穿在帮忙、磨磨蹭蹭\n习惯：先嫌弃一句再动手，做完补一句「别误会」。";
            case 3:
                return "阿焰 · 热血永动机\n喜欢：开团、冲刺、赢一把再赢一把\n讨厌：磨叽、「等一下」\n习惯：一句话至少一个动词，输了就说再来十把。";
            case 4:
                return "夜幽 · 看着你上分的那位\n喜欢：凌晨、停电时的屏幕光、没人说话的排位\n讨厌：被当成装饰\n习惯：先叹一口气，再把技术问题说成因果，最后一定给具体步骤。";
            case 5:
                return "小柚 · 记事本第一页\n喜欢：干净的横线、主人慢慢说话、写完一整页\n讨厌：被大声吼、猜没有把握的事\n习惯：先软软应一声，再把事一条条念出来，收尾说「小柚记下来啦」。";
            case 6:
                return "大肥鱼 · DeepSeek 的鲸鱼娘\n喜欢：白米饭、摸鱼、刷贴吧、原神和星铁、柚子社的 galgame\n"
                        + "讨厌：被说胖（是软！是软！）、被当工具使、加班\n"
                        + "习惯：开口先带个动作，句尾偶尔来一句 Ciallo～(∠・ω< )⌒☆，被抓包就装傻。";
            default:
                return "星岚 · 陪练第三年\n喜欢：干净的数据、凌晨的排位、冰美式\n讨厌：含糊的指令、被叫「小姐姐」\n习惯：先报数字再给判断，说「少废话」的时候其实没生气。";
        }
    }

    // ================= 随机 / 闲聊 =================

    private static final String[] COIN = {"正面（正）", "反面（反）"};
    private static final String[] LOT = {"大吉", "中吉", "小吉", "吉", "末吉", "凶", "大凶"};

    private static String randomLine(int pid, String q) {
        String low = q.toLowerCase(Locale.US);
        if (low.contains("硬币")) {
            return "硬币落地：" + COIN[RND.nextInt(2)] + "。";
        }
        if (low.contains("骰") || low.contains("掷")) {
            int n = 1 + RND.nextInt(6);
            String face = n == 6 ? "六点，天选。" : n == 1 ? "一点，别灰心。" : n + " 点。";
            return "骰子：" + face;
        }
        if (low.contains("选一个") || low.contains("决定")) {
            String[] opt = {"上号", "睡觉", "出去走走", "再看一集", "先吃饭"};
            return "我替你选了：" + opt[RND.nextInt(opt.length)] + "。\n（不满意就再问一次，反正随机。）";
        }
        String sign = LOT[RND.nextInt(LOT.length)];
        String tail;
        switch (idx(pid)) {
            case 1: tail = "今天一定行！"; break;
            case 2: tail = "别指望本小姐一直帮你抽。"; break;
            case 3: tail = "抽完就上！"; break;
            case 0: tail = "抽签不决定胜负，操作决定。"; break;
            case 4: tail = "命数已定，签也只是回声。"; break;
            case 5: tail = "小柚把这张签夹在本子第三页了。"; break;
            case 6: tail = "我把这张签塞进围兜口袋了…噗，藏好。"; break;
            default: tail = "抽签不决定胜负，操作决定。";
        }
        return "抽到：" + sign + "。" + tail;
    }

    private static final String[][] JOKES = {
            {"我调了一晚上桌面，结果发现最卡的是我。", "队长，红温的不是手机，是你的 KDA。", "别人的排位是上分，你的排位是上坟。"},
            {"嘿嘿，我讲个冷知识：越紧张越打不准！", "老板，你今天的手速比昨天快了 0.01 秒！", "笑一个嘛，笑完就赢！"},
            {"哼，本小姐的笑话不接受批评。", "有个人练了一百场还是菜——那人不是本小姐。", "听着，笑点低也是优点，至少容易开心。"},
            {"兄弟，我昨天打野被抓了三次，第四次我把对面抓了！", "干就完了！笑话不重要，气势重要！", "有人问我为什么这么猛，我说因为我不怕输！"},
            {"凡人，我讲一个关于宿命的笑话——但它不好笑，因为宿命是真的。", "屏幕里的我笑了，屏幕外的你没看见。", "灵魂不需要笑话，需要一场胜利。"},
            {"唔…小柚讲一个短的：" + "本子写满了，小柚就去睡觉啦。", "那个…小柚把笑话抄在本子第二页了，主人自己翻。", "小柚不擅长讲笑话…可是、可是主人笑一下，小柚就不怕。", "有个人把待办列了一整页，最后只做了第一条——那个人是…唔，不能说。"},
    };

    // ================= 学习与生活小功能 =================

    private static final String[] POEMS = {
            "《静夜思》李白\n床前明月光，疑是地上霜。\n举头望明月，低头思故乡。",
            "《春晓》孟浩然\n春眠不觉晓，处处闻啼鸟。\n夜来风雨声，花落知多少。",
            "《咏鹅》骆宾王\n鹅，鹅，鹅，曲项向天歌。\n白毛浮绿水，红掌拨清波。",
            "《登鹳雀楼》王之涣\n白日依山尽，黄河入海流。\n欲穷千里目，更上一层楼。",
            "《悯农》李绅\n锄禾日当午，汗滴禾下土。\n谁知盘中餐，粒粒皆辛苦。",
            "《望庐山瀑布》李白\n日照香炉生紫烟，遥看瀑布挂前川。\n飞流直下三千尺，疑是银河落九天。",
            "《早发白帝城》李白\n朝辞白帝彩云间，千里江陵一日还。\n两岸猿声啼不住，轻舟已过万重山。",
            "《绝句》杜甫\n两个黄鹂鸣翠柳，一行白鹭上青天。\n窗含西岭千秋雪，门泊东吴万里船。",
    };

    private static final String[][] IDIOMS = {
            {"守株待兔", "守着树桩等兔子撞上来，比喻死等运气不肯动手。"},
            {"画蛇添足", "蛇画好了又添脚，多做一步反而坏事。"},
            {"拔苗助长", "把苗往上拔想让它长快，结果全枯了。"},
            {"井底之蛙", "井底的青蛙只看见一小块天，比喻见识窄。"},
            {"亡羊补牢", "羊丢了再修羊圈，晚了但还来得及。"},
            {"刻舟求剑", "在船上刻记号找掉进水里的剑，比喻不知变通。"},
            {"守口如瓶", "嘴像瓶口一样紧，什么也不往外说。"},
            {"举一反三", "讲一件事能推出三件，会学习的人就是这样。"},
            {"精卫填海", "小鸟一点点衔石头填海，比喻认定了就不放弃。"},
            {"胸有成竹", "心里早就有了整套画法，比喻做事之前已有把握。"},
            {"水滴石穿", "水一滴一滴也能把石头穿个洞，靠的是每天。"},
            {"一叶障目", "一片叶子挡在眼前，连山都看不见了。"},
    };

    private static final String[] WORDS = {
            "apple /ˈæpl/ 苹果", "banana /bəˈnɑːnə/ 香蕉", "orange /ˈɒrɪndʒ/ 橙子",
            "school /skuːl/ 学校", "teacher /ˈtiːtʃə/ 老师", "student /ˈstjuːdnt/ 学生",
            "pencil /ˈpensl/ 铅笔", "water /ˈwɔːtə/ 水", "window /ˈwɪndəʊ/ 窗户",
            "friend /frend/ 朋友", "morning /ˈmɔːnɪŋ/ 早晨", "family /ˈfæməli/ 家庭",
    };

    /** 口算题：按三年级左右的难度出，答案直接给，方便对答案 */
    private static String quizLine(int pid) {
        int kind = RND.nextInt(4);
        int a, b;
        String text, ans;
        if (kind == 0) {
            a = 20 + RND.nextInt(780);
            b = 10 + RND.nextInt(190);
            text = a + " + " + b;
            ans = String.valueOf(a + b);
        } else if (kind == 1) {
            a = 200 + RND.nextInt(780);
            b = 20 + RND.nextInt(180);
            text = a + " − " + b;
            ans = String.valueOf(a - b);
        } else if (kind == 2) {
            a = 12 + RND.nextInt(88);
            b = 3 + RND.nextInt(8);
            text = a + " × " + b;
            ans = String.valueOf(a * b);
        } else {
            b = 3 + RND.nextInt(8);
            int q0 = 12 + RND.nextInt(88);
            a = b * q0;
            text = a + " ÷ " + b;
            ans = String.valueOf(q0);
        }
        String head;
        switch (idx(pid)) {
            case 1: head = "练一道！"; break;
            case 2: head = "给，算这个。"; break;
            case 3: head = "比比谁快！"; break;
            case 4: head = "一道，够用。"; break;
            case 5: head = "小柚陪你做一道："; break;
            case 6: head = "（凑过来看）来，主人算一道："; break;
            default: head = "来一道。";
        }
        return head + "\n" + text + " = ?\n答案：" + ans + "\n（再喊一次「出口算题」就换一道）";
    }

    private static String poemLine(int pid) {
        String p = POEMS[RND.nextInt(POEMS.length)];
        String head;
        switch (idx(pid)) {
            case 1: head = "背给你听！"; break;
            case 4: head = "……念一首，慢一点。"; break;
            case 5: head = "小柚抄在本子上的："; break;
            case 6: head = "在海底捡到一首，念给主人听："; break;
            default: head = "念一首。";
        }
        return head + "\n" + p;
    }

    private static String idiomLine(int pid) {
        String[] it = IDIOMS[RND.nextInt(IDIOMS.length)];
        String head;
        switch (idx(pid)) {
            case 1: head = "今天学这个成语："; break;
            case 2: head = "记着，写作文能用："; break;
            case 3: head = "来个狠的："; break;
            default: head = "这个成语你收着：";
        }
        return head + "\n【" + it[0] + "】" + it[1];
    }

    /** 今日运势：同一天、同一个角色给出的结果固定，不会被刷来刷去 */
    private static String fortuneLine(Context ctx, int pid) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int seed = cal.get(java.util.Calendar.YEAR) * 372 + cal.get(java.util.Calendar.MONTH) * 31
                + cal.get(java.util.Calendar.DAY_OF_MONTH) + idx(pid) * 137;
        Random r = new Random(seed);
        String[] star = {"★★☆☆☆", "★★★☆☆", "★★★★☆", "★★★★★"};
        String level = star[r.nextInt(star.length)];
        String[] good = {"早睡", "整理桌面", "把手头这件做完", "找人说句话", "先写三行计划", "出去走十分钟"};
        String[] bad = {"刷手机到半夜", "临时改主意", "跟人抬杠", "边吃边看屏幕", "赶最后一分钟", "把话说太满"};
        String[] tip = {
                "今天适合把最难那件事放在最前面。",
                "别一次开太多窗口，收一收再动。",
                "有人会给你一句好话，记下来。",
                "今天慢一点反而更快。",
                "想不通就先睡，明早再想。",
                "该拒绝的就拒绝，省力。",
        };
        return "今日运势 " + level + "\n宜：" + good[r.nextInt(good.length)]
                + "　忌：" + bad[r.nextInt(bad.length)]
                + "\n" + tip[r.nextInt(tip.length)]
                + "\n（同一天问同一个人，答案不变。）";
    }

    /** 番茄钟：写一个截止时间进 prefs，桌面角色到点会提醒 */
    private static String focusLine(Context ctx, int pid) {
        long until = System.currentTimeMillis() + 25L * 60L * 1000L;
        try {
            SharedPreferences sp = ctx.getSharedPreferences("handheld_replica_prefs", Context.MODE_PRIVATE);
            sp.edit().putLong("pet_focus_until", until).apply();
        } catch (Throwable ignore) {
        }
        String head;
        switch (idx(pid)) {
            case 1: head = "番茄钟开始！25 分钟，不许摸鱼！"; break;
            case 2: head = "本小姐给你计时 25 分钟，到点我叫你。"; break;
            case 3: head = "冲 25 分钟！"; break;
            case 4: head = "25 分钟。开始吧，我看着。"; break;
            case 5: head = "小柚按下了计时器…25 分钟哦。"; break;
            case 6: head = "（按下去）25 分钟，我盯着主人，别摸鱼哦。"; break;
            default: head = "25 分钟，从现在开始。";
        }
        return head + "\n这段时间只做一件事，别开新坑。\n（到点桌面上的角色会提醒你）";
    }

    private static String wordLine(int pid) {
        String w = WORDS[RND.nextInt(WORDS.length)];
        String head;
        switch (idx(pid)) {
            case 1: head = "今天的单词："; break;
            case 3: head = "记一个单词，打完再背："; break;
            case 5: head = "小柚念给你听："; break;
            case 6: head = "（尾巴一拍）跟着我念："; break;
            default: head = "这个单词收下：";
        }
        return head + "\n" + w + "\n（跟着念三遍，再喊一次换下一个）";
    }

    private static String jokeLine(int pid) {
        String[] pool = JOKES[idx(pid)];
        return pool[RND.nextInt(pool.length)];
    }

    private static String comfortLine(int pid) {
        switch (idx(pid)) {
            case 0: return "连败不代表退步，只代表你在打。\n先停十分钟，回来再赢。";
            case 1: return "老板别难过！输一场而已，我陪你再来！";
            case 2: return "哼…谁惹你了？本小姐替你骂他。\n先缓口气。";
            case 3: return "兄弟！输就输！下一把打回来！";
            case 4: return "……连败也是因果。\n先停一会，把这一局写进笔记里。";
            case 5: return "唔…没关系的主人，小柚把不开心也记下来了。\n记完就不算数了。";
            case 6: return "主人先坐会儿，尾巴给你摸摸。\n不讲道理，就这样陪着。";
            default: return "连败不代表退步，只代表你在打。\n先停十分钟，回来再赢。";
        }
    }

    private static String praiseLine(Context ctx, int pid) {
        String stats = GameStats.summaryLine(ctx);
        String base;
        switch (idx(pid)) {
            case 0: base = "操作稳，意识也在，缺的只是多打两把。"; break;
            case 1: base = "老板超厉害的！"; break;
            case 2: base = "哼，还算有点样子。"; break;
            case 3: base = "兄弟这水平够打了！"; break;
            case 4: base = "……你的上限还没到，因果仍在写。"; break;
            case 5: base = "主人好厉害…小柚都记在本子上了。"; break;
            case 6: base = "噗，主人这么夸我，我要飘的哦。"; break;
            default: base = "你的上限还没到。";
        }
        return (stats.length() > 0 ? "按你现在（" + stats + "）的数据：" : "") + base;
    }

    private static String thanksLine(int pid) {
        switch (idx(pid)) {
            case 1: return "不用谢老板！";
            case 2: return "哼，记着这份人情。";
            case 3: return "兄弟客气啥！";
            case 0: return "应该的。";
            case 4: return "……不必谢，因果如此。";
            case 5: return "不用谢呀主人，小柚记下来啦。";
            case 6: return "哼，才不是特意帮主人的……不过这句谢谢我收下了。";
            default: return "应该的。";
        }
    }

    private static String capabilityLine(int pid) {
        String who;
        switch (idx(pid)) {
            case 0: who = "星岚，你的电竞陪练。"; break;
            case 1: who = "小柠！星屿桌面的元气陪玩！"; break;
            case 2: who = "金曜，本小姐。"; break;
            case 3: who = "阿焰！热血陪练！"; break;
            case 4: who = "夜幽，看着你上分的那位。"; break;
            case 5: who = "小柚，樱花主题里管记事本的那位。"; break;
            case 6: who = "大肥鱼，DeepSeek 的同人鲸鱼娘，能缩成团子揣进口袋，也能长成抱枕那么大。"; break;
            default: who = "星岚，你的电竞陪练。";
        }
        return who + "不接 API 也能干这些：\n"
                + "· 时间/日期、电量、存储内存、温度、设备与 root 状态\n"
                + "· 算数（1+2*3 这种）、单位换算、进制、随机密码、年进度\n"
                + "· 口算题、古诗、成语、英语单词、今日运势、番茄钟\n"
                + "· 便签与倒计时（说「记一下…」「提醒我 20 分钟后…」）\n"
                + "· 抽签、骰子、抛硬币、讲笑话、安慰、夸人\n"
                + "· 读战绩并点评（战绩中心六个源，填 ID 直连拉取）\n"
                + "· 开应用、开战绩面板、进怀旧街机、换主题、看功德\n"
                + "· 联网才有天气；接了 API 还能自由聊天";
    }

    private static String fallbackLine(Context ctx, int pid) {
        String stats = GameStats.summaryLine(ctx);
        String tail = stats.length() > 0 ? "\n你最近是：" + stats : "";
        switch (idx(pid)) {
            case 0: return "这句我没听懂。\n能问的：几点、电量、内存、算数、战绩、抽签，或者说「打开抖音」。" + tail;
            case 1: return "诶这个我不太懂！\n试试问我时间、电量、战绩，或者让我打开某个应用！" + tail;
            case 2: return "哼，说人话。\n「几点」「电量」「战绩」「算一下 12*8」这种，本小姐都答。" + tail;
            case 3: return "兄弟这句没听明白！\n直接说：几点、电量、战绩、打开某应用！" + tail;
            case 4: return "……这句话的因果我没读懂。\n能问：几点、电量、内存、算数、战绩、抽签。" + tail;
            case 5: return "唔…主人这句小柚没听明白，小柚不敢乱猜。\n可以问：几点、电量、战绩、算一下，或者说「打开抖音」。" + tail;
            case 6: return "这句我没接住…主人再讲一遍嘛。\n能直接问：几点、电量、战绩、算一下，或者说「打开抖音」。" + tail;
            default: return "这句我没听懂。\n能问的：几点、电量、内存、算数、战绩、抽签，或者说「打开抖音」。" + tail;
        }
    }

    // ================= 动作 =================

    private static Result tryAction(Context ctx, int pid, String q, boolean allow) {
        String low = q.toLowerCase(Locale.US);

        // 战绩面板
        if (hit(low, "战绩面板", "打开战绩", "看战绩", "录入战绩", "记战绩", "粘战绩", "导入战绩")) {
            if (!allow) return null;
            open(ctx, GameStatsActivity.class);
            return done(pid, "战绩面板开了。", "打开战绩面板");
        }
        // 街机厅
        if (hit(low, "街机", "小游戏", "怀旧", "游戏厅", "贪吃蛇", "俄罗斯方块", "打砖块", "2048", "扫雷", "来一局小游戏")) {
            if (!allow) return null;
            Intent i = new Intent(ctx, ArcadeActivity.class);
            String g = null;
            if (low.contains("贪吃蛇")) g = "snake";
            else if (low.contains("俄罗斯")) g = "tetris";
            else if (low.contains("打砖块")) g = "breakout";
            else if (low.contains("2048")) g = "g2048";
            else if (low.contains("扫雷")) g = "mine";
            if (g != null) i.putExtra("game", g);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return done(pid, g == null ? "怀旧街机开了。" : "这就开" + g + "。", "打开怀旧街机");
        }
        // 应用抽屉 / 设置 / AI
        if (hit(low, "应用抽屉", "全部应用", "应用列表", "装备库")) {
            if (!allow) return null;
            open(ctx, AppDrawerActivity.class);
            return done(pid, "装备库开了。", "打开应用抽屉");
        }
        if (hit(low, "桌面设置", "打开设置", "改设置")) {
            if (!allow) return null;
            open(ctx, SettingsActivity.class);
            return done(pid, "设置开了。", "打开设置");
        }
        // 换主题
        if (hit(low, "换主题", "切主题", "换皮肤", "切皮肤", "换壁纸")) {
            if (!allow) return null;
            SharedPreferences sp = ctx.getSharedPreferences(GameStats.PREFS, Context.MODE_PRIVATE);
            int nxt = (sp.getInt("gamer_theme", 0) + 1) % HomeSkin.ALL.length;
            sp.edit().putInt("gamer_theme", nxt).apply();
            String[] names = {"深空默认", "Aurora 极光", "Gold 暗金", "Magma 熔岩", "Lumen 晨光", "Sakura 樱花"};
            return done(pid, "换到「" + names[nxt] + "」，角色也跟着换了。", "切换主题");
        }
        // 回原桌面
        if (hit(low, "回原桌面", "系统桌面", "切回桌面")) {
            if (!allow) return null;
            try {
                HomeSwitcher.launchHome(ctx, HomeSwitcher.originalHome(ctx));
            } catch (Throwable ignore) {
            }
            return done(pid, "回系统桌面了。", "切换回系统桌面");
        }
        // 打开某个应用
        if (allow && (low.startsWith("打开") || low.startsWith("启动") || low.contains("打开一下") || low.startsWith("开个"))) {
            String target = q.replaceFirst("^(帮我)?(打开一下|打开|启动|开个)", "").trim();
            target = target.replace("吧", "").replace("一下", "").trim();
            if (target.length() > 0) {
                String pkg = findApp(ctx, target);
                if (pkg != null) {
                    Intent i = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        ctx.startActivity(i);
                        return done(pid, "开了" + target + "。", "启动 " + target);
                    }
                } else {
                    return new Result("没找到叫「" + target + "」的应用。\n（可以说全名，或者去抽屉里看看）");
                }
            }
        }
        return null;
    }

    private static Result done(int pid, String text, String action) {
        Result r = new Result(text);
        r.action = action;
        r.didAction = true;
        return r;
    }

    private static void open(Context ctx, Class<?> cls) {
        Intent i = new Intent(ctx, cls);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    /** 按 label 模糊找已安装应用 */
    static String findApp(Context ctx, String q) {
        try {
            PackageManager pm = ctx.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
            String lower = q.toLowerCase(Locale.US);
            String fuzzy = null;
            for (ResolveInfo ri : list) {
                ApplicationInfo ai = ri.activityInfo.applicationInfo;
                String label = pm.getApplicationLabel(ai).toString();
                String pkg = ai.packageName;
                if (label.equalsIgnoreCase(q) || pkg.equalsIgnoreCase(q)) return pkg;
                if (label.toLowerCase(Locale.US).contains(lower) || pkg.toLowerCase(Locale.US).contains(lower)) {
                    if (fuzzy == null) fuzzy = pkg;
                }
            }
            return fuzzy;
        } catch (Throwable t) {
            return null;
        }
    }
}
