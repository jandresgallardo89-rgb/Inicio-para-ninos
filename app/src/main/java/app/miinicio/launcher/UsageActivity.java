package app.miinicio.launcher;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Screen time for the adult: today, the last 7 days, time per app and what happened. */
public class UsageActivity extends Activity {
    private static final int DAYS = 7;

    private Prefs prefs;
    private String[] dayKeys;
    private String[] dayTitles;
    private int selected = DAYS - 1;
    private TextView appsTitle, logTitle;
    private LinearLayout appsBox, logBox;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable sessionCheck = new Runnable() {
        @Override
        public void run() {
            if (!prefs.isAdultSessionActive()) {
                finish();
                return;
            }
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
        handler.post(sessionCheck);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(sessionCheck);
    }

    private ScrollView buildLayout() {
        long now = Clock.now();
        UsageStore store = UsageStore.get(this);
        dayKeys = UsageStore.lastDayKeys(now, DAYS);
        dayTitles = new String[DAYS];
        String[] letters = new String[DAYS];
        String[] spoken = new String[DAYS];
        long[] totals = new long[DAYS];
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, -(DAYS - 1));
        SimpleDateFormat fmt = new SimpleDateFormat("EEEE d", Locale.forLanguageTag("es"));
        for (int i = 0; i < DAYS; i++) {
            String name = fmt.format(c.getTime());
            name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            boolean today = i == DAYS - 1;
            dayTitles[i] = today ? "Hoy" : name;
            spoken[i] = today ? "Hoy" : name;
            letters[i] = today ? "Hoy" : Schedule.DAY_LETTERS[Schedule.dayIndex(c)];
            totals[i] = store.total(dayKeys[i]);
            c.add(Calendar.DAY_OF_MONTH, 1);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.ADULT_BG);
        LinearLayout col = new Ui.MaxWidthLayout(this, Ui.readableWidth(this));
        col.setPadding(dp(18), dp(20), dp(18), dp(32));
        scroll.addView(col, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));

        TextView back = Ui.text(this, "‹  Volver al panel", 15, Ui.ACCENT, Ui.bold(this));
        back.setPadding(0, dp(4), dp(12), dp(10));
        back.setOnClickListener(v -> finish());
        col.addView(back, new LinearLayout.LayoutParams(-2, -2));
        col.addView(Ui.title(this, "Tiempo de pantalla"));
        TextView how = Ui.body(this, "Cuenta el tiempo en modo niño con la pantalla encendida y "
                + "desbloqueada. El tiempo que usas tú en modo adulto no cuenta.");
        how.setTextSize(13);
        col.addView(how, Ui.lp(-1, -2, dp(4)));

        // Today, as one big number.
        LinearLayout today = card(col);
        today.addView(Ui.text(this, "Hoy", 15, Ui.TEXT_SOFT, Ui.bold(this)));
        today.addView(Ui.text(this, Schedule.duration(totals[DAYS - 1]), 40, Ui.TEXT, Ui.black(this)));
        long allowance = Schedule.allowanceMs(prefs);
        String sub = allowance < 0 ? "Sin límite diario"
                : "Límite de hoy: " + Schedule.duration(allowance) + " · quedan "
                + Schedule.duration(Math.max(0, allowance - totals[DAYS - 1]) + 59_999);
        if (prefs.scheduleEnabled()) {
            sub += "\nHorario: " + Schedule.clock(this, prefs.scheduleStart()) + " a "
                    + Schedule.clock(this, prefs.scheduleEnd());
        }
        today.addView(Ui.body(this, sub), Ui.lp(-1, -2, dp(2)));

        // Last 7 days.
        LinearLayout week = card(col);
        week.addView(Ui.text(this, "Últimos 7 días", 18, Ui.TEXT, Ui.black(this)));
        long sum = 0;
        int used = 0;
        for (long t : totals) {
            sum += t;
            if (t > 0) used++;
        }
        TextView avg = Ui.body(this, used == 0 ? "Todavía no hay datos de días anteriores."
                : "Promedio: " + Schedule.duration(sum / used) + " por día de uso. Toca una columna para ver ese día.");
        avg.setTextSize(13);
        week.addView(avg, Ui.lp(-1, -2, dp(2)));
        BarChartView chart = new BarChartView(this);
        chart.setPadding(dp(2), dp(4), dp(2), 0);
        chart.setData(totals, letters, spoken, prefs.dailyLimitMinutes() > 0 ? prefs.dailyLimitMinutes() * 60_000L : -1,
                selected);
        chart.setOnSelect(i -> {
            selected = i;
            fillDay();
        });
        week.addView(chart, Ui.lp(-1, dp(190), dp(12)));

