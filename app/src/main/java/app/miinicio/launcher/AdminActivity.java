package app.miinicio.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Adult panel, reachable only with the PIN. Every setting of the launcher lives here. */
public class AdminActivity extends Activity {
    private static final int REQ_APPS = 21;
    private static final int REQ_CHANGE_PIN = 22;

    private Prefs prefs;
    private TextView sessionInfo, appsCount, usageToday, usageDetail, extraInfo;
    private View usageBar, usageFill, usageRest;
    private LinearLayout statusBox;
    private EditText nameEdit;
    private Speaker testSpeaker;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!prefs.isAdultSessionActive()) {
                finish();
                return;
            }
            updateSessionInfo();
            handler.postDelayed(this, 10_000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Ui.lightBars(this);
        prefs = Prefs.get(this);
        if (!prefs.isAdultSessionActive()) {
            finish();
            return;
        }
        setContentView(buildLayout());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!prefs.isAdultSessionActive()) {
            finish();
            return;
        }
        prefs.touchAdultSession();
        refresh();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        if (nameEdit != null) prefs.setChildName(nameEdit.getText().toString());
    }

    @Override
    protected void onDestroy() {
        if (testSpeaker != null) testSpeaker.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_CHANGE_PIN && res == RESULT_OK) {
            Toast.makeText(this, "✅ Clave cambiada", Toast.LENGTH_SHORT).show();
        }
    }

    private void refresh() {
        int n = prefs.apps().size();
        appsCount.setText(n == 0 ? "Todavía no hay apps en el inicio"
                : n == 1 ? "1 app en el inicio" : n + " apps en el inicio");
        StatusList.fill(this, statusBox);
        updateSessionInfo();
        updateUsage();
    }

    /** Today's screen time against the daily limit. */
    private void updateUsage() {
        long now = Clock.now();
        long used = UsageStore.get(this).total(UsageStore.dayKey(now));
        long allowance = Schedule.allowanceMs(prefs);
        usageToday.setText(Schedule.duration(used));
        String detail;
        if (allowance < 0) {
            detail = "de pantalla hoy · sin límite diario";
            usageBar.setVisibility(View.GONE);
        } else {
            long left = Math.max(0, allowance - used);
            detail = "de " + Schedule.duration(allowance) + " permitidos hoy · "
                    + (left == 0 ? "tiempo terminado" : "quedan " + Schedule.duration(left + 59_999));
            usageBar.setVisibility(View.VISIBLE);
            float frac = Math.min(1f, used / (float) allowance);
            LinearLayout.LayoutParams fill = (LinearLayout.LayoutParams) usageFill.getLayoutParams();
            fill.weight = frac;
            usageFill.setLayoutParams(fill);
            LinearLayout.LayoutParams rest = (LinearLayout.LayoutParams) usageRest.getLayoutParams();
            rest.weight = 1f - frac;
            usageRest.setLayoutParams(rest);
            usageFill.setBackground(Ui.round(left == 0 ? Ui.DANGER : Ui.ACCENT, dp(5)));
        }
        Schedule.State st = Schedule.state(this, now);
        if (st == Schedule.State.OUTSIDE_SCHEDULE) detail += "\nAhora está fuera del horario permitido";
        usageDetail.setText(detail);
        int bonus = prefs.bonusMinutesToday();
        extraInfo.setText(prefs.dailyLimitMinutes() == 0
                ? "Sin límite diario: el tiempo extra no hace falta."
                : bonus == 0 ? "Hoy no se ha dado tiempo extra."
                : "Hoy diste " + Schedule.duration(bonus * 60_000L) + " extra.");
    }

    private void updateSessionInfo() {
        long min = Math.max(1, (prefs.adultRemainingMs() + 59_999) / 60_000);
        sessionInfo.setText("🔓 Modo adulto activo · se cierra solo en " + min + " min, al apagar la "
                + "pantalla o al volver al inicio");
    }

    // ------------------------------------------------------------------ layout

    private ScrollView buildLayout() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.ADULT_BG);
        // On tablets and in landscape the panel stays a readable column in the middle.
        LinearLayout col = new Ui.MaxWidthLayout(this, Ui.readableWidth(this));
        col.setPadding(dp(18), dp(20), dp(18), dp(32));
        scroll.addView(col, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));

        col.addView(Ui.title(this, "Panel del adulto"));
        sessionInfo = Ui.body(this, "");
        sessionInfo.setTextSize(13);
        col.addView(sessionInfo, Ui.lp(-1, -2, dp(4)));

        // --- Apps
        LinearLayout apps = section(col, "🧩  Apps del niño",
                "Elige qué apps aparecen en el inicio y en qué orden. Puedes cambiarlas cuando quieras.");
        appsCount = Ui.text(this, "", 15, Ui.ACCENT, Ui.bold(this));
        apps.addView(appsCount, Ui.lp(-1, -2, dp(10)));
        TextView pick = Ui.button(this, "Elegir y ordenar apps", true);
        pick.setOnClickListener(v -> startActivityForResult(
                new Intent(this, AppPickerActivity.class), REQ_APPS));
        apps.addView(pick, Ui.lp(-1, -2, dp(12)));

        buildUsageCard(col);
        buildScheduleCard(col);
        buildVoiceCard(col);

        // --- Look
        LinearLayout look = section(col, "🎨  Personalizar", null);
        look.addView(Ui.label(this, "Nombre del niño o niña"));
        nameEdit = Ui.input(this, "Ej.: Sofía");
        nameEdit.setText(prefs.childName());
        nameEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                prefs.setChildName(s.toString());
                prefs.touchAdultSession();
            }
        });
        look.addView(nameEdit, Ui.lp(-1, -2));
        look.addView(Ui.label(this, "Colores del inicio"));
        look.addView(Ui.themePicker(this, prefs.theme(), t -> {
            prefs.setTheme(t);
            prefs.touchAdultSession();
        }), Ui.lp(-1, -2));
        look.addView(Ui.label(this, "Tamaño de los íconos"));
        look.addView(Ui.chips(this, new String[]{"Grandes", "Medianos", "Pequeños"},
                new int[]{2, 3, 4}, prefs.columns(), c -> {
                    prefs.setColumns(c);
                    prefs.touchAdultSession();
                }), Ui.lp(-1, -2));

        // --- Security
        LinearLayout sec = section(col, "🔒  Clave y seguridad",
                "La clave protege este panel y todos los ajustes. Solo tú puedes cambiarla.");
        TextView change = Ui.button(this, "Cambiar clave", false);
        change.setOnClickListener(v -> startActivityForResult(new Intent(this, PinActivity.class)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_CHANGE), REQ_CHANGE_PIN));
        sec.addView(change, Ui.lp(-1, -2, dp(12)));
        sec.addView(Ui.label(this, "El modo adulto se cierra solo después de"));
        sec.addView(Ui.chips(this, new String[]{"5 min", "15 min", "30 min", "60 min"},
                new int[]{5, 15, 30, 60}, prefs.sessionMinutes(), m -> {
                    prefs.setSessionMinutes(m);
                    updateSessionInfo();
                }), Ui.lp(-1, -2));

        // --- Adult use of the phone
        LinearLayout use = section(col, "📱  Usar el teléfono como adulto",
                "Mientras el modo adulto está activo puedes abrir cualquier app. Al volver al inicio, "
                        + "apagar la pantalla o terminar el tiempo, el teléfono vuelve al modo niño.");
        TextView all = Ui.button(this, "Ver todas las apps", false);
        all.setOnClickListener(v -> startActivity(new Intent(this, AppPickerActivity.class)
                .putExtra(AppPickerActivity.EXTRA_LAUNCH, true)));
        use.addView(all, Ui.lp(-1, -2, dp(12)));
        TextView settings = Ui.button(this, "Abrir Ajustes de Android", false);
        settings.setOnClickListener(v -> {
            prefs.touchAdultSession();
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        use.addView(settings, Ui.lp(-1, -2, dp(10)));

        // --- Protection status
        LinearLayout prot = section(col, "🛡️  Estado de la protección", null);
        statusBox = new LinearLayout(this);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        prot.addView(statusBox, Ui.lp(-1, -2, dp(6)));

        // --- Back to child mode
        TextView done = Ui.button(this, "Listo · Volver al modo niño", true);
        done.setTextSize(17);
        done.setOnClickListener(v -> {
            prefs.endAdultSession();
            finish();
        });
        col.addView(done, Ui.lp(-1, -2, dp(22)));

        // --- Remove
        LinearLayout danger = section(col, "Quitar Mi Inicio",
                "Desactiva la protección y desinstala la app. El teléfono volverá a su pantalla de inicio normal.");
        TextView remove = Ui.text(this, "Quitar protección y desinstalar", 16, Ui.DANGER, Ui.bold(this));
        remove.setGravity(Gravity.CENTER);
        remove.setPadding(dp(16), dp(14), dp(16), dp(14));
        remove.setBackground(Ui.pressable(this, 0xFFFDEDED, 16, 0x22D64545));
        remove.setOnClickListener(v -> confirmUninstall());
        danger.addView(remove, Ui.lp(-1, -2, dp(12)));

        TextView version = Ui.text(this, "Mi Inicio " + versionName(), 12, 0xFFA0A3B8, Ui.semi(this));
        version.setGravity(Gravity.CENTER);
        col.addView(version, Ui.lp(-1, -2, dp(18)));
        return scroll;
    }

    private void buildUsageCard(LinearLayout col) {
        LinearLayout card = section(col, "📊  Tiempo de pantalla", null);
        usageToday = Ui.text(this, "", 34, Ui.TEXT, Ui.black(this));
        card.addView(usageToday, Ui.lp(-1, -2, dp(6)));
        usageDetail = Ui.body(this, "");
        card.addView(usageDetail, Ui.lp(-1, -2));

        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(Ui.round(0xFFE6E8F2, dp(5)));
        usageFill = new View(this);
        bar.addView(usageFill, new LinearLayout.LayoutParams(0, -1, 0f));
        usageRest = new View(this);
        bar.addView(usageRest, new LinearLayout.LayoutParams(0, -1, 1f));
        usageBar = bar;
        card.addView(bar, Ui.lp(-1, dp(10), dp(12)));

        TextView more = Ui.button(this, "Ver detalle por día y por app", false);
        more.setOnClickListener(v -> startActivity(new Intent(this, UsageActivity.class)));
        card.addView(more, Ui.lp(-1, -2, dp(14)));
    }

    private void buildScheduleCard(LinearLayout col) {
        LinearLayout card = section(col, "⏰  Horario y límite de uso",
                "Fuera del horario, o cuando se acaba el tiempo del día, las apps se cierran, "
                        + "la pantalla se bloquea y el inicio muestra «Es hora de descansar».");

        LinearLayout times = new LinearLayout(this);
        times.setOrientation(LinearLayout.VERTICAL);
        card.addView(Ui.switchRow(this, "Limitar el horario", "Solo se puede usar en estas horas y días",
                prefs.scheduleEnabled(), on -> {
                    prefs.setScheduleEnabled(on);
                    prefs.touchAdultSession();
                    times.setVisibility(on ? View.VISIBLE : View.GONE);
                    updateUsage();
                }), Ui.lp(-1, -2, dp(8)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout from = new LinearLayout(this);
        from.setOrientation(LinearLayout.VERTICAL);
        from.addView(Ui.label(this, "Desde"));
        from.addView(Ui.timeButton(this, prefs.scheduleStart(), m -> {
            prefs.setScheduleTimes(m, prefs.scheduleEnd());
            prefs.touchAdultSession();
            updateUsage();
        }), Ui.lp(-1, -2));
        row.addView(from, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout to = new LinearLayout(this);
        to.setOrientation(LinearLayout.VERTICAL);
        to.addView(Ui.label(this, "Hasta"));
        to.addView(Ui.timeButton(this, prefs.scheduleEnd(), m -> {
            prefs.setScheduleTimes(prefs.scheduleStart(), m);
            prefs.touchAdultSession();
            updateUsage();
        }), Ui.lp(-1, -2));
        LinearLayout.LayoutParams toLp = new LinearLayout.LayoutParams(0, -2, 1f);
        toLp.leftMargin = dp(12);
        row.addView(to, toLp);
        times.addView(row, Ui.lp(-1, -2));
        times.addView(Ui.label(this, "Días permitidos"));
        times.addView(Ui.dayPicker(this, prefs.scheduleDays(), mask -> {
            prefs.setScheduleDays(mask);
            prefs.touchAdultSession();
            updateUsage();
        }), Ui.lp(-1, -2));
        times.setVisibility(prefs.scheduleEnabled() ? View.VISIBLE : View.GONE);
        card.addView(times, Ui.lp(-1, -2));

        card.addView(Ui.label(this, "Tiempo máximo de pantalla por día"));
        card.addView(Ui.chipGrid(this, new String[]{"Sin límite", "30 min", "1 h", "1 h 30", "2 h", "3 h"},
                new int[]{0, 30, 60, 90, 120, 180}, prefs.dailyLimitMinutes(), 3, m -> {
                    prefs.setDailyLimitMinutes(m);
                    prefs.touchAdultSession();
                    updateUsage();
                }), Ui.lp(-1, -2));

        card.addView(Ui.label(this, "Dar tiempo extra solo por hoy"));
        LinearLayout extra = new LinearLayout(this);
        extra.setOrientation(LinearLayout.HORIZONTAL);
        int[] extras = {15, 30, 60};
        for (int i = 0; i < extras.length; i++) {
            final int m = extras[i];
            TextView b = Ui.button(this, "+" + (m == 60 ? "1 h" : m + " min"), false);
            b.setTextSize(15);
            b.setPadding(dp(6), dp(11), dp(6), dp(11));
            b.setOnClickListener(v -> {
                if (prefs.dailyLimitMinutes() == 0) {
                    Toast.makeText(this, "No hay límite diario activo", Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.addBonusMinutesToday(m);
                prefs.touchAdultSession();
                updateUsage();
                Toast.makeText(this, "✅ " + m + " minutos más para hoy", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) p.leftMargin = dp(8);
            extra.addView(b, p);
        }
        card.addView(extra, Ui.lp(-1, -2));
        extraInfo = Ui.body(this, "");
        extraInfo.setTextSize(13);
        card.addView(extraInfo, Ui.lp(-1, -2, dp(6)));

        card.addView(Ui.switchRow(this, "Mantener la pantalla encendida",
                "Mientras se puede usar, la pantalla no se apaga ni se bloquea sola. "
                        + "Al terminar el tiempo se bloquea.",
                prefs.keepScreenOn(), on -> {
                    prefs.setKeepScreenOn(on);
                    prefs.touchAdultSession();
                }), Ui.lp(-1, -2, dp(14)));

        card.addView(Ui.label(this, "Avisar cuando la pantalla lleve encendida"));
        card.addView(Ui.chips(this, new String[]{"30 min", "1 h", "2 h", "Nunca"},
                new int[]{30, 60, 120, 0}, prefs.longUseAlertMinutes(), m -> {
                    prefs.setLongUseAlertMinutes(m);
                    prefs.touchAdultSession();
                }), Ui.lp(-1, -2));
    }

    private void buildVoiceCard(LinearLayout col) {
        LinearLayout card = section(col, "🔊  Avisos por voz",
                "El teléfono dice en voz alta lo que pasa, para que puedas estar pendiente "
                        + "sin mirar la pantalla. Todo queda también en el registro de hoy.");
        card.addView(Ui.switchRow(this, "Decir qué app se abre o se cierra",
                "«Se abrió YouTube Kids», «Se cerró Cámara», «Se bloqueó Ajustes»",
                prefs.speakApps(), on -> {
                    prefs.setSpeakApps(on);
                    prefs.touchAdultSession();
                }), Ui.lp(-1, -2, dp(8)));
        card.addView(Ui.switchRow(this, "Avisos de tiempo",
                "«Quedan 5 minutos», «Se acabó el tiempo», «La pantalla lleva encendida una hora»",
                prefs.speakTime(), on -> {
                    prefs.setSpeakTime(on);
                    prefs.touchAdultSession();
                }), Ui.lp(-1, -2));
        TextView note = Ui.body(this, "La voz sale con el volumen de notificaciones: si el teléfono está "
                + "en silencio o en vibración, no se oye.");
        note.setTextSize(13);
        card.addView(note, Ui.lp(-1, -2, dp(6)));
        TextView test = Ui.button(this, "Probar la voz", false);
        test.setOnClickListener(v -> {
            prefs.touchAdultSession();
            GuardService g = GuardService.running;
            Speaker sp = g != null && g.speaker != null ? g.speaker : speaker();
            sp.say("Hola. Así suenan los avisos de Mi Inicio.");
        });
        card.addView(test, Ui.lp(-1, -2, dp(12)));
    }

    private Speaker speaker() {
        if (testSpeaker == null) testSpeaker = new Speaker(this);
        return testSpeaker;
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private LinearLayout section(LinearLayout parent, String title, String desc) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, title, 18, Ui.TEXT, Ui.black(this)));
        if (desc != null) card.addView(Ui.body(this, desc), Ui.lp(-1, -2, dp(4)));
        parent.addView(card, Ui.lp(-1, -2, dp(16)));
        return card;
    }

    private void confirmUninstall() {
        new AlertDialog.Builder(this)
                .setTitle("¿Quitar Mi Inicio?")
                .setMessage("Se apagará el bloqueo de apps y la protección contra desinstalación, y "
                        + "luego Android te pedirá confirmar la desinstalación.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Quitar", (d, w) -> {
                    prefs.startAdultSession();
                    Protection.disableGuard(this);
                    Protection.removeAdmin(this);
                    Toast.makeText(this, "Protección desactivada…", Toast.LENGTH_SHORT).show();
                    // Android needs a moment to drop the device-admin flag before uninstalling.
                    handler.postDelayed(() -> {
                        try {
                            startActivity(new Intent(Intent.ACTION_DELETE,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName())));
                        }
                    }, 1500);
                })
                .show();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
