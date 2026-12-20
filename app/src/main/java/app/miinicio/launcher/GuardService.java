package app.miinicio.launcher;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Keeps the child inside the launcher and watches how the phone is used.
 * <ul>
 * <li>Sends the phone home when a screen of an app that is not on the child's home opens,
 * and closes the notification / quick-settings shade.</li>
 * <li>Says out loud which app opened or closed, and keeps a log of it.</li>
 * <li>Counts screen time per day and per app, enforces the allowed hours and the daily limit,
 * warns 5 minutes before the end, and locks the screen when time is up.</li>
 * <li>Warns when the screen has been on for a long stretch (1 hour by default).</li>
 * <li>Keeps the screen from switching off while use is allowed, if the adult wants that.</li>
 * </ul>
 * Nothing is blocked, counted or announced while the adult session is active.
 */
public class GuardService extends AccessibilityService {
    private static final String SYSTEM_UI = "com.android.systemui";

    static final long TICK_MS = 15_000;
    /** A longer gap between two ticks means the phone slept: count at most this much. */
    private static final long MAX_TICK_GAP_MS = 60_000;
    /** The continuous-use counter starts again once the screen has been off this long. */
    static final long REST_RESETS_AFTER_MS = 5 * 60_000;
    private static final long WARN_BEFORE_MS = 5 * 60_000;
    private static final long LOCK_DELAY_MS = 6_000;

    /**
     * Packages that must keep working for the child's own apps or for safety: system
     * dialogs, permission prompts, incoming calls, alarms, Google sign-in. A child cannot
     * open them on their own because nothing on the home screen leads to them.
     */
    private static final Set<String> HELPERS = new HashSet<>(Arrays.asList(
            "android",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.android.server.telecom",
            "com.android.phone",
            "com.android.stk",
            "com.sec.android.app.clockpackage",
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.google.android.gms"
    ));

    /** The running service, if any (read by tests and by the adult panel). */
    static volatile GuardService running;

    Speaker speaker;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Boolean> activityCache = new HashMap<>();
    private final Map<String, String> labelCache = new HashMap<>();
    private BroadcastReceiver screenReceiver;
    private PowerManager.WakeLock wakeLock;

