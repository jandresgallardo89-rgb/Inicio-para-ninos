package app.miinicio.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 31})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class GuardServiceTest {
    private GuardService guard;
    private Prefs prefs;

    @Before
    public void setUp() throws Exception {
        TestPhone.resetPrefs();
        TestPhone.installApps();
        TestPhone.makeDefaultHome();
        prefs = Prefs.get(TestPhone.ctx());
        prefs.setPin("2468");
        prefs.setSetupDone(true);
        prefs.setApps(TestPhone.kidApps(2)); // YouTube Kids and Camera
        guard = Robolectric.setupService(GuardService.class);
    }

    private List<Integer> actions() {
        return shadowOf(guard).getGlobalActionsPerformed();
    }

    private void open(String pkg, String cls) {
        AccessibilityEvent e = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        e.setPackageName(pkg);
        e.setClassName(cls);
        guard.onAccessibilityEvent(e);
    }

    @Test
    public void appOnHomeIsAllowed() {
        open("com.google.android.apps.youtube.kids", "com.google.android.apps.youtube.kids.MainActivity");
        assertTrue(actions().isEmpty());
    }

    @Test
    public void settingsIsSentHome() {
        open("com.android.settings", "com.android.settings.MainActivity");
        assertEquals(Collections.singletonList(AccessibilityService.GLOBAL_ACTION_HOME), actions());
    }

    @Test
    public void browserIsSentHome() {
        open("com.android.chrome", "com.android.chrome.MainActivity");
        assertEquals(Collections.singletonList(AccessibilityService.GLOBAL_ACTION_HOME), actions());
    }

    @Test
    public void unknownActivityOfOtherAppIsSentHome() {
        open("com.samsung.android.bixby.agent", "com.samsung.android.bixby.agent.MainActivity");
        assertEquals(Collections.singletonList(AccessibilityService.GLOBAL_ACTION_HOME), actions());
    }

    @Test
    public void floatingWindowsAreLeftAlone() {
        open("com.samsung.android.game.gametools", "android.widget.FrameLayout");
        assertTrue(actions().isEmpty());
    }

    @Test
    public void notificationShadeIsClosed() {
        open("com.android.systemui", "android.widget.FrameLayout");
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            assertEquals(Collections.singletonList(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE),
                    actions());
        } else {
            List<android.content.Intent> sent = shadowOf(RuntimeEnvironment.getApplication()).getBroadcastIntents();
            assertEquals(android.content.Intent.ACTION_CLOSE_SYSTEM_DIALOGS, sent.get(sent.size() - 1).getAction());
        }
    }

    @Test
    public void incomingCallScreenIsAllowed() {
        open("com.samsung.android.incallui", "com.android.incallui.InCallActivity");
        assertTrue(actions().isEmpty());
    }

    @Test
    public void adultSessionAllowsEverything() {
        prefs.startAdultSession();
        open("com.android.settings", "com.android.settings.MainActivity");
        open("com.android.systemui", "android.widget.FrameLayout");
        assertTrue(actions().isEmpty());
    }

    @Test
    public void screenOffEndsAdultSession() {
        prefs.startAdultSession();
        assertTrue(prefs.isAdultSessionActive());
        TestPhone.ctx().sendBroadcast(new android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF));
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse(prefs.isAdultSessionActive());
        open("com.android.settings", "com.android.settings.MainActivity");
        assertEquals(1, actions().size());
    }

    @Test
    public void removedAppIsBlockedAgain() {
        open("com.sec.android.app.camera", "com.sec.android.app.camera.MainActivity");
        assertTrue(actions().isEmpty());
        prefs.setApps(TestPhone.kidApps(1)); // adult removed the camera
        open("com.sec.android.app.camera", "com.sec.android.app.camera.MainActivity");
        assertEquals(1, actions().size());
    }

    @Test
    public void nothingIsBlockedBeforeAPinExists() throws Exception {
        TestPhone.resetPrefs();
        Prefs.get(TestPhone.ctx()).clearPin();
        open("com.android.settings", "com.android.settings.MainActivity");
        assertTrue(actions().isEmpty());
    }
}
