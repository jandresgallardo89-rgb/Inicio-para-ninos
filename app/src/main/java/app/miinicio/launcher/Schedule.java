package app.miinicio.launcher;

import android.content.Context;
import android.text.format.DateFormat;

import java.util.Calendar;
import java.util.Locale;

/** When the child may use the phone: allowed hours and days, plus the daily time limit. */
final class Schedule {
    enum State { OK, OUTSIDE_SCHEDULE, LIMIT_REACHED }

    static final String[] DAY_LETTERS = {"L", "M", "X", "J", "V", "S", "D"};
    private static final String[] DAY_NAMES = {"el lunes", "el martes", "el miércoles", "el jueves",
            "el viernes", "el sábado", "el domingo"};

    private Schedule() {
    }

    /** Bit for the calendar's day of week: Monday = bit 0 ... Sunday = bit 6. */
    static int dayIndex(Calendar c) {
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    private static Calendar at(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c;
    }

    private static boolean dayOn(Prefs p, Calendar c) {
        return (p.scheduleDays() & (1 << dayIndex(c))) != 0;
    }

    static boolean withinSchedule(Prefs p, long now) {
        if (!p.scheduleEnabled()) return true;
        Calendar c = at(now);
        int min = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int s = p.scheduleStart(), e = p.scheduleEnd();
        if (s == e) return dayOn(p, c);                       // the whole day
        if (s < e) return dayOn(p, c) && min >= s && min < e;
        // Window crosses midnight (e.g. 18:00 to 01:00): after midnight it belongs to yesterday.
        if (min >= s) return dayOn(p, c);
        if (min < e) {
            Calendar y = (Calendar) c.clone();
            y.add(Calendar.DAY_OF_MONTH, -1);
            return dayOn(p, y);
        }
        return false;
    }

    /** Next moment the allowed hours begin, or -1 if no day is enabled. */
    static long nextAllowedStart(Prefs p, long now) {
        if (!p.scheduleEnabled()) return now;
        if (p.scheduleDays() == 0) return -1;
        for (int d = 0; d <= 7; d++) {
            Calendar day = at(now);
            day.add(Calendar.DAY_OF_MONTH, d);
            day.set(Calendar.HOUR_OF_DAY, p.scheduleStart() / 60);
            day.set(Calendar.MINUTE, p.scheduleStart() % 60);
            day.set(Calendar.SECOND, 0);
            day.set(Calendar.MILLISECOND, 0);
            if (day.getTimeInMillis() > now && dayOn(p, day)) return day.getTimeInMillis();
        }
        return -1;
    }

    /** Time left until the allowed hours end; Long.MAX_VALUE when there is no end in sight. */
    static long msUntilScheduleEnd(Prefs p, long now) {
        if (!p.scheduleEnabled() || p.scheduleStart() == p.scheduleEnd()) return Long.MAX_VALUE;
        if (!withinSchedule(p, now)) return 0;
        Calendar end = at(now);
        end.set(Calendar.HOUR_OF_DAY, p.scheduleEnd() / 60);
        end.set(Calendar.MINUTE, p.scheduleEnd() % 60);
        end.set(Calendar.SECOND, 0);
        end.set(Calendar.MILLISECOND, 0);
        if (end.getTimeInMillis() <= now) end.add(Calendar.DAY_OF_MONTH, 1);
        return end.getTimeInMillis() - now;
    }

    /** Today's allowance in ms (limit plus extra time), or -1 when there is no limit. */
    static long allowanceMs(Prefs p) {
        int m = p.dailyLimitMinutes();
        return m <= 0 ? -1 : (m + p.bonusMinutesToday()) * 60_000L;
    }

    static long remainingMs(Context c, long now) {
        long allowance = allowanceMs(Prefs.get(c));
        if (allowance < 0) return Long.MAX_VALUE;
        return Math.max(0, allowance - UsageStore.get(c).total(UsageStore.dayKey(now)));
    }

    static State state(Context c, long now) {
        Prefs p = Prefs.get(c);
        if (!withinSchedule(p, now)) return State.OUTSIDE_SCHEDULE;
        if (remainingMs(c, now) <= 0) return State.LIMIT_REACHED;
        return State.OK;
    }

    // ---------------------------------------------------------------- wording

    /** "8:00" or "8:00 a. m." following the phone's 12/24-hour setting. */
    static String clock(Context c, int minutesOfDay) {
        int h = minutesOfDay / 60, m = minutesOfDay % 60;
        if (DateFormat.is24HourFormat(c)) return String.format(Locale.ROOT, "%d:%02d", h, m);
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return String.format(Locale.ROOT, "%d:%02d %s", h12, m, h < 12 ? "a. m." : "p. m.");
    }

    /** "hoy a las 8:00", "mañana a las 8:00" or "el lunes a las 8:00". */
    static String when(Context c, long target, long now) {
        if (target < 0) return "cuando un adulto lo permita";
        Calendar t = at(target), n = at(now);
        String time = clock(c, t.get(Calendar.HOUR_OF_DAY) * 60 + t.get(Calendar.MINUTE));
        int days = daysBetween(n, t);
        String article = t.get(Calendar.HOUR_OF_DAY) == 1 ? "a la " : "a las ";
        if (days == 0) return "hoy " + article + time;
        if (days == 1) return "mañana " + article + time;
        return DAY_NAMES[dayIndex(t)] + " " + article + time;
    }

    private static int daysBetween(Calendar a, Calendar b) {
        Calendar x = (Calendar) a.clone(), y = (Calendar) b.clone();
        for (Calendar k : new Calendar[]{x, y}) {
            k.set(Calendar.HOUR_OF_DAY, 12);
            k.set(Calendar.MINUTE, 0);
            k.set(Calendar.SECOND, 0);
            k.set(Calendar.MILLISECOND, 0);
        }
        return (int) Math.round((y.getTimeInMillis() - x.getTimeInMillis()) / 86_400_000.0);
    }

    /** "1 h 05 min", "45 min". */
    static String duration(long ms) {
        long min = Math.max(0, ms) / 60_000;
        if (min < 60) return min + " min";
        long h = min / 60, m = min % 60;
        return m == 0 ? h + " h" : String.format(Locale.ROOT, "%d h %02d min", h, m);
    }

    /** "una hora", "una hora y 30 minutos", "45 minutos", "2 horas" (for the voice). */
    static String spokenDuration(long ms) {
        long min = Math.max(0, ms) / 60_000;
        long h = min / 60, m = min % 60;
        String hours = h == 0 ? "" : h == 1 ? "una hora" : h + " horas";
        String mins = m == 0 ? "" : m == 1 ? "un minuto" : m + " minutos";
        if (hours.isEmpty()) return mins.isEmpty() ? "menos de un minuto" : mins;
        return mins.isEmpty() ? hours : hours + " y " + mins;
    }
}
