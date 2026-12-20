package app.miinicio.launcher;

import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.os.Looper;
import android.provider.Settings;
import android.widget.TextClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.ScrollView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/**
 * Renders every screen into capturas/: Galaxy S10+ size (411 x 869 dp) in portrait and
 * landscape, and a 10-inch tablet.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 31, qualifiers = "w411dp-h869dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenshotTest {
    private Prefs prefs;

    @Before
    public void setUp() throws Exception {
        TestPhone.resetPrefs();
        TestPhone.installApps();
        TestPhone.makeDefaultHome();
        prefs = Prefs.get(TestPhone.ctx());
        prefs.setPin("1234");
        prefs.setSetupDone(true);
        prefs.setChildName("Sofía");
        prefs.setApps(TestPhone.kidApps(6));
        Settings.System.putString(TestPhone.ctx().getContentResolver(), Settings.System.TIME_12_24, "24");
        Clock.setForTests(FRIDAY_AFTERNOON);
    }

    @After
    public void tearDown() {
        Clock.setForTests(-1);
    }

    /** Friday 18 December 2026, 17:40. */
    private static final long FRIDAY_AFTERNOON = TestPhone.at(2026, 12, 18, 17, 40);

    /** The clock widget shows the real time: pin it to the test's time so pictures agree. */
    private static void fixClock(View v, String time) {
        if (v instanceof TextClock) {
            ((TextClock) v).setFormat24Hour("'" + time + "'");
            ((TextClock) v).setFormat12Hour("'" + time + "'");
        } else if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fixClock(((ViewGroup) v).getChildAt(i), time);
        }
    }

    private static HomeActivity home(String time) {
        HomeActivity a = Robolectric.buildActivity(HomeActivity.class).setup().get();
        fixClock(a.getWindow().getDecorView(), time);
        return a;
    }

    /** A week of use: 2 h limit, 1 h 25 min used today, a few things in today's log. */
    private void seedWeek() {
        prefs.setDailyLimitMinutes(120);
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 20 * 60);
        UsageStore u = UsageStore.get(TestPhone.ctx());
        int[] past = {70, 105, 55, 125, 90, 40};
        for (int i = 0; i < past.length; i++) {
            long day = FRIDAY_AFTERNOON - (past.length - i) * 86_400_000L;
            u.add(day, "com.google.android.apps.youtube.kids", past[i] * 36_000L);
            u.add(day, "com.kids.paint", past[i] * 24_000L);
        }
        long t = FRIDAY_AFTERNOON;
        u.add(t, "com.google.android.apps.youtube.kids", 48 * 60_000L);
        u.add(t, "com.kids.paint", 21 * 60_000L);
        u.add(t, "com.sec.android.app.camera", 9 * 60_000L);
        u.add(t, TestPhone.ctx().getPackageName(), 7 * 60_000L);
        String[][] log = {
                {"15:58", "Se abrió YouTube Kids"}, {"16:31", "Se cerró YouTube Kids"},
                {"16:31", "Se abrió Pinta y Colorea"}, {"16:44", "Bloqueada: Ajustes"},
                {"16:52", "Se cerró Pinta y Colorea"}, {"16:58", "Aviso: pantalla encendida 1 h seguidas"},
                {"17:02", "Se abrió Cámara"}, {"17:11", "Se cerró Cámara"},
                {"17:12", "Se abrió YouTube Kids"}};
        for (String[] l : log) {
            String[] hm = l[0].split(":");
            u.log(TestPhone.at(2026, 12, 18, Integer.parseInt(hm[0]), Integer.parseInt(hm[1])), l[1]);
        }
    }

    @Test
    public void homeInEveryTheme() throws Exception {
        String[] names = {"cielo", "selva", "atardecer", "espacio"};
        for (int t = 0; t < Themes.COUNT; t++) {
            prefs.setTheme(t);
            HomeActivity a = home("17:40");
            TestPhone.snap(a.getWindow().getDecorView(), "1_inicio_" + names[t] + ".png", false);
        }
    }

    @Test
    public void homeWithBigIcons() throws Exception {
        prefs.setColumns(2);
        prefs.setApps(TestPhone.kidApps(4));
        HomeActivity a = home("17:40");
        TestPhone.snap(a.getWindow().getDecorView(), "2_inicio_iconos_grandes.png", false);
    }

    @Test
    public void emptyHome() throws Exception {
        prefs.setApps(new java.util.ArrayList<>());
        HomeActivity a = home("17:40");
        TestPhone.snap(a.getWindow().getDecorView(), "3_inicio_vacio.png", false);
    }

    @Test
    public void homeWithTimeLeft() throws Exception {
        seedWeek();
        TestPhone.snap(home("17:40").getWindow().getDecorView(), "7_inicio_tiempo_restante.png", false);
    }

    @Test
    public void homeOutsideTheSchedule() throws Exception {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 20 * 60);
        Clock.setForTests(TestPhone.at(2026, 12, 18, 21, 15));
        TestPhone.snap(home("21:15").getWindow().getDecorView(), "8_inicio_hora_de_descansar.png", false);
    }

    @Test
    public void homeWhenTimeIsUp() throws Exception {
        prefs.setTheme(3);
        seedWeek();
        prefs.setDailyLimitMinutes(60);
        TestPhone.snap(home("17:40").getWindow().getDecorView(), "9_inicio_tiempo_terminado.png", false);
    }

    @Test
    @Config(qualifiers = "w869dp-h411dp-land-xhdpi")
    public void homeInLandscape() throws Exception {
        seedWeek();
        TestPhone.snap(home("17:40").getWindow().getDecorView(), "10_inicio_horizontal.png", false);
    }

    @Test
    @Config(qualifiers = "w869dp-h411dp-land-xhdpi")
    public void pinInLandscape() throws Exception {
        PinActivity a = Robolectric.buildActivity(PinActivity.class,
                new Intent(TestPhone.ctx(), PinActivity.class)
                        .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_OPEN_ADMIN)).setup().get();
        TestPhone.snap(a.getWindow().getDecorView(), "11_clave_horizontal.png", false);
    }

    @Test
    @Config(qualifiers = "sw800dp-w800dp-h1280dp-port-mdpi")
    public void homeOnTablet() throws Exception {
        prefs.setTheme(1);
        prefs.setApps(TestPhone.kidApps(6));
        TestPhone.snap(home("17:40").getWindow().getDecorView(), "12_inicio_tablet.png", false);
    }

    @Test
    @Config(qualifiers = "sw800dp-w1280dp-h800dp-land-mdpi")
    public void homeOnTabletLandscape() throws Exception {
        prefs.setTheme(2);
        TestPhone.snap(home("17:40").getWindow().getDecorView(), "13_inicio_tablet_horizontal.png", false);
    }

    @Test
    public void screenTime() throws Exception {
        seedWeek();
        prefs.startAdultSession();
        UsageActivity a = Robolectric.buildActivity(UsageActivity.class).setup().get();
        ScrollView sv = (ScrollView) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
        TestPhone.snap(sv.getChildAt(0), "14_tiempo_de_pantalla.png", true);
    }

    @Test
    public void pinScreen() throws Exception {
        PinActivity a = Robolectric.buildActivity(PinActivity.class,
                new Intent(TestPhone.ctx(), PinActivity.class)
                        .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_OPEN_ADMIN)).setup().get();
        TestPhone.snap(a.getWindow().getDecorView(), "4_clave.png", false);
    }

    @Test
    public void adultPanel() throws Exception {
        seedWeek();
        prefs.startAdultSession();
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get();
        View content = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
        ScrollView sv = (ScrollView) content;
        TestPhone.snap(sv.getChildAt(0), "5_panel_adulto.png", true);
    }

    @Test
    public void appPicker() throws Exception {
        prefs.setApps(TestPhone.kidApps(3));
        prefs.startAdultSession();
        AppPickerActivity a = Robolectric.buildActivity(AppPickerActivity.class).setup().get();
        ListView list = findList(a.getWindow().getDecorView());
        for (int i = 0; i < 100 && list.getAdapter().getCount() == 0; i++) {
            Thread.sleep(50);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue("apps did not load", list.getAdapter().getCount() > 0);
        TestPhone.snap(a.getWindow().getDecorView(), "6_elegir_apps.png", false);
    }

    @Test
    public void setupWizard() throws Exception {
        TestPhone.resetPrefs();
        Prefs p = Prefs.get(TestPhone.ctx());
        p.clearPin();
        SetupActivity a = Robolectric.buildActivity(SetupActivity.class).setup().get();
        TestPhone.snap(a.getWindow().getDecorView(), "0_configuracion_inicial.png", false);
    }

    private static ListView findList(View v) {
        if (v instanceof ListView) return (ListView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ListView l = findList(g.getChildAt(i));
                if (l != null) return l;
            }
        }
        return null;
    }
}
