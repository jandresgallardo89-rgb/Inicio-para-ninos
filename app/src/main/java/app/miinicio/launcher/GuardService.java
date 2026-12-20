package app.miinicio.launcher;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Keeps the child inside the launcher. Whenever a screen (activity) of an app that is not on
 * the child's home opens, it sends the phone back home. It also closes the notification /
 * quick-settings shade. Everything is allowed while the adult session is active.
 */
public class GuardService extends AccessibilityService {
    private static final String SYSTEM_UI = "com.android.systemui";

    /**
     * Packages that must keep working for the child's own apps or for safety: system
     * dialogs, permission prompts, incoming calls, alarms, Google sign-in. A child cannot
     * open them on their own because nothing on the home screen leads to them.
     */
    private static final Set<String> HELPERS = new HashSet<>(Arrays.asList(
            "android",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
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

    private final Map<String, Boolean> activityCache = new HashMap<>();
    private long lastToast;
    private BroadcastReceiver screenOff;

    @Override
    public void onCreate() {
        super.onCreate();
        screenOff = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                // Putting the phone down always ends the adult session.
                Prefs.get(c).endAdultSession();
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOff, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenOff, f);
    }

    @Override
    public void onDestroy() {
        if (screenOff != null) {
            try {
                unregisterReceiver(screenOff);
            } catch (IllegalArgumentException ignored) {
                // Not registered.
            }
        }
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence p = e.getPackageName();
        if (p == null) return;
        String pkg = p.toString();

        Prefs prefs = Prefs.get(this);
        if (!prefs.hasPin() || prefs.isAdultSessionActive()) return;
        if (pkg.equals(getPackageName())) return;

        if (pkg.equals(SYSTEM_UI)) {
            closeShade();
            return;
        }
        if (prefs.allowedPackages().contains(pkg) || HELPERS.contains(pkg)) return;

        // Floating windows (keyboard, game tools, edge panels...) are fine: anything they try
        // to open is itself an activity and gets caught here.
        String cls = e.getClassName() == null ? "" : e.getClassName().toString();
        if (!isActivity(pkg, cls)) return;

        sendHome();
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt.
    }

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

    private void sendHome() {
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
        long now = SystemClock.elapsedRealtime();
        if (now - lastToast > 3000) {
            lastToast = now;
            Toast.makeText(this, "¡Ups! Esa app no está en tu inicio 🙂", Toast.LENGTH_SHORT).show();
        }
    }
}
