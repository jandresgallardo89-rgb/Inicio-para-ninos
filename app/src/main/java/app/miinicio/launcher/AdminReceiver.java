package app.miinicio.launcher;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;

/** Device admin: while active, Android will not uninstall the app. */
public class AdminReceiver extends DeviceAdminReceiver {
    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        return "Si desactivas esto, Mi Inicio podrá desinstalarse sin la clave del adulto.";
    }
}
