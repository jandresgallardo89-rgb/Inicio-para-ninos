package app.miinicio.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** First-run wizard: create PIN, name and theme, pick apps, check protection. */
public class SetupActivity extends Activity {
    private static final int REQ_PIN_NEW = 1;
    private static final int REQ_PIN_VERIFY = 2;
    private static final int REQ_APPS = 3;
    private static final String STATE_STEP = "step";
    private static final int STEP_WELCOME = 0, STEP_NAME = 1, STEP_DONE = 2;

    private Prefs prefs;
    private BackgroundView background;
    private LinearLayout card;
    private int step;
    private LinearLayout statusBox;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        Ui.edgeToEdge(this);

        FrameLayout root = new FrameLayout(this);
        background = new BackgroundView(this);
        background.setThemeIndex(prefs.theme());
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout center = new FrameLayout(this);
        center.setPadding(dp(18), dp(24), dp(18), dp(24));
        scroll.addView(center, new FrameLayout.LayoutParams(-1, -2));

        card = Ui.card(this);
        card.setPadding(dp(24), dp(26), dp(24), dp(24));
        card.setElevation(dp(10));
        center.addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
        setContentView(root);

        step = state == null ? STEP_WELCOME : state.getInt(STATE_STEP, STEP_WELCOME);
        if (step != STEP_WELCOME && !prefs.isAdultSessionActive()) step = STEP_WELCOME;
        show(step);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_STEP, step);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (step == STEP_DONE && statusBox != null) StatusList.fill(this, statusBox);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        // The phone is not usable until setup is finished.
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if ((req == REQ_PIN_NEW || req == REQ_PIN_VERIFY) && res == RESULT_OK) {
            prefs.startAdultSession();
            show(STEP_NAME);
        } else if (req == REQ_APPS) {
            show(STEP_DONE);
        } else if (statusBox != null) {
            StatusList.fill(this, statusBox);
        }
    }

    private void show(int s) {
        step = s;
        card.removeAllViews();
        if (s == STEP_WELCOME) showWelcome();
        else if (s == STEP_NAME) showName();
        else showDone();
    }

    private void showWelcome() {
        boolean resuming = prefs.hasPin();
        TextView emoji = Ui.text(this, "🏠✨", 48, Color.BLACK, Ui.semi(this));
        emoji.setGravity(Gravity.CENTER);
        card.addView(emoji, Ui.lp(-1, -2));

        TextView t = Ui.title(this, resuming ? "Continuemos la configuración" : "¡Bienvenido a Mi Inicio!");
        t.setGravity(Gravity.CENTER);
        card.addView(t, Ui.lp(-1, -2, dp(8)));

        TextView b = Ui.body(this, resuming
                ? "Ingresa la clave del adulto para seguir configurando el teléfono."
                : "Una pantalla de inicio sencilla para niños. Solo mostrará las apps que tú elijas "
                + "y todos los ajustes quedarán protegidos con tu clave.");
        b.setGravity(Gravity.CENTER);
        card.addView(b, Ui.lp(-1, -2, dp(10)));

        if (!resuming) {
            String[] steps = {"1  Crea tu clave de adulto", "2  Escribe el nombre del niño o niña",
                    "3  Elige sus apps"};
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setBackground(Ui.round(0xFFF4F5FB, dp(16)));
            list.setPadding(dp(16), dp(10), dp(16), dp(10));
            for (String st : steps) {
                TextView tv = Ui.text(this, st, 15, Ui.TEXT, Ui.bold(this));
                tv.setPadding(0, dp(6), 0, dp(6));
                list.addView(tv);
            }
            card.addView(list, Ui.lp(-1, -2, dp(18)));
        }

        TextView go = Ui.button(this, resuming ? "Ingresar clave" : "Comenzar", true);
        go.setOnClickListener(v -> {
            Intent i = new Intent(this, PinActivity.class)
                    .putExtra(PinActivity.EXTRA_MODE, resuming ? PinActivity.MODE_VERIFY : PinActivity.MODE_CREATE)
                    .putExtra(PinActivity.EXTRA_CANCELLABLE, resuming);
            startActivityForResult(i, resuming ? REQ_PIN_VERIFY : REQ_PIN_NEW);
        });
        card.addView(go, Ui.lp(-1, -2, dp(22)));
    }

    private void showName() {
        card.addView(Ui.title(this, "¿Para quién es el teléfono?"), Ui.lp(-1, -2));
        card.addView(Ui.body(this, "Su nombre aparecerá en el saludo de la pantalla de inicio."),
                Ui.lp(-1, -2, dp(6)));

        card.addView(Ui.label(this, "Nombre del niño o niña"));
        EditText name = Ui.input(this, "Ej.: Sofía");
        name.setText(prefs.childName());
        card.addView(name, Ui.lp(-1, -2));

        card.addView(Ui.label(this, "Elige los colores"));
        card.addView(Ui.themePicker(this, prefs.theme(), t -> {
            prefs.setTheme(t);
            background.setThemeIndex(t);
        }), Ui.lp(-1, -2));

        card.addView(Ui.label(this, "Tamaño de los íconos"));
        card.addView(Ui.chips(this, new String[]{"Grandes", "Medianos", "Pequeños"},
                new int[]{2, 3, 4}, prefs.columns(), prefs::setColumns), Ui.lp(-1, -2));

        TextView next = Ui.button(this, "Siguiente: elegir apps", true);
        next.setOnClickListener(v -> {
            prefs.setChildName(name.getText().toString());
            hideKeyboard(name);
            prefs.touchAdultSession();
            startActivityForResult(new Intent(this, AppPickerActivity.class), REQ_APPS);
        });
        card.addView(next, Ui.lp(-1, -2, dp(24)));
    }

    private void showDone() {
        TextView emoji = Ui.text(this, "🎉", 48, Color.BLACK, Ui.semi(this));
        emoji.setGravity(Gravity.CENTER);
        card.addView(emoji, Ui.lp(-1, -2));
        TextView t = Ui.title(this, "¡Todo listo!");
        t.setGravity(Gravity.CENTER);
        card.addView(t, Ui.lp(-1, -2, dp(4)));

        TextView how = Ui.body(this, "Para volver a los ajustes, mantén presionado el candado 🔒 de la "
                + "esquina superior derecha del inicio y escribe tu clave.");
        how.setGravity(Gravity.CENTER);
        card.addView(how, Ui.lp(-1, -2, dp(8)));

        card.addView(Ui.label(this, "Protección del teléfono"));
        statusBox = new LinearLayout(this);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        StatusList.fill(this, statusBox);
        card.addView(statusBox, Ui.lp(-1, -2));

        TextView go = Ui.button(this, "Ir al inicio", true);
        go.setOnClickListener(v -> {
            prefs.setSetupDone(true);
            prefs.endAdultSession();
            finish();
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        });
        card.addView(go, Ui.lp(-1, -2, dp(22)));
    }

    private void hideKeyboard(View v) {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
