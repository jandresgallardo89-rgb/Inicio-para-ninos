package app.miinicio.launcher;

import static org.robolectric.Shadows.shadowOf;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;

import org.robolectric.RuntimeEnvironment;

import org.robolectric.shadows.ShadowPackageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** Fake phone for tests: a few installed apps with simple coloured icons, and screenshot helpers. */
final class TestPhone {
    static final String[][] APPS = {
            {"com.google.android.apps.youtube.kids", "YouTube Kids", "#FF3D3D", "▶"},
            {"com.sec.android.app.camera", "Cámara", "#3D7BFF", "●"},
            {"com.kids.paint", "Pinta y Colorea", "#FF9F1C", "✎"},
            {"com.kids.music", "Música", "#9B5DE5", "♪"},
            {"com.kids.puzzle", "Rompecabezas", "#00B894", "✦"},
            {"com.kids.stories", "Cuentos", "#F15BB5", "❤"},
            {"com.android.settings", "Ajustes", "#607D8B", "⚙"},
            {"com.android.chrome", "Chrome", "#4285F4", "◎"},
            {"com.whatsapp", "WhatsApp", "#25D366", "✆"},
    };

    private TestPhone() {
    }

    static Context ctx() {
        return RuntimeEnvironment.getApplication();
    }

    /** Fresh settings, screen-time store and clock for each test (singletons outlive tests). */
    static void resetPrefs() throws Exception {
        for (Class<?> k : new Class<?>[]{Prefs.class, UsageStore.class}) {
            Field f = k.getDeclaredField("instance");
            f.setAccessible(true);
            f.set(null, null);
        }
        Clock.setForTests(-1);
        GuardService.running = null;
    }

    /** Milliseconds for a local date and time (month 1-12). */
    static long at(int year, int month, int day, int hour, int minute) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    static ComponentName component(int i) {
        return new ComponentName(APPS[i][0], APPS[i][0] + ".MainActivity");
    }

    static List<String> kidApps(int count) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(component(i).flattenToString());
        return out;
    }

    static void installApps() {
        Context c = ctx();
        ShadowPackageManager spm = shadowOf(c.getPackageManager());
        for (int i = 0; i < APPS.length; i++) {
            ComponentName cn = component(i);
            ApplicationInfo ai = new ApplicationInfo();
            ai.packageName = cn.getPackageName();
            ai.nonLocalizedLabel = APPS[i][1];
            ai.enabled = true;
            ai.icon = 0x7f080000 + i;
            PackageInfo pi = new PackageInfo();
            pi.packageName = cn.getPackageName();
            pi.applicationInfo = ai;
            spm.installPackage(pi);

            ActivityInfo act = new ActivityInfo();
            act.packageName = cn.getPackageName();
            act.name = cn.getClassName();
            act.applicationInfo = ai;
            act.nonLocalizedLabel = APPS[i][1];
            act.icon = ai.icon;
            act.enabled = true;
            act.exported = true;
            spm.addOrUpdateActivity(act);
            IntentFilter f = new IntentFilter(Intent.ACTION_MAIN);
            f.addCategory(Intent.CATEGORY_LAUNCHER);
            spm.addIntentFilterForActivity(cn, f);
            spm.addDrawableResolution(cn.getPackageName(), ai.icon,
                    icon(Color.parseColor(APPS[i][2]), APPS[i][3]));
        }
    }

    /** Makes HomeActivity the default home app, like the install script does. */
    static void makeDefaultHome() {
        Context c = ctx();
        ResolveInfo ri = new ResolveInfo();
        ri.activityInfo = new ActivityInfo();
        ri.activityInfo.packageName = c.getPackageName();
        ri.activityInfo.name = HomeActivity.class.getName();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        shadowOf(c.getPackageManager()).addResolveInfoForIntent(home, ri);
    }

    private static BitmapDrawable icon(int color, String glyph) {
        int s = 192;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        cv.drawRoundRect(new RectF(8, 8, s - 8, s - 8), 52, 52, p);
        p.setColor(Color.WHITE);
        p.setTextSize(104);
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        Paint.FontMetrics fm = p.getFontMetrics();
        cv.drawText(glyph, s / 2f, s / 2f - (fm.ascent + fm.descent) / 2f, p);
        return new BitmapDrawable(ctx().getResources(), b);
    }

    /** Draws a view at phone size (or its full scroll height) into a PNG under capturas/. */
    static void snap(View root, String name, boolean fullHeight) throws Exception {
        int w = ctx().getResources().getDisplayMetrics().widthPixels;
        int h = ctx().getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                fullHeight ? View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                        : View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        int height = fullHeight ? Math.max(h, root.getMeasuredHeight()) : h;
        root.layout(0, 0, w, height);
        Bitmap b = Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(Ui.ADULT_BG);
        root.draw(cv);
        File dir = new File(System.getProperty("screenshots.dir", "capturas"));
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
