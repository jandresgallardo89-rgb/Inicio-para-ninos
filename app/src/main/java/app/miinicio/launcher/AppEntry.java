package app.miinicio.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One launchable app: its component, name and icon. */
final class AppEntry {
    final ComponentName component;
    final String flat;
    final String label;
    final Drawable icon;

    AppEntry(ComponentName component, String label, Drawable icon) {
        this.component = component;
        this.flat = component.flattenToString();
        this.label = label;
        this.icon = icon;
    }

    Intent launchIntent() {
        return new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    /** Every app that shows up in a normal app drawer, except this launcher. Sorted by name. */
    static List<AppEntry> loadAll(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(i, 0);
        List<AppEntry> out = new ArrayList<>();
        for (ResolveInfo ri : found) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || c.getPackageName().equals(ai.packageName)) continue;
            out.add(new AppEntry(new ComponentName(ai.packageName, ai.name),
                    String.valueOf(ri.loadLabel(pm)), ri.loadIcon(pm)));
        }
        Collator col = Collator.getInstance(Locale.forLanguageTag("es"));
        col.setStrength(Collator.PRIMARY);
        out.sort((a, b) -> col.compare(a.label, b.label));
        return out;
    }

    /** Loads one saved app; null if it was uninstalled or disabled. */
    static AppEntry load(Context c, String flat) {
        ComponentName cn = ComponentName.unflattenFromString(flat);
        if (cn == null) return null;
        PackageManager pm = c.getPackageManager();
        try {
            ActivityInfo ai = pm.getActivityInfo(cn, 0);
            if (!ai.enabled || !ai.applicationInfo.enabled) return null;
            return new AppEntry(cn, String.valueOf(ai.loadLabel(pm)), ai.loadIcon(pm));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
