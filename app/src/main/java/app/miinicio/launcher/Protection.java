package app.miinicio.launcher;

import android.Manifest;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** Checks and repairs the pieces that keep the child inside the launcher. */
final class Protection {
    private Protection() {
    }

    static boolean isDefaultHome(Context c) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo ri = c.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return ri != null && ri.activityInfo != null
                && c.getPackageName().equals(ri.activityInfo.packageName);
    }

    static ComponentName guardComponent(Context c) {
        return new ComponentName(c, GuardService.class);
    }

    static ComponentName adminComponent(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    private static List<String> enabledServices(Context c) {
        String raw = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isEmpty() || "null".equals(raw)) return out;
        for (String s : raw.split(":")) if (!s.trim().isEmpty()) out.add(s.trim());
        return out;
    }

    private static boolean isGuard(Context c, String flat) {
        ComponentName cn = ComponentName.unflattenFromString(flat);
        return cn != null && cn.equals(guardComponent(c));
    }

    static boolean isGuardEnabled(Context c) {
        ContentResolver cr = c.getContentResolver();
        if (Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) return false;
        for (String s : enabledServices(c)) if (isGuard(c, s)) return true;
        return false;
    }

    static boolean hasSecureSettings(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Turns the blocking service on by itself (needs the permission granted over adb). */
    static boolean ensureGuard(Context c) {
        if (isGuardEnabled(c)) return true;
        if (!hasSecureSettings(c)) return false;
        try {
            ContentResolver cr = c.getContentResolver();
            List<String> list = enabledServices(c);
            boolean present = false;
            for (String s : list) if (isGuard(c, s)) present = true;
            if (!present) list.add(guardComponent(c).flattenToString());
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    TextUtils.join(":", list));
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    static void disableGuard(Context c) {
        if (!hasSecureSettings(c)) return;
        try {
            List<String> list = enabledServices(c);
            List<String> keep = new ArrayList<>();
            for (String s : list) if (!isGuard(c, s)) keep.add(s);
            Settings.Secure.putString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, TextUtils.join(":", keep));
        } catch (SecurityException ignored) {
            // Nothing else to do without the permission.
        }
    }

    static boolean isAdminActive(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(adminComponent(c));
    }

    static void removeAdmin(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        if (dpm != null && dpm.isAdminActive(adminComponent(c))) dpm.removeActiveAdmin(adminComponent(c));
    }

    static boolean isBatteryUnrestricted(Context c) {
        PowerManager pm = c.getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }
}
