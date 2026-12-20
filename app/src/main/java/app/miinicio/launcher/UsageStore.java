package app.miinicio.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Screen time per day and per app, and a short activity log (apps opened, closed, blocked).
 * Kept on the phone only, for the last two weeks.
 */
final class UsageStore {
    private static final String FILE = "uso";
    private static final String TOTAL = "t|";
    private static final String APP = "a|";
    private static final String LOG = "l|";
    private static final String LAST_DAY = "last_day";
    private static final int KEEP_DAYS = 14;
    private static final int MAX_LOG_LINES = 200;

    private static UsageStore instance;
    private final SharedPreferences sp;

    static synchronized UsageStore get(Context c) {
        if (instance == null) instance = new UsageStore(c.getApplicationContext());
        return instance;
    }

    private UsageStore(Context c) {
        sp = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static String dayKey(long millis) {
        return new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date(millis));
    }

    /** Day keys of the last n days, oldest first, ending today. */
    static String[] lastDayKeys(long now, int n) {
        String[] out = new String[n];
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, -(n - 1));
        for (int i = 0; i < n; i++) {
            out[i] = dayKey(c.getTimeInMillis());
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        return out;
    }

    synchronized void add(long now, String pkg, long ms) {
        if (ms <= 0) return;
        String day = dayKey(now);
        SharedPreferences.Editor e = sp.edit();
        e.putLong(TOTAL + day, total(day) + ms);
        if (pkg != null) {
            String k = APP + day + "|" + pkg;
            e.putLong(k, sp.getLong(k, 0) + ms);
        }
        if (!day.equals(sp.getString(LAST_DAY, ""))) {
            prune(e, now);
            e.putString(LAST_DAY, day);
        }
        e.apply();
    }

    long total(String day) {
        return sp.getLong(TOTAL + day, 0);
    }

    /** Time per package on that day, most used first. */
    List<Map.Entry<String, Long>> apps(String day) {
        String prefix = APP + day + "|";
        Map<String, Long> m = new HashMap<>();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (e.getKey().startsWith(prefix) && e.getValue() instanceof Long) {
                m.put(e.getKey().substring(prefix.length()), (Long) e.getValue());
            }
        }
        List<Map.Entry<String, Long>> list = new ArrayList<>(m.entrySet());
        Collections.sort(list, (a, b) -> Long.compare(b.getValue(), a.getValue()));
        return list;
    }

    synchronized void log(long now, String text) {
        String key = LOG + dayKey(now);
        String time = new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(now));
        String old = sp.getString(key, "");
        String all = old + time + "\t" + text.replace('\n', ' ') + "\n";
        String[] lines = all.split("\n");
        if (lines.length > MAX_LOG_LINES) {
            StringBuilder sb = new StringBuilder();
            for (int i = lines.length - MAX_LOG_LINES; i < lines.length; i++) sb.append(lines[i]).append('\n');
            all = sb.toString();
        }
        sp.edit().putString(key, all).apply();
    }

    /** That day's log, newest first: each entry is {time, text}. */
    List<String[]> logFor(String day) {
        String raw = sp.getString(LOG + day, "");
        List<String[]> out = new ArrayList<>();
        for (String line : raw.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0) out.add(new String[]{line.substring(0, tab), line.substring(tab + 1)});
        }
        Collections.reverse(out);
        return out;
    }

    private void prune(SharedPreferences.Editor e, long now) {
        String oldest = lastDayKeys(now, KEEP_DAYS)[0];
        for (String k : sp.getAll().keySet()) {
            String[] parts = k.split("\\|");
            if (parts.length >= 2 && parts[1].length() == 8 && parts[1].compareTo(oldest) < 0) e.remove(k);
        }
    }
}
