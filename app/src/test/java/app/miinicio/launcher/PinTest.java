package app.miinicio.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 31})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class PinTest {
    private Prefs prefs;

    @Before
    public void setUp() throws Exception {
        TestPhone.resetPrefs();
        prefs = Prefs.get(TestPhone.ctx());
    }

    @Test
    public void pinIsStoredHashedAndVerified() {
        prefs.setPin("4826");
        assertTrue(prefs.checkPin("4826"));
        assertFalse(prefs.checkPin("4827"));
        assertFalse(prefs.checkPin("48261"));
        String raw = TestPhone.ctx().getSharedPreferences("mi_inicio", Context.MODE_PRIVATE)
                .getAll().toString();
        assertFalse("PIN must not be stored in plain text", raw.contains("4826"));
    }

    @Test
    public void changingPinReplacesOldOne() {
        prefs.setPin("1111");
        prefs.setPin("98765");
        assertFalse(prefs.checkPin("1111"));
        assertTrue(prefs.checkPin("98765"));
    }

    @Test
    public void fifthWrongAttemptLocksTheKeypad() {
        prefs.setPin("1234");
        for (int i = 0; i < 4; i++) assertEquals(0, prefs.registerFailure());
        long until = prefs.registerFailure();
        assertNotEquals(0, until);
        long secs = (until - System.currentTimeMillis()) / 1000;
        assertTrue("lockout ~30 s, got " + secs, secs >= 28 && secs <= 30);
        for (int i = 0; i < 4; i++) prefs.registerFailure();
        long secs2 = (prefs.registerFailure() - System.currentTimeMillis()) / 1000;
        assertTrue("second lockout ~60 s, got " + secs2, secs2 >= 58 && secs2 <= 60);
    }

    @Test
    public void adbResetClearsPinButKeepsApps() {
        prefs.setPin("1234");
        prefs.setSetupDone(true);
        prefs.setApps(TestPhone.kidApps(3));
        new AdbCommandReceiver().onReceive(TestPhone.ctx(),
                new Intent(AdbCommandReceiver.ACTION_RESET_PIN));
        assertFalse(prefs.hasPin());
        assertFalse(prefs.isSetupDone());
        assertEquals(3, prefs.apps().size());
    }

    @Test
    public void createPinThroughKeypad() {
        PinActivity a = Robolectric.buildActivity(PinActivity.class, new Intent(TestPhone.ctx(), PinActivity.class)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_CREATE)).setup().get();
        type(a, "2580");
        type(a, "2580");
        assertTrue(a.isFinishing());
        assertEquals(android.app.Activity.RESULT_OK, shadowOf(a).getResultCode());
        assertTrue(prefs.checkPin("2580"));
    }

    @Test
    public void mismatchedConfirmationDoesNotSave() {
        PinActivity a = Robolectric.buildActivity(PinActivity.class, new Intent(TestPhone.ctx(), PinActivity.class)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_CREATE)).setup().get();
        type(a, "2580");
        type(a, "2581");
        assertFalse(a.isFinishing());
        assertFalse(prefs.hasPin());
    }

    @Test
    public void rightPinOpensAdultPanel() {
        prefs.setPin("1357");
        prefs.setSetupDone(true);
        PinActivity a = Robolectric.buildActivity(PinActivity.class, new Intent(TestPhone.ctx(), PinActivity.class)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_OPEN_ADMIN)).setup().get();
        type(a, "1357");
        Intent next = shadowOf(a).getNextStartedActivity();
        assertEquals(AdminActivity.class.getName(), next.getComponent().getClassName());
        assertTrue(prefs.isAdultSessionActive());
    }

    @Test
    public void wrongPinKeepsPanelClosed() {
        prefs.setPin("1357");
        PinActivity a = Robolectric.buildActivity(PinActivity.class, new Intent(TestPhone.ctx(), PinActivity.class)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_OPEN_ADMIN)).setup().get();
        type(a, "0000");
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        assertFalse(prefs.isAdultSessionActive());
        assertEquals(1, prefs.failedAttempts());
    }

    @Test
    public void adminPanelClosesWithoutSession() {
        prefs.setPin("1357");
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get();
        assertTrue(a.isFinishing());
    }

    @Test
    public void goingHomeEndsAdultSession() throws Exception {
        TestPhone.installApps();
        prefs.setPin("1357");
        prefs.setSetupDone(true);
        prefs.startAdultSession();
        Robolectric.buildActivity(HomeActivity.class).setup();
        assertFalse(prefs.isAdultSessionActive());
    }

    /** Presses the on-screen keys for the digits, then OK. */
    private static void type(PinActivity a, String digits) {
        for (char ch : digits.toCharArray()) click(a, String.valueOf(ch));
        click(a, "Aceptar");
    }

    private static void click(PinActivity a, String keyTextOrDescription) {
        android.view.View root = a.getWindow().getDecorView();
        android.view.View key = find(root, keyTextOrDescription);
        if (key == null) throw new AssertionError("key not found: " + keyTextOrDescription);
        key.performClick();
    }

    private static android.view.View find(android.view.View v, String s) {
        if (v instanceof android.widget.FrameLayout && v.isClickable()) {
            CharSequence d = v.getContentDescription();
            if (d != null && d.toString().equals(s)) return v;
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            if (g.getChildCount() == 1 && g.getChildAt(0) instanceof android.widget.TextView
                    && ((android.widget.TextView) g.getChildAt(0)).getText().toString().equals(s)) return v;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.view.View r = find(g.getChildAt(i), s);
                if (r != null) return r;
            }
        }
        return null;
    }
}
