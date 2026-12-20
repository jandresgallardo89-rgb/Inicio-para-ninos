package app.miinicio.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Notifications for the adult: long screen time, time running out, time is up. */
final class Notifier {
    static final int ID_LONG_USE = 1;
    static final int ID_TIME = 2;
    private static final String CHANNEL = "avisos_uso";

    private Notifier() {
    }

    @SuppressWarnings("deprecation")
    static void post(Context c, int id, String title, String text) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            if (nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "Avisos de uso",
                        NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Pantalla encendida mucho rato, tiempo por acabarse, fin del horario");
                nm.createNotificationChannel(ch);
            }
            b = new Notification.Builder(c, CHANNEL);
        } else {
            b = new Notification.Builder(c)
                    .setPriority(Notification.PRIORITY_HIGH)
                    .setDefaults(Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE);
        }
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        b.setSmallIcon(R.drawable.ic_timer)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setColor(Ui.ACCENT);
        try {
            nm.notify(id, b.build());
        } catch (SecurityException ignored) {
            // Notifications not allowed on this phone: the voice and the screen still warn.
        }
    }
}
