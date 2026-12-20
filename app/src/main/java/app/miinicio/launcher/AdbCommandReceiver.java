package app.miinicio.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Maintenance commands sent from the adult's computer with "adb shell am broadcast".
 * The manifest requires the sender to hold android.permission.DUMP, which apps on the
 * phone cannot get: only adb (the shell user) and the system have it.
 */
public class AdbCommandReceiver extends BroadcastReceiver {
    static final String ACTION_SETUP = "app.miinicio.launcher.SETUP";
    static final String ACTION_RESET_PIN = "app.miinicio.launcher.RESET_PIN";
    static final String ACTION_UNPROTECT = "app.miinicio.launcher.UNPROTECT";

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        Prefs prefs = Prefs.get(c);
        switch (action) {
            case ACTION_SETUP:
                boolean ok = Protection.ensureGuard(c);
                reply(ok ? 1 : 2, ok ? "Bloqueo de apps activado" : "Falta el permiso WRITE_SECURE_SETTINGS");
                break;
            case ACTION_RESET_PIN:
                prefs.clearPin();
                reply(1, "Clave borrada: abre el telefono para crear una nueva");
                break;
            case ACTION_UNPROTECT:
                prefs.startAdultSession();
                Protection.disableGuard(c);
                Protection.removeAdmin(c);
                reply(1, "Proteccion desactivada: ya se puede desinstalar");
                break;
            default:
                break;
        }
    }

    /** "adb shell am broadcast" waits for a result and prints it; plain broadcasts have none. */
    private void reply(int code, String message) {
        Log.i("MiInicio", message);
        if (isOrderedBroadcast()) {
            setResultCode(code);
            setResultData(message);
        }
    }
}
