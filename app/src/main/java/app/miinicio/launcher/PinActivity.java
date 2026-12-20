package app.miinicio.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Number pad for the adult's PIN. Modes: open the adult panel, just verify, create a new PIN,
 * or change it (asks for the current one first).
 */
public class PinActivity extends Activity {
    static final String EXTRA_MODE = "mode";
    static final String EXTRA_CANCELLABLE = "cancellable";
    static final int MODE_OPEN_ADMIN = 0;
    static final int MODE_VERIFY = 1;
    static final int MODE_CREATE = 2;
    static final int MODE_CHANGE = 3;

    private static final int MIN_LEN = 4;
    private static final int MAX_LEN = 8;
    private static final int STAGE_VERIFY = 0;
    private static final int STAGE_NEW = 1;
    private static final int STAGE_CONFIRM = 2;

    private Prefs prefs;
    private int mode;
    private int stage;
    private boolean cancellable;
    private boolean lockedOut;
    private final StringBuilder entry = new StringBuilder();
    private String firstNew;

    private TextView title, subtitle, error, forgot;
    private LinearLayout dots, pad;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable lockoutTick = this::updateLockout;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Ui.edgeToEdge(this);
        prefs = Prefs.get(this);
        mode = getIntent().getIntExtra(EXTRA_MODE, MODE_VERIFY);
        cancellable = getIntent().getBooleanExtra(EXTRA_CANCELLABLE, true);
        stage = (mode == MODE_CREATE || !prefs.hasPin()) ? STAGE_NEW : STAGE_VERIFY;
        setContentView(buildLayout());
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateLockout();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(lockoutTick);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Turned the phone: same keypad and same digits typed, laid out for the new shape.
        CharSequence err = error.getText();
        setContentView(buildLayout());
        refresh();
        error.setText(err);
        updateLockout();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (!cancellable) return;
        setResult(RESULT_CANCELED);
        finish();
    }

    // ------------------------------------------------------------------ layout

    private View buildLayout() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF3A3C94, 0xFF16173F}));
        boolean land = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;

        // Portrait: one column. Landscape: texts on the left, keypad on the right.
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        Ui.padAroundSystemBars(main, dp(24), dp(12), dp(24), dp(land ? 12 : 20));
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        main.addView(col, land ? new LinearLayout.LayoutParams(0, -1, 1f) : new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView cancel = Ui.text(this, "✕  Cancelar", 16, 0xCCFFFFFF, Ui.bold(this));
        cancel.setPadding(dp(4), dp(10), dp(12), dp(10));
        cancel.setOnClickListener(v -> onBackPressed());
        cancel.setVisibility(cancellable ? View.VISIBLE : View.INVISIBLE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.gravity = Gravity.START;
        col.addView(cancel, clp);

        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_lock);
        icon.setColorFilter(Color.WHITE);
        icon.setPadding(dp(16), dp(16), dp(16), dp(16));
        icon.setBackground(Ui.oval(0x26FFFFFF));
        col.addView(icon, new LinearLayout.LayoutParams(dp(land ? 56 : 68), dp(land ? 56 : 68)));

        title = Ui.text(this, "", 25, Color.WHITE, Ui.black(this));
        title.setGravity(Gravity.CENTER);
        col.addView(title, Ui.lp(-1, -2, dp(land ? 10 : 14)));

        subtitle = Ui.text(this, "", 15, 0xCCFFFFFF, Ui.semi(this));
        subtitle.setGravity(Gravity.CENTER);
        col.addView(subtitle, Ui.lp(-1, -2, dp(4)));

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        col.addView(dots, Ui.lp(-1, dp(30), dp(land ? 16 : 22)));

        error = Ui.text(this, "", 14, 0xFFFFB9B9, Ui.bold(this));
        error.setGravity(Gravity.CENTER);
        error.setMinLines(2);
        col.addView(error, Ui.lp(-1, -2, dp(8)));

        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        LinearLayout keys = col;
        if (land) {
            keys = new LinearLayout(this);
            keys.setOrientation(LinearLayout.VERTICAL);
            keys.setGravity(Gravity.CENTER);
            main.addView(keys, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        pad = buildPad();
        keys.addView(pad, new LinearLayout.LayoutParams(-2, -2));

        forgot = Ui.text(this, "¿Olvidaste la clave?", 14, 0x99FFFFFF, Ui.bold(this));
        forgot.setPadding(dp(12), dp(land ? 8 : 14), dp(12), dp(4));
        forgot.setOnClickListener(v -> showForgotHelp());
        keys.addView(forgot, new LinearLayout.LayoutParams(-2, -2));
        return root;
    }

    /** Key size that lets the whole keypad fit the screen height (small phones, landscape). */
    private int keySizeDp(int marginDp) {
        Configuration c = getResources().getConfiguration();
        boolean land = c.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int reserved = land ? 90 : 360; // status bar, forgot link, and in portrait the texts above
        int fit = (c.screenHeightDp - reserved) / 4 - 2 * marginDp;
        return Math.max(48, Math.min(76, fit));
    }

    private LinearLayout buildPad() {
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"<", "0", "OK"}};
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        int mDp = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 6 : 9;
        int size = dp(keySizeDp(mDp)), m = dp(mDp);
        for (String[] row : keys) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            for (String k : row) {
                FrameLayout key = new FrameLayout(this);
                int fill = "OK".equals(k) ? 0xFF4CD4A0 : 0x1FFFFFFF;
                key.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF),
                        Ui.oval(fill), Ui.oval(Color.WHITE)));
                key.setClickable(true);
                if ("<".equals(k) || "OK".equals(k)) {
                    ImageView iv = new ImageView(this);
                    iv.setImageResource("<".equals(k) ? R.drawable.ic_backspace : R.drawable.ic_check);
                    iv.setColorFilter(Color.WHITE);
                    key.addView(iv, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
                    key.setContentDescription("<".equals(k) ? "Borrar" : "Aceptar");
                } else {
                    TextView t = Ui.text(this, k, 30, Color.WHITE, Ui.bold(this));
                    t.setGravity(Gravity.CENTER);
                    key.addView(t, new FrameLayout.LayoutParams(-1, -1));
                }
                key.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    onKey(k);
                });
                if ("<".equals(k)) {
                    key.setOnLongClickListener(v -> {
                        entry.setLength(0);
                        updateDots();
                        return true;
                    });
                }
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(size, size);
                p.setMargins(m, m, m, m);
                r.addView(key, p);
            }
            grid.addView(r);
        }
        return grid;
    }

    // ------------------------------------------------------------------ logic

    private void onKey(String k) {
        if (lockedOut && stage == STAGE_VERIFY) return;
        if ("<".equals(k)) {
            if (entry.length() > 0) entry.setLength(entry.length() - 1);
            updateDots();
            return;
        }
        if ("OK".equals(k)) {
            submit();
            return;
        }
        if (entry.length() < MAX_LEN) {
            entry.append(k);
            error.setText("");
            updateDots();
        }
    }

    private void submit() {
        String pin = entry.toString();
        if (pin.length() < MIN_LEN) {
            fail("La clave tiene entre 4 y 8 números");
            return;
        }
        switch (stage) {
            case STAGE_VERIFY:
                if (prefs.checkPin(pin)) {
                    prefs.resetFailures();
                    onVerified();
                } else {
                    long until = prefs.registerFailure();
                    int left = 5 - (prefs.failedAttempts() % 5);
                    fail(until > 0 ? "Clave incorrecta" : "Clave incorrecta · " + left
                            + (left == 1 ? " intento" : " intentos") + " antes de esperar");
                    updateLockout();
                }
                break;
            case STAGE_NEW:
                firstNew = pin;
                stage = STAGE_CONFIRM;
                entry.setLength(0);
                refresh();
                break;
            case STAGE_CONFIRM:
                if (pin.equals(firstNew)) {
                    prefs.setPin(pin);
                    Toast.makeText(this, "✅ Clave guardada", Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                } else {
                    stage = STAGE_NEW;
                    firstNew = null;
                    entry.setLength(0);
                    refresh();
                    fail("Las claves no coinciden. Vuelve a intentarlo");
                }
                break;
            default:
                break;
        }
    }

    private void onVerified() {
        entry.setLength(0);
        if (mode == MODE_OPEN_ADMIN) {
            prefs.startAdultSession();
            startActivity(new Intent(this, AdminActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        } else if (mode == MODE_CHANGE) {
            stage = STAGE_NEW;
            refresh();
        } else {
            setResult(RESULT_OK);
            finish();
        }
    }

    private void fail(String msg) {
        entry.setLength(0);
        updateDots();
        error.setText(msg);
        Ui.shake(dots);
        dots.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    private void refresh() {
        switch (stage) {
            case STAGE_VERIFY:
                title.setText(mode == MODE_OPEN_ADMIN ? "Acceso para adultos" : "Ingresa tu clave");
                subtitle.setText(mode == MODE_CHANGE ? "Primero escribe tu clave actual"
                        : "Escribe la clave del adulto tutor");
                break;
            case STAGE_NEW:
                title.setText(mode == MODE_CHANGE ? "Nueva clave" : "Crea tu clave de adulto");
                subtitle.setText("Elige de 4 a 8 números y no se la muestres al niño");
                break;
            default:
                title.setText("Repite la clave");
                subtitle.setText("Escríbela otra vez para confirmar");
                break;
        }
        forgot.setVisibility(stage == STAGE_VERIFY ? View.VISIBLE : View.INVISIBLE);
        updateDots();
    }

    private void updateDots() {
        dots.removeAllViews();
        int n = Math.max(MIN_LEN, entry.length());
        for (int i = 0; i < n; i++) {
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (i < entry.length()) g.setColor(Color.WHITE);
            else g.setStroke(dp(2), 0x88FFFFFF);
            d.setBackground(g);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(16), dp(16));
            p.setMargins(dp(8), 0, dp(8), 0);
            dots.addView(d, p);
        }
    }

    private void updateLockout() {
        handler.removeCallbacks(lockoutTick);
        long left = prefs.lockoutUntil() - Clock.now();
        boolean wasLocked = lockedOut;
        lockedOut = stage == STAGE_VERIFY && left > 0;
        pad.setAlpha(lockedOut ? 0.35f : 1f);
        if (lockedOut) {
            long s = (left + 999) / 1000;
            String time = s >= 60 ? (s / 60) + " min " + (s % 60) + " s" : s + " s";
            error.setText("Demasiados intentos. Espera " + time);
            handler.postDelayed(lockoutTick, 1000);
        } else if (wasLocked) {
            error.setText("");
        }
    }

    private void showForgotHelp() {
        new AlertDialog.Builder(this)
                .setTitle("¿Olvidaste la clave?")
                .setMessage("Por seguridad, la clave solo se puede borrar desde un computador "
                        + "con depuración USB autorizada. Conecta el teléfono y ejecuta el "
                        + "script \"restablecer_clave\" que viene con Mi Inicio, o este comando:\n\n"
                        + "adb shell am broadcast -a app.miinicio.launcher.RESET_PIN "
                        + "-n app.miinicio.launcher/.AdbCommandReceiver\n\n"
                        + "Después podrás crear una clave nueva. Las apps elegidas se conservan.")
                .setPositiveButton("Entendido", null)
                .show();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
