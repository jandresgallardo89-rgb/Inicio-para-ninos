package app.miinicio.launcher;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** "Protection status" rows with a fix button for anything that is off. */
final class StatusList {
    static final int REQ_HOME = 901;
    static final int REQ_ADMIN = 902;
    static final int REQ_BATTERY = 903;

    private StatusList() {
    }

    /** Fills box; returns true when every protection is on. */
    static boolean fill(Activity a, LinearLayout box) {
        box.removeAllViews();
        boolean home = Protection.isDefaultHome(a);
        boolean guard = Protection.isGuardEnabled(a);
        boolean admin = Protection.isAdminActive(a);
        boolean battery = Protection.isBatteryUnrestricted(a);
        boolean selfRepair = Protection.hasSecureSettings(a);

        row(a, box, home, "Es la pantalla de inicio principal",
                "No es la pantalla de inicio principal", "Arreglar", () -> requestHome(a));
        row(a, box, guard, "Bloqueo de apps no permitidas activo",
                "El bloqueo de apps está apagado", "Arreglar", () -> {
                    if (Protection.ensureGuard(a)) fill(a, box);
                    else open(a, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                            "Activa \"Mi Inicio · Protección\" en Apps instaladas");
                });
        row(a, box, admin, "Protegido contra desinstalación",
                "Se puede desinstalar sin la clave", "Activar", () -> requestAdmin(a));
        row(a, box, battery, "Sin restricciones de batería",
                "Android podría pausar la protección", "Arreglar", () -> requestBattery(a));
        row(a, box, selfRepair, "Autorreparación del bloqueo activa",
                "Autorreparación apagada (se activa con el script de instalación)", null, null);
        return home && guard && admin && battery;
    }

    private static void row(Activity a, LinearLayout box, boolean ok, String okText, String badText,
                            String fixLabel, Runnable fix) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7));

        TextView icon = Ui.text(a, ok ? "✅" : "⚠️", 17, Ui.TEXT, Ui.semi(a));
        r.addView(icon, new LinearLayout.LayoutParams(Ui.dp(a, 32), -2));

        TextView label = Ui.text(a, ok ? okText : badText, 15, ok ? Ui.TEXT : Ui.WARN,
                ok ? Ui.semi(a) : Ui.bold(a));
        r.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        if (!ok && fix != null) {
            TextView b = Ui.smallButton(a, fixLabel);
            b.setOnClickListener(v -> fix.run());
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.leftMargin = Ui.dp(a, 8);
            r.addView(b, p);
        }
        box.addView(r);
    }

    static void requestHome(Activity a) {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = a.getSystemService(RoleManager.class);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                try {
                    a.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_HOME);
                    return;
                } catch (ActivityNotFoundException ignored) {
                    // Fall through to the settings screen.
                }
            }
        }
        open(a, new Intent(Settings.ACTION_HOME_SETTINGS), "Elige \"Mi Inicio\" como app de inicio");
    }

    static void requestAdmin(Activity a) {
        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Protection.adminComponent(a))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Así el niño no podrá desinstalar Mi Inicio. Para quitarlo, usa el panel del adulto.");
        try {
            a.startActivityForResult(i, REQ_ADMIN);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "No se pudo abrir esta opción", Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("BatteryLife")
    static void requestBattery(Activity a) {
        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + a.getPackageName()));
        try {
            a.startActivityForResult(i, REQ_BATTERY);
        } catch (ActivityNotFoundException e) {
            open(a, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), null);
        }
    }

    private static void open(Activity a, Intent i, String hint) {
        try {
            a.startActivity(i);
            if (hint != null) Toast.makeText(a, hint, Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "No se pudo abrir esta opción", Toast.LENGTH_SHORT).show();
        }
    }
}
