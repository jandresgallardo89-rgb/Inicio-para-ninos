package app.miinicio.launcher;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Small view-building helpers shared by every screen (no support libraries needed). */
final class Ui {
    static final int ADULT_BG = 0xFFF3F5FA;
    static final int ACCENT = 0xFF5B5BD6;
    static final int ACCENT_SOFT = 0xFFE7E8FB;
    static final int TEXT = 0xFF23233A;
    static final int TEXT_SOFT = 0xFF6B6F86;
    static final int DANGER = 0xFFD64545;
    static final int WARN = 0xFFB36200;
    static final int CARD = 0xFFFFFFFF;

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    private static Typeface fontBlack, fontBold, fontSemi;

    /** Nunito from assets (res/font needs Android 8; assets work on Android 7). */
    private static Typeface font(Context c, String name) {
        try {
            return Typeface.createFromAsset(c.getApplicationContext().getAssets(), "fonts/" + name + ".ttf");
        } catch (RuntimeException e) {
            return Typeface.DEFAULT_BOLD;
        }
    }

    static Typeface black(Context c) {
        if (fontBlack == null) fontBlack = font(c, "nunito_black");
        return fontBlack;
    }

    static Typeface bold(Context c) {
        if (fontBold == null) fontBold = font(c, "nunito_extrabold");
        return fontBold;
    }

