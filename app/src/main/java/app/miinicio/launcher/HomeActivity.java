package app.miinicio.launcher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The child's only screen: clock, greeting and the apps the adult chose. */
public class HomeActivity extends Activity {
    private static final long HOLD_TO_UNLOCK_MS = 1500;

    private Prefs prefs;
    private BackgroundView background;
    private TextView dateView, greeting, emptyView;
    private TextClock clock;
    private ImageView lock;
    private GridView grid;
    private final List<AppEntry> apps = new ArrayList<>();
    private final AppsAdapter adapter = new AppsAdapter();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastHint;
    private boolean holdPending;

    private final Runnable openPin = () -> {
        holdPending = false;
        lock.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        resetLock();
        startActivity(new Intent(this, PinActivity.class)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_OPEN_ADMIN));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    };

    private final Runnable minuteTick = new Runnable() {
        @Override
        public void run() {
            updateDate();
            handler.postDelayed(this, 30_000);
        }
    };

    private final BroadcastReceiver packagesChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            loadApps();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        Ui.edgeToEdge(this);
        setContentView(buildLayout());

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(packagesChanged, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(packagesChanged, f);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back home always returns the phone to child mode.
        prefs.endAdultSession();
        Protection.ensureGuard(this);

        if (!prefs.isSetupDone()) {
            startActivity(new Intent(this, SetupActivity.class));
        }
        applyLook();
        loadApps();
        handler.post(minuteTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(minuteTick);
        handler.removeCallbacks(openPin);
        holdPending = false;
        resetLock();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(packagesChanged);
        } catch (IllegalArgumentException ignored) {
            // Already gone.
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (grid != null) grid.smoothScrollToPosition(0);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        // This is home: there is nowhere to go back to.
    }

    // ------------------------------------------------------------------ layout

    private View buildLayout() {
        FrameLayout root = new FrameLayout(this);
        background = new BackgroundView(this);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        Ui.padAroundSystemBars(col, dp(18), dp(10), dp(18), 0);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // Top row: date on the left, the adult's padlock on the right.
        FrameLayout top = new FrameLayout(this);
        dateView = Ui.text(this, "", 15, Color.WHITE, Ui.bold(this));
        dateView.setBackground(Ui.round(0x2BFFFFFF, dp(20)));
        dateView.setPadding(dp(14), dp(6), dp(14), dp(7));
        top.addView(dateView, new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL));

        lock = new ImageView(this);
        lock.setImageResource(R.drawable.ic_lock);
        lock.setColorFilter(Color.WHITE);
        lock.setAlpha(0.5f);
        lock.setPadding(dp(11), dp(11), dp(11), dp(11));
        lock.setBackground(Ui.oval(0x26FFFFFF));
        lock.setContentDescription("Acceso para adultos");
        lock.setOnTouchListener(this::onLockTouch);
        top.addView(lock, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.END | Gravity.CENTER_VERTICAL));
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));

        clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 68);
        clock.setTextColor(Color.WHITE);
        clock.setTypeface(Ui.black(this));
        clock.setGravity(Gravity.CENTER);
        clock.setShadowLayer(dp(8), 0, dp(2), 0x33000000);
        col.addView(clock, Ui.lp(-1, -2, dp(4)));

        greeting = Ui.text(this, "", 26, Color.WHITE, Ui.black(this));
        greeting.setGravity(Gravity.CENTER);
        greeting.setShadowLayer(dp(6), 0, dp(1), 0x33000000);
        greeting.setSingleLine(true);
        greeting.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(greeting, Ui.lp(-1, -2, -dp(6)));

        FrameLayout gridHost = new FrameLayout(this);
        grid = new GridView(this);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(dp(16));
        grid.setHorizontalSpacing(dp(14));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setClipToPadding(false);
        grid.setPadding(dp(4), dp(20), dp(4), dp(36));
        grid.setVerticalScrollBarEnabled(false);
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid.setAdapter(adapter);
        gridHost.addView(grid, new FrameLayout.LayoutParams(-1, -1));

        emptyView = Ui.text(this, "Aún no hay apps aquí 🙂\nPídele a un adulto que las agregue.",
                20, Color.WHITE, Ui.bold(this));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLineSpacing(dp(4), 1f);
        emptyView.setVisibility(View.GONE);
        gridHost.addView(emptyView, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        col.addView(gridHost, new LinearLayout.LayoutParams(-1, 0, 1f));
        return root;
    }

    private void applyLook() {
        background.setThemeIndex(prefs.theme());
        String name = prefs.childName();
        greeting.setText(name.isEmpty() ? "¡Hola! 👋" : "¡Hola, " + name + "! 👋");
        updateDate();
    }

    private void updateDate() {
        String s = new SimpleDateFormat("EEEE d 'de' MMMM", Locale.forLanguageTag("es"))
                .format(new Date());
        if (!s.isEmpty()) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        dateView.setText(s);
    }

    private void loadApps() {
        apps.clear();
        for (String flat : prefs.apps()) {
            AppEntry e = AppEntry.load(this, flat);
            if (e != null) apps.add(e);
        }
        grid.setNumColumns(prefs.columns());
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(apps.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // ------------------------------------------------------------------ padlock

    private boolean onLockTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                v.animate().scaleX(1.35f).scaleY(1.35f).alpha(1f).setDuration(HOLD_TO_UNLOCK_MS).start();
                holdPending = true;
                handler.postDelayed(openPin, HOLD_TO_UNLOCK_MS);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (holdPending) {
                    holdPending = false;
                    handler.removeCallbacks(openPin);
                    long now = System.currentTimeMillis();
                    if (now - lastHint > 4000) {
                        lastHint = now;
                        Toast.makeText(this, "🔒 Solo para adultos: mantén presionado",
                                Toast.LENGTH_SHORT).show();
                    }
                }
                resetLock();
                return true;
            default:
                return true;
        }
    }

    private void resetLock() {
        if (lock == null) return;
        lock.animate().cancel();
        lock.animate().scaleX(1f).scaleY(1f).alpha(0.5f).setDuration(200).start();
    }

    // ------------------------------------------------------------------ app cards

    private void launch(View card, AppEntry app) {
        try {
            ActivityOptions o = ActivityOptions.makeScaleUpAnimation(card, 0, 0,
                    card.getWidth(), card.getHeight());
            startActivity(app.launchIntent(), o.toBundle());
        } catch (Exception ex) {
            Toast.makeText(this, "No se pudo abrir " + app.label, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    /** Label that shrinks its text so no single word has to be split across lines. */
    private static final class FitWordsLabel extends TextView {
        private final float basePx;
        private final android.graphics.Paint probe = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        FitWordsLabel(Context c, float baseSp) {
            super(c);
            basePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, baseSp,
                    c.getResources().getDisplayMetrics());
            setTextSize(TypedValue.COMPLEX_UNIT_PX, basePx);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int avail = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            if (avail > 0 && MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
                probe.set(getPaint());
                String[] words = getText().toString().split("\\s+");
                float size = basePx, min = basePx * 0.6f, step = basePx * 0.05f;
                while (size > min) {
                    probe.setTextSize(size);
                    float widest = 0;
                    for (String w : words) widest = Math.max(widest, probe.measureText(w));
                    if (widest <= avail) break;
                    size -= step;
                }
                if (Math.abs(getTextSize() - size) > 0.5f) setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private static final class Holder {
        LinearLayout card;
        FrameLayout bubble;
        ImageView icon;
        TextView label;
        int columns;
    }

    private final class AppsAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return apps.size();
        }

        @Override
        public Object getItem(int position) {
            return apps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            int cols = prefs.columns();
            Holder h = convertView == null ? null : (Holder) convertView.getTag();
            if (h == null || h.columns != cols) {
                h = createCard(cols);
                convertView = h.card;
            }
            AppEntry app = apps.get(position);
            int color = Themes.CARD_COLORS[position % Themes.CARD_COLORS.length];
            h.card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF),
                    Ui.round(color, dp(28)), Ui.round(Color.WHITE, dp(28))));
            h.icon.setImageDrawable(app.icon);
            h.label.setText(app.label);
            h.card.setContentDescription(app.label);
            final View card = h.card;
            h.card.setOnClickListener(v -> launch(card, app));
            return convertView;
        }

        private Holder createCard(int cols) {
            Holder h = new Holder();
            h.columns = cols;
            int bubble = cols == 2 ? 112 : cols == 3 ? 84 : 64;
            int icon = cols == 2 ? 84 : cols == 3 ? 62 : 46;
            float text = cols == 2 ? 19 : cols == 3 ? 15 : 13;

            h.card = new LinearLayout(HomeActivity.this);
            h.card.setOrientation(LinearLayout.VERTICAL);
            h.card.setGravity(Gravity.CENTER_HORIZONTAL);
            h.card.setPadding(dp(8), dp(14), dp(8), dp(12));
            h.card.setElevation(dp(6));
            h.card.setClickable(true);
            h.card.setLayoutParams(new AbsListView.LayoutParams(-1, -2));
            Ui.bounceOnPress(h.card);

            h.bubble = new FrameLayout(HomeActivity.this);
            GradientDrawable circle = Ui.oval(Color.WHITE);
            h.bubble.setBackground(circle);
            h.bubble.setElevation(dp(2));
            h.icon = new ImageView(HomeActivity.this);
            h.icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            h.bubble.addView(h.icon, new FrameLayout.LayoutParams(dp(icon), dp(icon), Gravity.CENTER));
            h.card.addView(h.bubble, new LinearLayout.LayoutParams(dp(bubble), dp(bubble)));

            h.label = new FitWordsLabel(HomeActivity.this, text);
            h.label.setTextColor(Themes.CARD_TEXT);
            h.label.setTypeface(Ui.black(HomeActivity.this));
            h.label.setGravity(Gravity.CENTER);
            h.label.setLines(2);
            h.label.setEllipsize(TextUtils.TruncateAt.END);
            h.label.setLineSpacing(0, 0.9f);
            // Same height for every card even when a long name is drawn smaller.
            h.label.setMinHeight(h.label.getLineHeight() * 2 + h.label.getPaddingTop() + h.label.getPaddingBottom());
            h.card.addView(h.label, Ui.lp(-1, -2, dp(8)));
            h.card.setTag(h);
            return h;
        }
    }
}
