package app.miinicio.launcher;

import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.ScrollView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Renders every screen at Galaxy S10+ size (411 x 869 dp) into capturas/. */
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
    }

    @Test
    public void homeInEveryTheme() throws Exception {
        String[] names = {"cielo", "selva", "atardecer", "espacio"};
        for (int t = 0; t < Themes.COUNT; t++) {
            prefs.setTheme(t);
            HomeActivity a = Robolectric.buildActivity(HomeActivity.class).setup().get();
            TestPhone.snap(a.getWindow().getDecorView(), "1_inicio_" + names[t] + ".png", false);
        }
    }

    @Test
    public void homeWithBigIcons() throws Exception {
        prefs.setColumns(2);
        prefs.setApps(TestPhone.kidApps(4));
        HomeActivity a = Robolectric.buildActivity(HomeActivity.class).setup().get();
        TestPhone.snap(a.getWindow().getDecorView(), "2_inicio_iconos_grandes.png", false);
    }

    @Test
    public void emptyHome() throws Exception {
        prefs.setApps(new java.util.ArrayList<>());
        HomeActivity a = Robolectric.buildActivity(HomeActivity.class).setup().get();
        TestPhone.snap(a.getWindow().getDecorView(), "3_inicio_vacio.png", false);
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
