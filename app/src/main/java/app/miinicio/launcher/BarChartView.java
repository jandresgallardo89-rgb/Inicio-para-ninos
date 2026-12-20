package app.miinicio.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.IntConsumer;

/**
 * Screen time per day as columns: one colour, the daily limit as a dashed reference line,
 * only the selected day's value written above its column (today by default). Tap a column
 * to see that day.
 */
final class BarChartView extends View {
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint plate = new Paint();
    private final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint limitLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelStrong = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint value = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint limitText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private final float[] radii = new float[8];
    private final Paint.FontMetrics fm = new Paint.FontMetrics();

    private long[] values = new long[0];
    private String[] names = new String[0];
    private long limitMs = -1;
    private int selected = -1;
    private IntConsumer onSelect;

    BarChartView(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        float sp = c.getResources().getDisplayMetrics().scaledDensity;
        bar.setColor(Ui.ACCENT);
        plate.setColor(Ui.CARD);
        axis.setColor(0xFFDADCE8);
        axis.setStrokeWidth(Math.max(1f, d * 0.75f));
        limitLine.setColor(Ui.TEXT_SOFT);
        limitLine.setStyle(Paint.Style.STROKE);
        limitLine.setStrokeWidth(1.5f * d);
        limitLine.setPathEffect(new DashPathEffect(new float[]{6 * d, 4 * d}, 0));
        label.setColor(Ui.TEXT_SOFT);
        label.setTextSize(12 * sp);
        label.setTypeface(Ui.semi(c));
        label.setTextAlign(Paint.Align.CENTER);
        labelStrong.set(label);
        labelStrong.setColor(Ui.TEXT);
        labelStrong.setTypeface(Ui.black(c));
        value.setColor(Ui.TEXT);
        value.setTextSize(13 * sp);
        value.setTypeface(Ui.black(c));
        value.setTextAlign(Paint.Align.CENTER);
        limitText.setColor(Ui.TEXT_SOFT);
        limitText.setTextSize(11 * sp);
        limitText.setTypeface(Ui.bold(c));
        limitText.setTextAlign(Paint.Align.RIGHT);
        setClickable(true);
    }

    void setData(long[] v, String[] dayLetters, String[] dayNames, long limit, int sel) {
        values = v;
        names = dayLetters;
        limitMs = limit;
        selected = sel;
        StringBuilder sb = new StringBuilder("Tiempo de pantalla por día. ");
        for (int i = 0; i < v.length; i++) {
            sb.append(dayNames[i]).append(": ").append(Schedule.duration(v[i])).append(". ");
        }
        if (limit > 0) sb.append("Límite: ").append(Schedule.duration(limit)).append(".");
        setContentDescription(sb.toString());
        invalidate();
    }

    void setOnSelect(IntConsumer l) {
        onSelect = l;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private long scaleMax() {
        long max = Math.max(limitMs, 60 * 60_000L);
        for (long v : values) max = Math.max(max, v);
        return (long) (max * 1.18);
    }

    @Override
    protected void onDraw(Canvas c) {
        int n = values.length;
        if (n == 0) return;
        float left = getPaddingLeft(), right = getWidth() - getPaddingRight();
        float top = getPaddingTop() + dp(22); // room for the value above the tallest column
        float base = getHeight() - getPaddingBottom() - dp(26); // room for the day letters
        float slot = (right - left) / n;
        float w = Math.min(dp(24), slot - dp(2));
        long max = scaleMax();

        // Baseline: a hairline, recessive.
        c.drawLine(left, base, right, base, axis);

        float valueLeft = 0, valueRight = 0, valueTop = 0, valueBottom = 0;
        for (int i = 0; i < n; i++) {
            float cx = left + slot * (i + 0.5f);
            float h = (base - top) * values[i] / (float) max;
            if (values[i] > 0) h = Math.max(h, dp(3));
            boolean sel = i == selected;
            if (h > 0) {
                float rad = Math.min(dp(4), Math.min(w / 2, h));
                r.set(cx - w / 2, base - h, cx + w / 2, base);
                // Rounded top, square at the baseline.
                path.reset();
                radii[0] = radii[1] = radii[2] = radii[3] = rad;
                path.addRoundRect(r, radii, Path.Direction.CW);
                c.drawPath(path, bar);
            }
            c.drawText(names[i], cx, base + dp(18), sel ? labelStrong : label);
            if (sel) {
                // Keep the number inside the chart even over the first or last column.
                String t = Schedule.duration(values[i]);
                float half = value.measureText(t) / 2;
                float x = Math.max(left + half, Math.min(right - half, cx));
                float y = base - h - dp(7);
                c.drawText(t, x, y, value);
                value.getFontMetrics(fm);
                valueLeft = x - half;
                valueRight = x + half;
                valueTop = y + fm.ascent;
                valueBottom = y + fm.descent;
            }
        }

        if (limitMs > 0) {
            float y = base - (base - top) * limitMs / (float) max;
            path.reset();
            path.moveTo(left, y);
            path.lineTo(right, y);
            c.drawPath(path, limitLine);
            String t = "Límite " + Schedule.duration(limitMs);
            float tw = limitText.measureText(t);
            // Name and number at the end of the line, on a small plate so the dashes do not
            // cross it. If the selected day's number is there, the label moves to the start.
            limitText.getFontMetrics(fm);
            float ty = y - dp(5);
            if (ty + fm.ascent < getPaddingTop()) ty = y + dp(5) - fm.ascent;
            float x1 = right - tw - dp(6), x2 = right;
            boolean clash = valueRight > x1 && valueLeft < x2
                    && valueBottom > ty + fm.ascent && valueTop < ty + fm.descent;
            if (clash) {
                x1 = left;
                x2 = left + tw + dp(6);
            }
            r.set(x1, ty + fm.ascent - dp(1), x2, ty + fm.descent + dp(1));
            c.drawRect(r, plate);
            c.drawText(t, x2 - dp(2), ty, limitText);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP && values.length > 0) {
            float left = getPaddingLeft(), right = getWidth() - getPaddingRight();
            int i = (int) ((e.getX() - left) / ((right - left) / values.length));
            if (i >= 0 && i < values.length && i != selected) {
                selected = i;
                invalidate();
                if (onSelect != null) onSelect.accept(i);
            }
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
