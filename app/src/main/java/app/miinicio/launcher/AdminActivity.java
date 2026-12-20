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
import android.view.WindowManager;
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
    private TextView sessionInfo, appsCount;
    private LinearLayout statusBox;
    private EditText nameEdit;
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
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(20), dp(18), dp(32));
        scroll.addView(col);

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

        TextView version = Ui.text(this, "Mi Inicio 1.0", 12, 0xFFA0A3B8, Ui.semi(this));
        version.setGravity(Gravity.CENTER);
        col.addView(version, Ui.lp(-1, -2, dp(18)));
        return scroll;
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
