package app.miinicio.launcher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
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

/**
 * The child's only screen: clock, greeting and the apps the adult chose. Turns with the
 * phone (portrait or landscape, as the phone's own rotation setting allows) and shows a
 * friendly "time to rest" screen outside the allowed hours or once the daily time is used.
 */
public class HomeActivity extends Activity {
    private static final long HOLD_TO_UNLOCK_MS = 1500;

    private Prefs prefs;
    private BackgroundView background;
    private TextView dateView, greeting, emptyView, timeChip, restEmoji, restTitle, restText;
    private TextClock clock;
    private ImageView lock;
    private AutoGrid grid;
    private View restPanel;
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
            refreshTime();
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
        handler.removeCallbacks(minuteTick);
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
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Turned the phone (or resized the window): same screen, laid out for the new shape.
        handler.removeCallbacks(openPin);
        holdPending = false;
        setContentView(buildLayout());
        applyLook();
        loadApps();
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

    /** Tablets get bigger cards and text; phones keep the sizes they were designed with. */
    private float scale = 1f, headerScale = 1f;

    private void computeScale() {
        int sw = getResources().getConfiguration().smallestScreenWidthDp;
        scale = sw >= 720 ? 1.5f : sw >= 600 ? 1.3f : 1f;
        headerScale = 1f + (scale - 1f) * 0.6f;
    }

    private int sdp(float v) {
        return dp(v * scale);
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private View buildLayout() {
        FrameLayout root = new FrameLayout(this);
        background = new BackgroundView(this);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));

