package app.miinicio.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Base64;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Every setting of the launcher. Lives in the app's private storage, which neither the
 * child nor other apps can read; the PIN itself is never stored, only a salted hash.
 */
final class Prefs {
    private static final String FILE = "mi_inicio";
    private static final String K_HASH = "pin_hash";
    private static final String K_SALT = "pin_salt";
    private static final String K_FAILS = "pin_fails";
    private static final String K_LOCKOUT = "pin_lockout_until";
    private static final String K_SETUP = "setup_done";
    private static final String K_NAME = "child_name";
    private static final String K_THEME = "theme";
    private static final String K_COLS = "columns";
    private static final String K_APPS = "apps";
    private static final String K_ADULT_UNTIL = "adult_until";
    private static final String K_SESSION_MIN = "session_minutes";

    private static final long MAX_SESSION_MS = 61 * 60_000L;

    private static Prefs instance;

    private final SharedPreferences sp;
    private volatile Set<String> allowedPackages;

    static synchronized Prefs get(Context c) {
        if (instance == null) instance = new Prefs(c.getApplicationContext());
        return instance;
    }

    private Prefs(Context c) {
        sp = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- PIN

    boolean hasPin() {
        return sp.getString(K_HASH, null) != null && sp.getString(K_SALT, null) != null;
    }

    void setPin(String pin) {
        byte[] salt = PinHash.newSalt();
        sp.edit()
                .putString(K_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(K_HASH, PinHash.hash(pin, salt))
                .putInt(K_FAILS, 0)
                .putLong(K_LOCKOUT, 0)
                .commit();
    }

    boolean checkPin(String pin) {
        String hash = sp.getString(K_HASH, null);
        String salt = sp.getString(K_SALT, null);
        if (hash == null || salt == null) return false;
        return PinHash.equal(hash, PinHash.hash(pin, Base64.decode(salt, Base64.NO_WRAP)));
    }

    /** Forgets the PIN; the setup wizard runs again (apps and name are kept). */
    void clearPin() {
        sp.edit()
                .remove(K_HASH)
                .remove(K_SALT)
                .putBoolean(K_SETUP, false)
                .putInt(K_FAILS, 0)
                .putLong(K_LOCKOUT, 0)
                .putLong(K_ADULT_UNTIL, 0)
                .commit();
    }

    long lockoutUntil() {
        return sp.getLong(K_LOCKOUT, 0);
    }

    int failedAttempts() {
        return sp.getInt(K_FAILS, 0);
    }

    /**
     * Records a wrong PIN. Every 5th failure locks the keypad: 30 s, then 1, 2, 4... minutes
     * (at most 15). Returns the lockout end, or 0 if this failure did not cause one.
     */
    long registerFailure() {
        int fails = failedAttempts() + 1;
        long until = 0;
        if (fails % 5 == 0) {
            int shift = Math.min(fails / 5 - 1, 6);
            long ms = Math.min(30_000L << shift, 15 * 60_000L);
            until = System.currentTimeMillis() + ms;
        }
        SharedPreferences.Editor e = sp.edit().putInt(K_FAILS, fails);
        if (until > 0) e.putLong(K_LOCKOUT, until);
        e.commit();
        return until;
    }

    void resetFailures() {
        sp.edit().putInt(K_FAILS, 0).putLong(K_LOCKOUT, 0).apply();
    }

    // ---------------------------------------------------------------- setup & look

    boolean isSetupDone() {
        return sp.getBoolean(K_SETUP, false) && hasPin();
    }

    void setSetupDone(boolean done) {
        sp.edit().putBoolean(K_SETUP, done).commit();
    }

    String childName() {
        return sp.getString(K_NAME, "");
    }

    void setChildName(String name) {
        sp.edit().putString(K_NAME, name == null ? "" : name.trim()).apply();
    }

    int theme() {
        int t = sp.getInt(K_THEME, 0);
        return (t < 0 || t >= Themes.COUNT) ? 0 : t;
    }

    void setTheme(int theme) {
        sp.edit().putInt(K_THEME, theme).apply();
    }

    int columns() {
        int c = sp.getInt(K_COLS, 3);
        return (c < 2 || c > 4) ? 3 : c;
    }

    void setColumns(int cols) {
        sp.edit().putInt(K_COLS, cols).apply();
    }

    int sessionMinutes() {
        return sp.getInt(K_SESSION_MIN, 15);
    }

    void setSessionMinutes(int minutes) {
        sp.edit().putInt(K_SESSION_MIN, minutes).apply();
        touchAdultSession();
    }

    // ---------------------------------------------------------------- child's apps

    /** Apps on the child's home screen, in order, as flattened ComponentNames. */
    List<String> apps() {
        String raw = sp.getString(K_APPS, "");
        if (raw.isEmpty()) return new ArrayList<>();
        List<String> out = new ArrayList<>();
        for (String s : raw.split("\n")) {
            String t = s.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    void setApps(List<String> flat) {
        sp.edit().putString(K_APPS, TextUtils.join("\n", flat)).commit();
        allowedPackages = null;
    }

    Set<String> allowedPackages() {
        Set<String> s = allowedPackages;
        if (s == null) {
            s = new HashSet<>();
            for (String f : apps()) {
                ComponentName cn = ComponentName.unflattenFromString(f);
                if (cn != null) s.add(cn.getPackageName());
            }
            s = Collections.unmodifiableSet(s);
            allowedPackages = s;
        }
        return s;
    }

    // ---------------------------------------------------------------- adult session

    /** While a session is active nothing is blocked. Starts after the PIN is entered. */
    void startAdultSession() {
        sp.edit().putLong(K_ADULT_UNTIL,
                System.currentTimeMillis() + sessionMinutes() * 60_000L).commit();
    }

    void touchAdultSession() {
        if (isAdultSessionActive()) startAdultSession();
    }

    void endAdultSession() {
        if (sp.getLong(K_ADULT_UNTIL, 0) != 0) sp.edit().putLong(K_ADULT_UNTIL, 0).commit();
    }

    boolean isAdultSessionActive() {
        return adultRemainingMs() > 0;
    }

    long adultRemainingMs() {
        long left = sp.getLong(K_ADULT_UNTIL, 0) - System.currentTimeMillis();
        // A value far in the future means the clock was moved: do not trust it.
        return (left > 0 && left <= MAX_SESSION_MS) ? left : 0;
    }
}