    static Typeface semi(Context c) {
        if (fontSemi == null) fontSemi = font(c, "nunito_semibold");
        return fontSemi;
    }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Rounded background with a touch ripple. */
    static Drawable pressable(Context c, int color, float radiusDp, int rippleColor) {
        GradientDrawable shape = round(color, dp(c, radiusDp));
        GradientDrawable mask = round(0xFFFFFFFF, dp(c, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask);
    }

    /** Child screens: content runs behind transparent status and navigation bars. */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity a) {
        Window w = a.getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarContrastEnforced(false);
            w.setStatusBarContrastEnforced(false);
        }
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    /**
     * Padding that also clears the status and navigation bars. (fitsSystemWindows would
     * replace the padding with the bar sizes, losing the side margins.)
     */
    @SuppressWarnings("deprecation")
    static void padAroundSystemBars(View v, int l, int t, int r, int b) {
        v.setPadding(l, t, r, b);
        v.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(l + insets.getSystemWindowInsetLeft(), t + insets.getSystemWindowInsetTop(),
                    r + insets.getSystemWindowInsetRight(), b + insets.getSystemWindowInsetBottom());
            return insets;
        });
    }

    /** Adult screens: light bars with dark icons. */
    @SuppressWarnings("deprecation")
    static void lightBars(Activity a) {
        Window w = a.getWindow();
        w.setStatusBarColor(ADULT_BG);
        w.setNavigationBarColor(ADULT_BG);
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 27) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        w.getDecorView().setSystemUiVisibility(flags);
    }

    /** Playful squash-and-bounce when a view is pressed. */
    static void bounceOnPress(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(280)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    static void shake(View v) {
        ObjectAnimator a = ObjectAnimator.ofFloat(v, "translationX", 0f, dp(v.getContext(), 14));
        a.setInterpolator(new android.view.animation.CycleInterpolator(4));
        a.setDuration(420);
        a.start();
    }

    static TextView text(Context c, CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setIncludeFontPadding(true);
        return t;
    }

    static TextView title(Context c, CharSequence s) {
        return text(c, s, 26, TEXT, black(c));
    }

    static TextView body(Context c, CharSequence s) {
        TextView t = text(c, s, 15, TEXT_SOFT, semi(c));
        t.setLineSpacing(dp(c, 2), 1f);
        return t;
    }

    static TextView label(Context c, CharSequence s) {
        TextView t = text(c, s, 14, TEXT, bold(c));
        t.setPadding(0, dp(c, 16), 0, dp(c, 8));
        return t;
    }

    /** Full-width button. primary = filled accent, otherwise soft accent. */
    static TextView button(Context c, CharSequence s, boolean primary) {
        TextView b = text(c, s, 16, primary ? Color.WHITE : ACCENT, bold(c));
        b.setGravity(Gravity.CENTER);
        int ph = dp(c, 18), pv = dp(c, 14);
        b.setPadding(ph, pv, ph, pv);
        b.setBackground(pressable(c, primary ? ACCENT : ACCENT_SOFT, 16,
                primary ? 0x44FFFFFF : 0x225B5BD6));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    static TextView smallButton(Context c, CharSequence s) {
        TextView b = text(c, s, 14, Color.WHITE, bold(c));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        b.setBackground(pressable(c, ACCENT, 12, 0x44FFFFFF));
        b.setClickable(true);
        return b;
    }

    /** White rounded card used to group settings. */
    static LinearLayout card(Context c) {
        return card(c, Integer.MAX_VALUE);
    }

    /** Card that stops growing at {@code maxWidthPx} (tablets, landscape). */
    static LinearLayout card(Context c, int maxWidthPx) {
        LinearLayout l = new MaxWidthLayout(c, maxWidthPx);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        l.setBackground(round(CARD, dp(c, 22)));
        l.setElevation(dp(c, 1.5f));
        return l;
    }

    static EditText input(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        e.setTypeface(bold(c));
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFFA0A3B8);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        GradientDrawable bg = round(0xFFF4F5FB, dp(c, 14));
        bg.setStroke(dp(c, 1.5f), 0xFFDDDFEE);
        e.setBackground(bg);
        e.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));
        return e;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams lp(int w, int h, int topMarginPx) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = topMarginPx;
        return p;
    }

    // ---------------------------------------------------------------- pickers

    /** Row of four round colour swatches to pick the home theme. */
    static LinearLayout themePicker(Context c, int selected, IntConsumer onPick) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        fillThemes(row, selected, onPick);
        return row;
    }

    private static void fillThemes(LinearLayout row, int selected, IntConsumer onPick) {
        Context c = row.getContext();
        row.removeAllViews();
        for (int i = 0; i < Themes.COUNT; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(c);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(0, dp(c, 4), 0, dp(c, 4));

            View dot = new View(c);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    Themes.GRADIENTS[i]);
            g.setShape(GradientDrawable.OVAL);
            if (i == selected) g.setStroke(dp(c, 4), TEXT);
            dot.setBackground(g);
            item.addView(dot, lp(dp(c, 54), dp(c, 54)));

            TextView name = text(c, Themes.EMOJI[i] + " " + Themes.NAMES[i], 13,
                    i == selected ? TEXT : TEXT_SOFT, i == selected ? black(c) : semi(c));
            name.setGravity(Gravity.CENTER);
            item.addView(name, lp(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(c, 6)));

            item.setClickable(true);
            item.setOnClickListener(v -> {
                onPick.accept(idx);
                fillThemes(row, idx, onPick);
            });
            row.addView(item, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    /** Segmented choice ("chips") for a small set of integer options. */
    static LinearLayout chips(Context c, String[] labels, int[] values, int selected, IntConsumer onPick) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        fillChips(row, labels, values, selected, onPick);
        return row;
    }

    private static void fillChips(LinearLayout row, String[] labels, int[] values, int selected,
                                  IntConsumer onPick) {
        Context c = row.getContext();
        row.removeAllViews();
        for (int i = 0; i < labels.length; i++) {
            final int value = values[i];
            boolean on = value == selected;
            TextView chip = text(c, labels[i], 14, on ? Color.WHITE : TEXT, bold(c));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(c, 6), dp(c, 11), dp(c, 6), dp(c, 11));
            chip.setBackground(pressable(c, on ? ACCENT : 0xFFEEF0F8, 12, 0x225B5BD6));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                onPick.accept(value);
                fillChips(row, labels, values, value, onPick);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) p.leftMargin = dp(c, 8);
            row.addView(chip, p);
        }
    }

    /** Chips laid out in rows of {@code perRow}, so long lists still fit on a phone. */
    static LinearLayout chipGrid(Context c, String[] labels, int[] values, int selected, int perRow,
                                 IntConsumer onPick) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        fillChipGrid(col, labels, values, selected, perRow, onPick);
        return col;
    }

    private static void fillChipGrid(LinearLayout col, String[] labels, int[] values, int selected,
                                     int perRow, IntConsumer onPick) {
        Context c = col.getContext();
        col.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < labels.length; i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(c);
                row.setOrientation(LinearLayout.HORIZONTAL);
                col.addView(row, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT, i == 0 ? 0 : dp(c, 8)));
            }
            final int value = values[i];
            TextView chip = chip(c, labels[i], value == selected);
            chip.setOnClickListener(v -> {
                onPick.accept(value);
                fillChipGrid(col, labels, values, value, perRow, onPick);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i % perRow > 0) p.leftMargin = dp(c, 8);
            row.addView(chip, p);
        }
        // Keep the last row's chips the same width as the others.
        int rest = labels.length % perRow;
        if (rest != 0) {
            for (int i = rest; i < perRow; i++) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 1, 1f);
                p.leftMargin = dp(c, 8);
                row.addView(new View(c), p);
            }
        }
    }

    private static TextView chip(Context c, String label, boolean on) {
        TextView chip = text(c, label, 14, on ? Color.WHITE : TEXT, bold(c));
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(c, 6), dp(c, 11), dp(c, 6), dp(c, 11));
        chip.setBackground(pressable(c, on ? ACCENT : 0xFFEEF0F8, 12, 0x225B5BD6));
        chip.setClickable(true);
        chip.setSelected(on);
        return chip;
    }

    /** Seven day chips (L M X J V S D) that switch on and off; bit 0 = Monday. */
    static LinearLayout dayPicker(Context c, int mask, IntConsumer onChange) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        fillDays(row, mask, onChange);
        return row;
    }

    private static void fillDays(LinearLayout row, int mask, IntConsumer onChange) {
        Context c = row.getContext();
        row.removeAllViews();
        String[] full = {"lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"};
        for (int i = 0; i < 7; i++) {
            final int bit = 1 << i;
            boolean on = (mask & bit) != 0;
            TextView d = text(c, Schedule.DAY_LETTERS[i], 15, on ? Color.WHITE : TEXT_SOFT, black(c));
            d.setGravity(Gravity.CENTER);
            d.setBackground(pressable(c, on ? ACCENT : 0xFFEEF0F8, 40, 0x225B5BD6));
            d.setClickable(true);
            d.setSelected(on);
            d.setContentDescription(full[i] + (on ? ", permitido" : ", no permitido"));
            d.setOnClickListener(v -> {
                int next = mask ^ bit;
                onChange.accept(next);
                fillDays(row, next, onChange);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(c, 42), 1f);
            if (i > 0) p.leftMargin = dp(c, 6);
            row.addView(d, p);
        }
    }

    /** A setting with a title, an optional hint and an on/off switch on the right. */
    static LinearLayout switchRow(Context c, String title, String hint, boolean on, Consumer<Boolean> onChange) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(c, 8), 0, dp(c, 8));
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(c, title, 15, TEXT, bold(c)));
        if (hint != null) {
            TextView h = text(c, hint, 13, TEXT_SOFT, semi(c));
            h.setPadding(0, dp(c, 2), 0, 0);
            texts.addView(h);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(c);
        sw.setChecked(on);
        sw.setContentDescription(title);
        tintSwitch(sw);
        sw.setOnCheckedChangeListener((b, checked) -> onChange.accept(checked));
        row.addView(sw, lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.setClickable(true);
        row.setOnClickListener(v -> sw.toggle());
        return row;
    }

    private static void tintSwitch(Switch sw) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{ACCENT, 0xFFF4F5FB}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{0x885B5BD6, 0xFFB9BCCF}));
    }

    /** Button showing a time of day; tapping it opens the phone's time picker. */
    static TextView timeButton(Context c, int minutesOfDay, IntConsumer onPick) {
        TextView b = text(c, Schedule.clock(c, minutesOfDay), 20, TEXT, black(c));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 10), dp(c, 12), dp(c, 10), dp(c, 12));
        b.setBackground(pressable(c, 0xFFEEF0F8, 14, 0x225B5BD6));
        b.setClickable(true);
        final int[] current = {minutesOfDay};
        b.setOnClickListener(v -> new TimePickerDialog(c, (picker, h, m) -> {
            current[0] = h * 60 + m;
            b.setText(Schedule.clock(c, current[0]));
            onPick.accept(current[0]);
        }, current[0] / 60, current[0] % 60, DateFormat.is24HourFormat(c)).show());
        return b;
    }

    /** Width limit for adult screens on tablets and in landscape, so lines stay readable. */
    static int readableWidth(Context c) {
        return dp(c, 620);
    }

    /** Vertical box that never grows wider than a maximum (tablets, landscape). */
    static class MaxWidthLayout extends LinearLayout {
        private final int maxWidth;

        MaxWidthLayout(Context c, int maxWidthPx) {
            super(c);
            maxWidth = maxWidthPx;
            setOrientation(VERTICAL);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec);
            if (w > maxWidth) widthSpec = MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.getMode(widthSpec));
            super.onMeasure(widthSpec, heightSpec);
        }
    }
}
