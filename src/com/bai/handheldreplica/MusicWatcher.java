package com.bai.handheldreplica;

import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 音乐跟唱：监听系统媒体会话（谁在放歌、放到第几秒），
 * 再按“歌名 + 歌手”去取 LRC 歌词时间轴，供桌面宠物逐句跟唱。
 */
public class MusicWatcher extends NotificationListenerService {

    public static volatile String title = "";
    public static volatile String artist = "";
    public static volatile boolean playing = false;
    public static volatile long posMs = 0;
    public static volatile long stampUptime = 0;
    public static volatile float speed = 1f;
    public static volatile long durMs = 0;
    public static volatile long[] lrcT = new long[0];
    public static volatile String[] lrcL = new String[0];
    public static volatile String lrcKey = "";
    public static volatile long lrcAt = 0;
    public static volatile String lrcState = "空闲";

    private MediaController ctl;
    private MediaController.Callback cb;
    private final Handler h = new Handler(Looper.getMainLooper());
    private String curKey = "";
    private String ctrlPkg = "";
    private static MusicWatcher inst;

    @Override
    public void onListenerConnected() {
        inst = this;
        bind();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null) return;
            android.app.Notification n = sbn.getNotification();
            if (n == null || n.extras == null) return;
            boolean isMedia = n.extras.containsKey("android.mediaSession");
            if (ctl == null || !sbn.getPackageName().equals(ctrlPkg)) bind();
            if (ctl == null && isMedia) {
                CharSequence t = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE);
                CharSequence ar = n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT);
                applyMeta(t == null ? "" : t.toString(), ar == null ? "" : ar.toString());
            }
        } catch (Throwable ignore) {
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (ctl == null) bind();
    }

    private void bind() {
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> list = msm.getActiveSessions(new ComponentName(this, MusicWatcher.class));
            MediaController pick = null;
            for (int i = 0; i < list.size(); i++) {
                PlaybackState st = list.get(i).getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) {
                    pick = list.get(i);
                    break;
                }
            }
            if (pick == null && !list.isEmpty()) pick = list.get(0);
            if (pick != null) attach(pick);
        } catch (Throwable ignore) {
        }
    }

    private void attach(MediaController c) {
        if (ctl != null && cb != null) {
            try {
                ctl.unregisterCallback(cb);
            } catch (Throwable ignore) {
            }
        }
        ctl = c;
        ctrlPkg = c.getPackageName();
        cb = new MediaController.Callback() {
            @Override
            public void onMetadataChanged(MediaMetadata metadata) {
                updateMeta(metadata);
            }

            @Override
            public void onPlaybackStateChanged(PlaybackState state) {
                updateState(state);
            }
        };
        try {
            c.registerCallback(cb, h);
        } catch (Throwable ignore) {
        }
        updateMeta(c.getMetadata());
        updateState(c.getPlaybackState());
    }

    private void updateMeta(MediaMetadata md) {
        if (md == null) return;
        String t = md.getString(MediaMetadata.METADATA_KEY_TITLE);
        String ar = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (t == null) t = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (ar == null) ar = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        durMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        applyMeta(t == null ? "" : t, ar == null ? "" : ar);
    }

    private void applyMeta(String t, String ar) {
        if (t == null) t = "";
        if (ar == null) ar = "";
        title = t;
        artist = ar;
        String key = t + "|" + ar;
        if (t.length() > 0 && !key.equals(curKey)) {
            curKey = key;
            lrcKey = key;
            lrcT = new long[0];
            lrcL = new String[0];
            lrcState = "取歌词中";
            fetchLyric(t, ar, key);
        }
    }

    private void updateState(PlaybackState st) {
        if (st == null) return;
        playing = st.getState() == PlaybackState.STATE_PLAYING;
        posMs = st.getPosition();
        float s = st.getPlaybackSpeed();
        speed = s <= 0f ? 1f : s;
        stampUptime = SystemClock.uptimeMillis();
    }

    /** 当前播放进度（毫秒），播放中按时间外推 */
    public static long posNow() {
        long p = posMs;
        if (playing && stampUptime > 0) {
            long d = Math.max(0, SystemClock.uptimeMillis() - stampUptime);
            p += (long) (d * (speed <= 0f ? 1f : speed));
        }
        return Math.max(0, p);
    }

    /** 当前唱到第几行歌词，取不到返回 -1 */
    public static int lineIndex(long pos) {
        long[] ts = lrcT;
        if (ts == null || ts.length == 0) return -1;
        int lo = 0, hi = ts.length - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) / 2;
            if (ts[mid] <= pos) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans;
    }

    public static boolean enabled(Context c) {
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            return s != null && s.contains(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    public static void testFetch(final String t, final String ar) {
        lrcState = "取歌词中";
        lrcKey = t + "|" + ar;
        fetchLyric(t, ar, lrcKey);
    }

    private static void fetchLyric(final String t, final String ar, final String key) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    setState("取歌词中");
                    String q = URLEncoder.encode((t + " " + ar).trim(), "UTF-8");
                    String search = http("https://music.163.com/api/search/get?s=" + q + "&type=1&limit=5&offset=0");
                    int at = search.indexOf("\"songs\":");
                    String body = at > 0 ? search.substring(at) : search;
                    Matcher m = Pattern.compile("\"id\"\\s*:\\s*(\\d{4,})").matcher(body);
                    ArrayList<String> ids = new ArrayList<String>();
                    while (m.find() && ids.size() < 4) ids.add(m.group(1));
                    if (ids.isEmpty()) {
                        setState("没搜到这首歌");
                        return;
                    }
                    for (int i = 0; i < ids.size(); i++) {
                        String lyr = http("https://music.163.com/api/song/lyric?id=" + ids.get(i) + "&lv=-1&kv=-1&tv=-1");
                        Matcher lm = Pattern.compile("\"lyric\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(lyr);
                        if (!lm.find()) continue;
                        String raw = unescape(lm.group(1));
                        if (raw.length() < 60 || raw.indexOf("\u6682\u65e0\u6b4c\u8bcd") >= 0) continue;
                        int n = parseLrc(raw);
                        if (n < 3) continue;
                        if (!key.equals(lrcKey)) return;
                        lrcAt = System.currentTimeMillis();
                        setState("\u6b4c\u8bcd " + n + " \u53e5");
                        return;
                    }
                    lrcT = new long[0];
                    lrcL = new String[0];
                    setState("\u8fd9\u9996\u6ca1\u627e\u5230\u6b4c\u8bcd");
                } catch (Throwable e) {
                    setState("\u6b4c\u8bcd\u83b7\u53d6\u5931\u8d25");
                }
            }
        }).start();
    }

    private static void setState(String s) {
        lrcState = s;
    }

    private static String http(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0 Safari/537.36");
        c.setRequestProperty("Referer", "https://music.163.com/");
        StringBuilder sb = new StringBuilder();
        if (c.getResponseCode() >= 400) {
            c.disconnect();
            return "";
        }
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        c.disconnect();
        return sb.toString();
    }

    private static String unescape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch != '\\' || i + 1 >= s.length()) {
                sb.append(ch);
                continue;
            }
            char nx = s.charAt(++i);
            switch (nx) {
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u':
                    if (i + 4 < s.length()) {
                        try {
                            sb.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (Throwable ignore) {
                        }
                    }
                    break;
                default: sb.append(nx);
            }
        }
        return sb.toString();
    }

    /** 解析 LRC，解析成功返回句数 */
    private static int parseLrc(String raw) {
        if (raw == null || raw.length() == 0) return 0;
        Pattern p = Pattern.compile("\\[(\\d{1,2}):(\\d{1,2}(?:\\.\\d{1,3})?)\\]");
        String[] lines = raw.split("\n");
        ArrayList<Long> ts = new ArrayList<Long>();
        ArrayList<String> tx = new ArrayList<String>();
        for (int k = 0; k < lines.length; k++) {
            String line = lines[k];
            Matcher m = p.matcher(line);
            ArrayList<Long> stamps = new ArrayList<Long>();
            int last = 0;
            while (m.find()) {
                long mm = Long.parseLong(m.group(1));
                double ss = Double.parseDouble(m.group(2));
                stamps.add((long) (mm * 60000L + ss * 1000.0));
                last = m.end();
            }
            if (stamps.isEmpty()) continue;
            String text = line.substring(Math.min(last, line.length())).trim();
            if (text.length() == 0) continue;
            for (int j = 0; j < stamps.size(); j++) {
                ts.add(stamps.get(j));
                tx.add(text);
            }
        }
        int n = ts.size();
        if (n == 0) return 0;
        long[] a = new long[n];
        String[] b = new String[n];
        // 简单插入排序（歌词行数不多）
        for (int i = 0; i < n; i++) {
            long v = ts.get(i);
            String s = tx.get(i);
            int j = i - 1;
            while (j >= 0 && a[j] > v) {
                a[j + 1] = a[j];
                b[j + 1] = b[j];
                j--;
            }
            a[j + 1] = v;
            b[j + 1] = s;
        }
        lrcT = a;
        lrcL = b;
        return n;
    }
}