    /** App the child is using right now; our own package means the home screen. */
    String currentPkg;
    /** A call screen, alarm or system dialog is on top: never push it away. */
    private boolean helperOnTop;
    /** Screen time without a real break (see REST_RESETS_AFTER_MS). */
    long continuousMs;
    private int longUseAlertsGiven;
    private long lastTick = -1;
    private long screenOffAt = -1;
    private boolean warnedSoon;
    private Schedule.State lastState;
    private long lastToast;
    private String lastBlocked;
    private long lastBlockedAt;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            tick();
            handler.removeCallbacks(this);
            if (isInteractive()) handler.postDelayed(this, TICK_MS);
        }
    };

    private final Runnable lockLater = () -> {
        Prefs p = Prefs.get(this);
        if (!helperOnTop && !p.isAdultSessionActive()
                && Schedule.state(this, Clock.now()) != Schedule.State.OK) lockScreen();
    };

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;
        speaker = new Speaker(this);
        screenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                String action = i.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) onScreenOff();
                else if (Intent.ACTION_SCREEN_ON.equals(action)) onScreenOn();
                else if (Intent.ACTION_USER_PRESENT.equals(action)) restartLoop();
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenReceiver, f);
        restartLoop();
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        restartLoop();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        releaseWakeLock();
        if (screenReceiver != null) {
            try {
                unregisterReceiver(screenReceiver);
            } catch (IllegalArgumentException ignored) {
                // Not registered.
            }
        }
        if (speaker != null) speaker.shutdown();
        if (running == this) running = null;
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt.
    }

    // ---------------------------------------------------------------- windows

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence p = e.getPackageName();
        if (p == null) return;
        String pkg = p.toString();

        Prefs prefs = Prefs.get(this);
        if (!prefs.hasPin()) return;
        if (prefs.isAdultSessionActive()) {
            currentPkg = null; // the adult is using the phone: nothing to announce or count
            return;
        }
        if (pkg.equals(getPackageName())) {
            switchTo(pkg);
            return;
        }
        if (pkg.equals(SYSTEM_UI)) {
            closeShade();
            return;
        }
        if (HELPERS.contains(pkg)) {
            helperOnTop = true;
            return;
        }

        // Floating windows (keyboard, game tools, edge panels...) are fine: anything they try
        // to open is itself an activity and gets caught here.
        String cls = e.getClassName() == null ? "" : e.getClassName().toString();
        if (!isActivity(pkg, cls)) return;

        if (!prefs.allowedPackages().contains(pkg)) {
            refuse(pkg, "¡Ups! Esa app no está en tu inicio 🙂", "Se bloqueó " + label(pkg),
                    "Bloqueada: " + label(pkg));
            return;
        }
        Schedule.State state = Schedule.state(this, Clock.now());
        if (state != Schedule.State.OK) {
            refuse(pkg, state == Schedule.State.LIMIT_REACHED
                            ? "Se acabó el tiempo de hoy ⏰" : "Ahora es hora de descansar 🌙", null,
                    "Intentó abrir " + label(pkg) + " fuera del tiempo permitido");
            return;
        }
        switchTo(pkg);
    }

    /** The child moved to another app (or back home): count the time and say it out loud. */
    private void switchTo(String pkg) {
        helperOnTop = false;
        if (pkg.equals(currentPkg)) return;
        tick(); // the time so far belongs to the app that was open
        String old = currentPkg;
        currentPkg = pkg;
        String home = getPackageName();
        if (old != null && !old.equals(home)) announce("Se cerró " + label(old));
        if (!pkg.equals(home)) announce("Se abrió " + label(pkg));
    }

    private void refuse(String pkg, String toast, String spoken, String logLine) {
        long now = SystemClock.elapsedRealtime();
        boolean repeat = pkg.equals(lastBlocked) && now - lastBlockedAt < 10_000;
        lastBlocked = pkg;
        lastBlockedAt = now;
        sendHome(toast);
        if (repeat) return; // some apps retry several times in a row
        UsageStore.get(this).log(Clock.now(), logLine);
        if (spoken != null && Prefs.get(this).speakApps()) speaker.say(spoken);
    }

    private void announce(String text) {
        UsageStore.get(this).log(Clock.now(), text);
        if (Prefs.get(this).speakApps()) speaker.say(text);
    }

    // ---------------------------------------------------------------- time

    private void restartLoop() {
        handler.removeCallbacks(loop);
        handler.post(loop);
    }

    private void onScreenOff() {
        Prefs p = Prefs.get(this);
        p.endAdultSession(); // putting the phone down always ends the adult session
        tick();
        lastTick = -1;
        screenOffAt = Clock.now();
        releaseWakeLock();
        handler.removeCallbacks(loop);
    }

    private void onScreenOn() {
        if (screenOffAt >= 0 && Clock.now() - screenOffAt >= REST_RESETS_AFTER_MS) {
            continuousMs = 0;
            longUseAlertsGiven = 0;
        }
        screenOffAt = -1;
        restartLoop();
    }

    /** Counts the time since the last tick and applies the rules. Runs every 15 s. */
    void tick() {
        long now = Clock.now();
        Prefs p = Prefs.get(this);
        if (!p.hasPin() || p.isAdultSessionActive() || !screenInUse()) {
            lastTick = -1;
            if (p.isAdultSessionActive() || !screenInUse()) releaseWakeLock();
            return;
        }
        if (lastTick >= 0 && now > lastTick) {
            long delta = Math.min(now - lastTick, MAX_TICK_GAP_MS);
            continuousMs += delta;
            if (lastState == null || lastState == Schedule.State.OK) {
                UsageStore.get(this).add(now, currentPkg == null ? getPackageName() : currentPkg, delta);
            }
        }
        lastTick = now;

        Schedule.State state = Schedule.state(this, now);
        checkLongUse(p);
        checkTimeLeft(p, state, now);
        if (state != Schedule.State.OK) {
            if (lastState == Schedule.State.OK) timeIsUp(p, state, now);
            else if (!helperOnTop && currentPkg != null && !currentPkg.equals(getPackageName())) sendHome(null);
        }
        lastState = state;

        if (p.keepScreenOn() && state == Schedule.State.OK) holdWakeLock();
        else releaseWakeLock();
    }

    private void checkLongUse(Prefs p) {
        int every = p.longUseAlertMinutes();
        if (every <= 0) return;
        long everyMs = every * 60_000L;
        int due = (int) (continuousMs / everyMs);
        if (due <= longUseAlertsGiven) return;
        longUseAlertsGiven = due;
        long on = due * everyMs;
        String who = p.childName().isEmpty() ? "" : p.childName() + " ";
        String using = currentPkg == null || currentPkg.equals(getPackageName())
                ? "" : " Ahora " + who + "está en " + label(currentPkg) + ".";
        UsageStore.get(this).log(Clock.now(), "Aviso: pantalla encendida " + Schedule.duration(on) + " seguidas");
        if (p.speakTime()) speaker.say("Atención: la pantalla lleva encendida " + Schedule.spokenDuration(on) + ".");
        Notifier.post(this, Notifier.ID_LONG_USE, "La pantalla lleva " + Schedule.duration(on) + " encendida",
                "Sin descansos desde hace " + Schedule.duration(on) + "." + using
                        + " Puede ser buen momento para una pausa.");
        toast("Llevas " + Schedule.duration(on) + " con la pantalla. ¡Descansa los ojos! 👀");
    }

    private void checkTimeLeft(Prefs p, Schedule.State state, long now) {
        if (state != Schedule.State.OK) return;
        long left = Math.min(Schedule.remainingMs(this, now), Schedule.msUntilScheduleEnd(p, now));
        if (left > WARN_BEFORE_MS) {
            warnedSoon = false;
            return;
        }
        if (warnedSoon || left <= 0) return;
        warnedSoon = true;
        long minutes = (left + 59_999) / 60_000;
        String spoken = minutes == 1 ? "un minuto" : minutes + " minutos";
        UsageStore.get(this).log(now, "Aviso: quedan " + minutes + " min");
        if (p.speakTime()) speaker.say("Quedan " + spoken + " de pantalla.");
        toast("⏳ Quedan " + minutes + " min");
    }

    private void timeIsUp(Prefs p, Schedule.State state, long now) {
        boolean limit = state == Schedule.State.LIMIT_REACHED;
        String spoken = limit ? "Se acabó el tiempo de pantalla de hoy." : "Terminó el horario permitido.";
        UsageStore.get(this).log(now, limit ? "Se acabó el tiempo de hoy" : "Terminó el horario permitido");
        if (p.speakTime()) speaker.say(spoken);
        String used = Schedule.duration(UsageStore.get(this).total(UsageStore.dayKey(now)));
        Notifier.post(this, Notifier.ID_TIME, limit ? "Se acabó el tiempo de pantalla" : "Terminó el horario",
                "Hoy lleva " + used + " de pantalla. Si quieres dar más tiempo, entra al panel de adultos.");
        releaseWakeLock();
        if (helperOnTop) return; // e.g. in a phone call: the next tick sends the phone home
        sendHome(null);
        handler.removeCallbacks(lockLater);
        handler.postDelayed(lockLater, LOCK_DELAY_MS);
    }

    // ---------------------------------------------------------------- screen

    private boolean isInteractive() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isInteractive();
    }

    /** Screen on and unlocked. */
    private boolean screenInUse() {
        if (!isInteractive()) return false;
        KeyguardManager km = getSystemService(KeyguardManager.class);
        return km == null || !km.isKeyguardLocked();
    }

    @SuppressWarnings("deprecation")
    private void holdWakeLock() {
        if (wakeLock == null) {
            PowerManager pm = getSystemService(PowerManager.class);
            if (pm == null) return;
            // SCREEN_BRIGHT is deprecated for apps, but it is the only way to keep the screen on
            // over other apps' windows. The timeout makes sure it ends even if we stop ticking.
            wakeLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "MiInicio:pantalla");
            wakeLock.setReferenceCounted(false);
        }
        wakeLock.acquire(TICK_MS * 3);
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
    }

    boolean isHoldingScreenOn() {
        return wakeLock != null && wakeLock.isHeld();
    }

    private void lockScreen() {
        if (Build.VERSION.SDK_INT >= 28) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            return;
        }
        try {
            DevicePolicyManager dpm = getSystemService(DevicePolicyManager.class);
            if (dpm != null && Protection.isAdminActive(this)) dpm.lockNow();
        } catch (SecurityException ignored) {
            // The admin was activated before it could lock the screen: going home is enough.
        }
    }

    // ---------------------------------------------------------------- helpers

    private boolean isActivity(String pkg, String cls) {
        if (cls.isEmpty()) return true;
        String key = pkg + "/" + cls;
        Boolean known = activityCache.get(key);
        if (known == null) {
            try {
                getPackageManager().getActivityInfo(new ComponentName(pkg, cls),
                        PackageManager.MATCH_DISABLED_COMPONENTS);
                known = true;
            } catch (PackageManager.NameNotFoundException ex) {
                known = cls.endsWith("Activity");
            }
            if (activityCache.size() > 500) activityCache.clear();
            activityCache.put(key, known);
        }
        return known;
    }

    String label(String pkg) {
        if (pkg.equals(getPackageName())) return "la pantalla de inicio";
        String l = labelCache.get(pkg);
        if (l == null) {
            try {
                PackageManager pm = getPackageManager();
                l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            } catch (PackageManager.NameNotFoundException ex) {
                l = pkg;
            }
            labelCache.put(pkg, l);
        }
        return l;
    }

    // Below Android 12 this broadcast needs no permission; from 12 on the global action is used.
    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private void closeShade() {
        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km != null && km.isKeyguardLocked()) return;
        if (Build.VERSION.SDK_INT >= 31) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
        } else {
            sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
        }
    }

    private void sendHome(String toast) {
        if (Protection.isDefaultHome(this)) {
            performGlobalAction(GLOBAL_ACTION_HOME);
        } else {
            try {
                startActivity(new Intent(this, HomeActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            } catch (Exception ignored) {
                performGlobalAction(GLOBAL_ACTION_HOME);
            }
        }
        if (toast != null) toast(toast);
    }

    private void toast(String text) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastToast > 3000) {
            lastToast = now;
            Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        }
    }
}