        // Per app and log for the selected day.
        LinearLayout apps = card(col);
        appsTitle = Ui.text(this, "", 18, Ui.TEXT, Ui.black(this));
        apps.addView(appsTitle);
        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        apps.addView(appsBox, Ui.lp(-1, -2, dp(6)));

        LinearLayout log = card(col);
        logTitle = Ui.text(this, "", 18, Ui.TEXT, Ui.black(this));
        log.addView(logTitle);
        logBox = new LinearLayout(this);
        logBox.setOrientation(LinearLayout.VERTICAL);
        log.addView(logBox, Ui.lp(-1, -2, dp(6)));

        fillDay();
        return scroll;
    }

    private void fillDay() {
        prefs.touchAdultSession();
        String day = dayKeys[selected];
        String title = dayTitles[selected];
        UsageStore store = UsageStore.get(this);

        appsTitle.setText(title + " · por app");
        appsBox.removeAllViews();
        List<Map.Entry<String, Long>> list = store.apps(day);
        long top = list.isEmpty() ? 1 : Math.max(1, list.get(0).getValue());
        for (Map.Entry<String, Long> e : list) {
            if (e.getValue() < 30_000) continue; // less than half a minute: noise
            appsBox.addView(appRow(e.getKey(), e.getValue(), top));
        }
        if (appsBox.getChildCount() == 0) {
            appsBox.addView(Ui.body(this, "No se usó el teléfono este día."));
        }

        logTitle.setText(title + " · lo que pasó");
        logBox.removeAllViews();
        List<String[]> lines = store.logFor(day);
        int shown = 0;
        for (String[] line : lines) {
            if (shown++ >= 80) break;
            logBox.addView(logRow(line[0], line[1]));
        }
        if (lines.isEmpty()) logBox.addView(Ui.body(this, "Sin actividad registrada este día."));
    }

    private LinearLayout appRow(String pkg, long ms, long top) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        ImageView icon = new ImageView(this);
        String name;
        if (pkg.equals(getPackageName())) {
            name = "Pantalla de inicio";
            icon.setImageResource(R.mipmap.ic_launcher);
        } else {
            name = pkg;
            try {
                PackageManager pm = getPackageManager();
                name = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
                Drawable d = pm.getApplicationInfo(pkg, 0).loadIcon(pm);
                icon.setImageDrawable(d);
            } catch (PackageManager.NameNotFoundException ignored) {
                icon.setImageResource(R.mipmap.ic_launcher);
                name = pkg + " (desinstalada)";
            }
        }
        row.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        TextView n = Ui.text(this, name, 15, Ui.TEXT, Ui.bold(this));
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        line.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        line.addView(Ui.text(this, Schedule.duration(ms), 15, Ui.TEXT, Ui.black(this)));
        texts.addView(line);

        LinearLayout bar = new LinearLayout(this);
        float frac = Math.min(1f, ms / (float) top);
        View fill = new View(this);
        fill.setBackground(Ui.round(Ui.ACCENT, dp(3)));
        bar.addView(fill, new LinearLayout.LayoutParams(0, -1, frac));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f - frac));
        texts.addView(bar, Ui.lp(-1, dp(6), dp(5)));

        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = dp(12);
        row.addView(texts, tl);
        row.setContentDescription(name + ": " + Schedule.duration(ms));
        return row;
    }

    private LinearLayout logRow(String time, String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(5), 0, dp(5));
        TextView t = Ui.text(this, time, 14, Ui.TEXT_SOFT, Ui.bold(this));
        row.addView(t, new LinearLayout.LayoutParams(dp(54), -2));
        int color = text.startsWith("Se bloqueó") || text.startsWith("Bloqueada") || text.startsWith("Intentó")
                ? Ui.DANGER : text.startsWith("Aviso") || text.startsWith("Se acabó") || text.startsWith("Terminó")
                ? Ui.WARN : Ui.TEXT;
        TextView body = Ui.text(this, text, 14, color, Ui.semi(this));
        row.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }

    private LinearLayout card(LinearLayout col) {
        LinearLayout card = Ui.card(this);
        col.addView(card, Ui.lp(-1, -2, dp(16)));
        return card;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
