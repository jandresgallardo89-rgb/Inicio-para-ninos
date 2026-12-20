package app.miinicio.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/** Soft gradient with bubbles (or stars and a planet for the space theme). Static: no battery cost. */
public class BackgroundView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int theme;
    private LinearGradient shader;

    public BackgroundView(Context c) {
        super(c);
    }

    public BackgroundView(Context c, AttributeSet a) {
        super(c, a);
    }

    void setThemeIndex(int t) {
        if (t == theme && shader != null) return;
        theme = t;
        shader = null;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        shader = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int[] g = Themes.GRADIENTS[theme];
        if (shader == null) {
            shader = new LinearGradient(0, 0, w * 0.35f, h, g[0], g[1], Shader.TileMode.CLAMP);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(shader);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        Random r = new Random(1234 + theme);
        float d = getResources().getDisplayMetrics().density;
        if (Themes.starry(theme)) {
            for (int i = 0; i < 90; i++) {
                paint.setColor(Color.argb(70 + r.nextInt(170), 255, 255, 255));
                canvas.drawCircle(r.nextFloat() * w, r.nextFloat() * h, d * (0.8f + r.nextFloat() * 1.8f), paint);
            }
            for (int i = 0; i < 6; i++) {
                drawStar(canvas, r.nextFloat() * w, r.nextFloat() * h * 0.9f, d * (5 + r.nextFloat() * 5),
                        Color.argb(150 + r.nextInt(80), 255, 236, 150));
            }
            // A friendly lavender planet with a ring.
            float px = w * 0.86f, py = h * 0.86f, pr = w * 0.2f;
            paint.setColor(0x66B79CFF);
            canvas.drawCircle(px, py, pr, paint);
            paint.setColor(0x33FFFFFF);
            canvas.drawCircle(px - pr * 0.35f, py - pr * 0.3f, pr * 0.25f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d * 5);
            paint.setColor(0x80FFD27A);
            canvas.save();
            canvas.rotate(-18, px, py);
            canvas.drawOval(px - pr * 1.6f, py - pr * 0.32f, px + pr * 1.6f, py + pr * 0.32f, paint);
            canvas.restore();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x30FF8FB1);
            canvas.drawCircle(w * 0.06f, h * 0.30f, w * 0.10f, paint);
        } else {
            for (int i = 0; i < 10; i++) {
                paint.setColor(Color.argb(16 + r.nextInt(26), 255, 255, 255));
                float rad = w * (0.06f + r.nextFloat() * 0.22f);
                canvas.drawCircle(r.nextFloat() * w, r.nextFloat() * h, rad, paint);
            }
            // A gentle cloud bank along the bottom.
            paint.setColor(0x26FFFFFF);
            float base = h * 1.02f;
            for (int i = 0; i < 6; i++) {
                float cx = w * (i / 5f);
                canvas.drawCircle(cx, base, w * (0.16f + (i % 2) * 0.06f), paint);
            }
        }
    }

    private void drawStar(Canvas canvas, float cx, float cy, float rad, int color) {
        path.reset();
        for (int i = 0; i < 10; i++) {
            double a = Math.PI / 5 * i - Math.PI / 2;
            float rr = (i % 2 == 0) ? rad : rad * 0.45f;
            float x = cx + (float) (Math.cos(a) * rr), y = cy + (float) (Math.sin(a) * rr);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }
}