        boolean land = isLandscape();
        computeScale();
        float hs = headerScale;
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        Ui.padAroundSystemBars(main, dp(18), dp(10), dp(18), 0);
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));

        // Header: date and padlock, clock, greeting, time left. On top in portrait,
        // as a column on the left in landscape.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        if (land) {
            int w = Math.max(250, Math.min(Math.round(380 * hs), Math.round(getResources().getConfiguration().screenWidthDp * 0.36f)));
            main.addView(header, new LinearLayout.LayoutParams(dp(w), -1));
            header.setPadding(0, 0, dp(12), dp(12));
        } else {
            main.addView(header, new LinearLayout.LayoutParams(-1, -2));
        }

        // Top row: date on the left, the adult's padlock on the right.
        FrameLayout top = new FrameLayout(this);
        dateView = Ui.text(this, "", 15 * hs, Color.WHITE, Ui.bold(this));
        dateView.setBackground(Ui.round(0x2BFFFFFF, dp(20)));
        dateView.setPadding(dp(14), dp(6), dp(14), dp(7));
        dateView.setSingleLine(true);
        dateView.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams dateLp = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL);
        dateLp.rightMargin = dp(54);
        top.addView(dateView, dateLp);

        lock = new ImageView(this);
        lock.setImageResource(R.drawable.ic_lock);
        lock.setColorFilter(Color.WHITE);
        lock.setAlpha(0.5f);
        lock.setPadding(dp(11), dp(11), dp(11), dp(11));
        lock.setBackground(Ui.oval(0x26FFFFFF));
        lock.setContentDescription("Acceso para adultos");
        lock.setOnTouchListener(this::onLockTouch);
        top.addView(lock, new FrameLayout.LayoutParams(dp(46 * hs), dp(46 * hs), Gravity.END | Gravity.CENTER_VERTICAL));
        header.addView(top, new LinearLayout.LayoutParams(-1, -2));

        if (land) header.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, (land ? 62 : 68) * scale);
        clock.setTextColor(Color.WHITE);
        clock.setTypeface(Ui.black(this));
        clock.setGravity(Gravity.CENTER);
        clock.setShadowLayer(dp(8), 0, dp(2), 0x33000000);
        header.addView(clock, Ui.lp(-1, -2, dp(4)));

        greeting = Ui.text(this, "", (land ? 24 : 26) * hs, Color.WHITE, Ui.black(this));
        greeting.setGravity(Gravity.CENTER);
        greeting.setShadowLayer(dp(6), 0, dp(1), 0x33000000);
        greeting.setMaxLines(land ? 2 : 1);
        greeting.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(greeting, Ui.lp(-1, -2, -dp(6)));

        timeChip = Ui.text(this, "", 15 * hs, Color.WHITE, Ui.bold(this));
        timeChip.setBackground(Ui.round(0x2BFFFFFF, dp(20)));
        timeChip.setPadding(dp(14), dp(6), dp(14), dp(7));
        timeChip.setGravity(Gravity.CENTER);
        timeChip.setVisibility(View.GONE);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(-2, -2);
        chipLp.topMargin = dp(8);
        chipLp.gravity = Gravity.CENTER_HORIZONTAL;
        header.addView(timeChip, chipLp);

        if (land) header.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1.4f));

        FrameLayout gridHost = new FrameLayout(this);
        grid = new AutoGrid(this);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(sdp(16));
        grid.setHorizontalSpacing(sdp(14));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setClipToPadding(false);
        grid.setPadding(dp(4), land ? dp(12) : dp(20), dp(4), dp(36));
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

        gridHost.addView(buildRestPanel(), new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        if (land) main.addView(gridHost, new LinearLayout.LayoutParams(0, -1, 1f));
        else main.addView(gridHost, new LinearLayout.LayoutParams(-1, 0, 1f));
        return root;
    }

    /** Shown instead of the apps outside the allowed hours or when today's time is used up. */
    private View buildRestPanel() {
        LinearLayout panel = new Ui.MaxWidthLayout(this, sdp(460));
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(dp(24), dp(26), dp(24), dp(28));
        panel.setVisibility(View.GONE);

        restEmoji = Ui.text(this, "🌙", 64 * headerScale, Color.WHITE, Ui.black(this));
        restEmoji.setGravity(Gravity.CENTER);
        panel.addView(restEmoji);

        restTitle = Ui.text(this, "", 28 * headerScale, Color.WHITE, Ui.black(this));
        restTitle.setGravity(Gravity.CENTER);
        restTitle.setShadowLayer(dp(6), 0, dp(1), 0x33000000);
        panel.addView(restTitle, Ui.lp(-1, -2, dp(6)));

        restText = Ui.text(this, "", 18 * headerScale, 0xF2FFFFFF, Ui.bold(this));
        restText.setGravity(Gravity.CENTER);
        restText.setLineSpacing(dp(3), 1f);
        panel.addView(restText, Ui.lp(-1, -2, dp(8)));

        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(8), dp(8), dp(8), dp(24));
        wrap.addView(panel, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        restPanel = panel;
        return wrap;
    }

    private void applyLook() {
        background.setThemeIndex(prefs.theme());
        // The rest card takes the theme's deep colour so bubbles and stars do not show through.
        int[] g = Themes.GRADIENTS[prefs.theme()];
        GradientDrawable card = Ui.round((g[g.length - 1] & 0x00FFFFFF) | 0xD9000000, dp(32));
        card.setStroke(dp(1.5f), 0x4DFFFFFF);
        restPanel.setBackground(card);
        String name = prefs.childName();
        greeting.setText(name.isEmpty() ? "¡Hola! 👋" : "¡Hola, " + name + "! 👋");
        updateDate();
    }

    private void updateDate() {
        String s = new SimpleDateFormat("EEEE d 'de' MMMM", Locale.forLanguageTag("es"))
                .format(new Date(Clock.now()));
        if (!s.isEmpty()) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        dateView.setText(s);
    }

    private void loadApps() {
        apps.clear();
        for (String flat : prefs.apps()) {
            AppEntry e = AppEntry.load(this, flat);
            if (e != null) apps.add(e);
        }
        grid.setMinColumnWidth(sdp(minCardWidthDp(prefs.columns())));
        adapter.notifyDataSetChanged();
        refreshTime();
    }

    /** Narrowest card for each icon size: a phone in portrait fits 2, 3 or 4 of them. */
    static int minCardWidthDp(int size) {
        return size == 2 ? 140 : size == 3 ? 96 : 68;
    }

    /** Time left, or the rest screen when use is not allowed right now. */
    private void refreshTime() {
        if (grid == null) return;
        long now = Clock.now();
        Schedule.State state = prefs.isSetupDone() ? Schedule.state(this, now) : Schedule.State.OK;
        boolean ok = state == Schedule.State.OK;
        grid.setVisibility(ok ? View.VISIBLE : View.INVISIBLE);
        emptyView.setVisibility(ok && apps.isEmpty() ? View.VISIBLE : View.GONE);
        restPanel.setVisibility(ok ? View.GONE : View.VISIBLE);
        if (!ok) {
            String name = prefs.childName();
            if (state == Schedule.State.OUTSIDE_SCHEDULE) {
                restEmoji.setText("🌙");
                restTitle.setText("Es hora de descansar");
                restText.setText("Podrás volver a usarlo\n" + Schedule.when(this, Schedule.nextAllowedStart(prefs, now), now) + " 😊");
            } else {
                restEmoji.setText("⏰");
                restTitle.setText(name.isEmpty() ? "Se acabó el tiempo por hoy" : "¡Buen trabajo, " + name + "!");
                restText.setText(name.isEmpty() ? "Mañana tendrás más tiempo 😊"
                        : "Se acabó el tiempo por hoy.\nMañana tendrás más 😊");
            }
            restPanel.setContentDescription(restTitle.getText() + ". " + restText.getText());
            timeChip.setVisibility(View.GONE);
            return;
        }
        long byLimit = Schedule.remainingMs(this, now);
        long bySchedule = Schedule.msUntilScheduleEnd(prefs, now);
        if (byLimit == Long.MAX_VALUE && bySchedule == Long.MAX_VALUE) {
            timeChip.setVisibility(View.GONE);
        } else if (byLimit <= bySchedule) {
            timeChip.setText("⏳ Quedan " + Schedule.duration(byLimit + 59_999));
            timeChip.setVisibility(View.VISIBLE);
        } else {
            timeChip.setText("🌙 Hasta las " + Schedule.clock(this, prefs.scheduleEnd()));
            timeChip.setVisibility(View.VISIBLE);
        }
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

    /** Grid that fits as many columns as the width allows (more on tablets and in landscape). */
    private static final class AutoGrid extends GridView {
        private int minColumnWidth = 1;
        private int hSpacing;
        private int columns = -1;

        AutoGrid(Context c) {
            super(c);
        }

        void setMinColumnWidth(int px) {
            if (px != minColumnWidth) {
                minColumnWidth = px;
                requestLayout();
            }
        }

        @Override
        public void setHorizontalSpacing(int px) {
            super.setHorizontalSpacing(px);
            hSpacing = px;
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int avail = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            if (avail > 0) {
                int cols = Math.max(1, (avail + hSpacing) / (minColumnWidth + hSpacing));
                if (cols != columns) {
                    columns = cols;
                    setNumColumns(cols);
                }
            }
            super.onMeasure(widthSpec, heightSpec);
        }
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
            int bubble = cols == 2 ? 112 : cols == 3 ? 80 : 56;
            int icon = cols == 2 ? 84 : cols == 3 ? 58 : 40;
            float text = cols == 2 ? 19 : cols == 3 ? 15 : 13;

            h.card = new LinearLayout(HomeActivity.this);
            h.card.setOrientation(LinearLayout.VERTICAL);
            h.card.setGravity(Gravity.CENTER_HORIZONTAL);
            h.card.setPadding(sdp(6), sdp(14), sdp(6), sdp(12));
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
            h.bubble.addView(h.icon, new FrameLayout.LayoutParams(sdp(icon), sdp(icon), Gravity.CENTER));
            h.card.addView(h.bubble, new LinearLayout.LayoutParams(sdp(bubble), sdp(bubble)));

            h.label = new FitWordsLabel(HomeActivity.this, text * scale);
            h.label.setTextColor(Themes.CARD_TEXT);
            h.label.setTypeface(Ui.black(HomeActivity.this));
            h.label.setGravity(Gravity.CENTER);
            h.label.setLines(2);
            h.label.setEllipsize(TextUtils.TruncateAt.END);
            h.label.setLineSpacing(0, 0.9f);
            // Same height for every card even when a long name is drawn smaller.
            h.label.setMinHeight(h.label.getLineHeight() * 2 + h.label.getPaddingTop() + h.label.getPaddingBottom());
            h.card.addView(h.label, Ui.lp(-1, -2, sdp(8)));
            h.card.setTag(h);
            return h;
        }
    }
}
