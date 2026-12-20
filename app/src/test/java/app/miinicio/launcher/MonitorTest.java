package app.miinicio.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Looper;
import android.os.PowerManager;
import android.view.accessibility.AccessibilityEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * What the guard does over time: says which app opened or closed, counts screen time,
 * warns, ends the day's time, locks the screen and keeps it on. Android 7 and Android 12.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 31})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class MonitorTest {
    private static final String YT = "com.google.android.apps.youtube.kids";
    private static final String CAM = "com.sec.android.app.camera";

    private Context ctx;
    private Prefs prefs;
    private GuardService guard;
    private long now;

    @Before
    public void setUp() throws Exception {
        TestPhone.resetPrefs();
        TestPhone.installApps();
        TestPhone.makeDefaultHome();
        ctx = TestPhone.ctx();
        prefs = Prefs.get(ctx);
        prefs.setPin("2468");
        prefs.setSetupDone(true);
        prefs.setChildName("Sofía");
        prefs.setApps(TestPhone.kidApps(2)); // YouTube Kids and Camera
        now = TestPhone.at(2026, 12, 18, 16, 0);
        Clock.setForTests(now);
        screen(true);
        guard = Robolectric.setupService(GuardService.class);
    }

    @After
    public void tearDown() {
        Clock.setForTests(-1);
    }

    private void screen(boolean on) {
        shadowOf(ctx.getSystemService(PowerManager.class)).setIsInteractive(on);
    }

    private void advance(long ms) {
        now += ms;
        Clock.setForTests(now);
    }

    /** Uses the phone for some minutes, one tick per minute. */
    private void useFor(int minutes) {
        for (int i = 0; i < minutes; i++) {
            advance(60_000);
            guard.tick();
        }
    }

    private void open(String pkg) {
        AccessibilityEvent e = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        e.setPackageName(pkg);
        e.setClassName(pkg + ".MainActivity");
        guard.onAccessibilityEvent(e);
    }

    private void home() {
        AccessibilityEvent e = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        e.setPackageName(ctx.getPackageName());
        e.setClassName(HomeActivity.class.getName());
        guard.onAccessibilityEvent(e);
    }

    private List<String> said() {
        return new ArrayList<>(guard.speaker.history);
    }

    private List<Integer> actions() {
        return shadowOf(guard).getGlobalActionsPerformed();
    }

    private long usedBy(String pkg) {
        for (Map.Entry<String, Long> e : UsageStore.get(ctx).apps(UsageStore.dayKey(now))) {
            if (e.getKey().equals(pkg)) return e.getValue();
        }
        return 0;
    }

    private List<String> logToday() {
        List<String> out = new ArrayList<>();
        for (String[] l : UsageStore.get(ctx).logFor(UsageStore.dayKey(now))) out.add(l[1]);
        Collections.reverse(out);
        return out;
    }

    private List<Notification> notifications() {
        return shadowOf(ctx.getSystemService(NotificationManager.class)).getAllNotifications();
    }

    // ---------------------------------------------------------------- voice

    @Test
    public void saysWhichAppOpensAndCloses() {
        open(YT);
        home();
        assertEquals(List.of("Se abrió YouTube Kids", "Se cerró YouTube Kids"), said());
        assertEquals(List.of("Se abrió YouTube Kids", "Se cerró YouTube Kids"), logToday());
    }

    @Test
    public void switchingAppsNamesBoth() {
        open(YT);
        open(CAM);
        assertEquals(List.of("Se abrió YouTube Kids", "Se cerró YouTube Kids", "Se abrió Cámara"), said());
    }

    @Test
    public void blockedAppIsNamedOnce() {
        open("com.android.settings");
        open("com.android.settings"); // apps often retry right away
        assertEquals(List.of("Se bloqueó Ajustes"), said());
        assertEquals(List.of("Bloqueada: Ajustes"), logToday());
    }

    @Test
    public void voiceCanBeTurnedOffButTheLogStays() {
        prefs.setSpeakApps(false);
        open(YT);
        home();
        assertTrue(said().isEmpty());
        assertEquals(2, logToday().size());
    }

    @Test
    public void adultUseIsNeitherAnnouncedNorCounted() {
        prefs.startAdultSession();
        open("com.android.settings");
        open(YT);
        useFor(3);
        assertTrue(said().isEmpty());
        assertTrue(actions().isEmpty());
        assertEquals(0, UsageStore.get(ctx).total(UsageStore.dayKey(now)));
    }

    // ---------------------------------------------------------------- screen time

    @Test
    public void countsScreenTimePerApp() {
        open(YT);
        advance(15_000);
        guard.tick();
        advance(15_000);
        open(CAM); // the last 15 s still belong to YouTube Kids
        advance(30_000);
        guard.tick();
        assertEquals(30_000, usedBy(YT));
        assertEquals(30_000, usedBy(CAM));
        assertEquals(60_000, UsageStore.get(ctx).total(UsageStore.dayKey(now)));
    }

    @Test
    public void aLongGapCountsAtMostOneMinute() {
        open(YT);
        advance(10 * 60_000);
        guard.tick();
        assertEquals(60_000, usedBy(YT));
    }

    @Test
    public void lockedScreenIsNotCounted() {
        open(YT);
        screen(false);
        useFor(5);
        assertEquals(0, usedBy(YT));
    }

    // ---------------------------------------------------------------- limit and schedule

    @Test
    public void warnsFiveMinutesBeforeTheLimit() {
        prefs.setDailyLimitMinutes(30);
        UsageStore.get(ctx).add(now, YT, 24 * 60_000L);
        open(YT);
        assertEquals(List.of("Se abrió YouTube Kids"), said());
        useFor(1);
        assertTrue(said().toString(), said().contains("Quedan 5 minutos de pantalla."));
        useFor(2);
        assertEquals("warned only once", 2, said().size());
    }

    @Test
    public void whenTheLimitIsReachedThePhoneGoesHomeAndLocks() {
        prefs.setDailyLimitMinutes(30);
        UsageStore.get(ctx).add(now, YT, 29 * 60_000L + 30_000);
        open(YT);
        useFor(1);
        assertTrue(said().toString(), said().contains("Se acabó el tiempo de pantalla de hoy."));
        assertTrue(actions().contains(AccessibilityService.GLOBAL_ACTION_HOME));
        assertFalse(guard.isHoldingScreenOn());
        assertEquals(1, notifications().size());

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7));
        if (Build.VERSION.SDK_INT >= 28) {
            assertTrue(actions().contains(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN));
        }

        // Opening the app again is refused, without announcing it as opened.
        home();
        int before = actions().size();
        open(YT);
        assertEquals(before + 1, actions().size());
        assertEquals(1, Collections.frequency(said(), "Se abrió YouTube Kids"));
    }

    @Test
    public void extraTimeLetsTheChildBackIn() {
        prefs.setDailyLimitMinutes(30);
        UsageStore.get(ctx).add(now, YT, 30 * 60_000L);
        open(YT);
        assertEquals(1, actions().size());
        prefs.addBonusMinutesToday(15);
        open(YT);
        assertEquals(1, actions().size());
        assertTrue(said().contains("Se abrió YouTube Kids"));
    }

    @Test
    public void outsideTheScheduleEvenAllowedAppsGoHome() {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 15 * 60);
        open(YT);
        assertEquals(List.of(AccessibilityService.GLOBAL_ACTION_HOME), actions());
        assertTrue(logToday().get(0).contains("fuera del tiempo permitido"));
    }

    @Test
    public void theEndOfTheScheduleIsAnnounced() {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 16 * 60 + 2);
        open(YT);
        useFor(3);
        assertTrue(said().toString(), said().contains("Quedan 2 minutos de pantalla."));
        assertTrue(said().toString(), said().contains("Terminó el horario permitido."));
        assertTrue(actions().contains(AccessibilityService.GLOBAL_ACTION_HOME));
    }

    @Test
    public void aCallIsNeverPushedAway() {
        prefs.setDailyLimitMinutes(30);
        UsageStore.get(ctx).add(now, YT, 29 * 60_000L + 30_000);
        open(YT);
        open("com.samsung.android.incallui");
        useFor(2);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7));
        assertTrue(actions().toString(), actions().isEmpty());
    }

    // ---------------------------------------------------------------- long use

    @Test
    public void warnsAfterOneHourOfScreenOn() {
        open(YT);
        useFor(59);
        assertFalse(said().contains("Atención: la pantalla lleva encendida una hora."));
        useFor(1);
        assertTrue(said().contains("Atención: la pantalla lleva encendida una hora."));
        Notification n = notifications().get(0);
        assertEquals("La pantalla lleva 1 h encendida",
                n.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Sofía está en YouTube Kids"));
        useFor(30);
        assertEquals(1, Collections.frequency(said(), "Atención: la pantalla lleva encendida una hora."));
    }

    private void screenOffFor(int minutes) {
        screen(false);
        ctx.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        shadowOf(Looper.getMainLooper()).idle();
        advance(minutes * 60_000L);
        screen(true);
        ctx.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void aShortBreakDoesNotRestartTheHour() {
        open(YT);
        useFor(50);
        screenOffFor(2);
        useFor(10);
        assertTrue(said().contains("Atención: la pantalla lleva encendida una hora."));
    }

    @Test
    public void aRealBreakRestartsTheHour() {
        open(YT);
        useFor(50);
        screenOffFor(6);
        useFor(15);
        assertFalse(said().contains("Atención: la pantalla lleva encendida una hora."));
    }

    // ---------------------------------------------------------------- screen on

    @Test
    public void keepsTheScreenOnWhileUseIsAllowed() {
        open(YT);
        useFor(1);
        assertTrue(guard.isHoldingScreenOn());
        screenOffFor(1);
        prefs.setKeepScreenOn(false);
        useFor(1);
        assertFalse(guard.isHoldingScreenOn());
    }

    @Test
    public void releasesTheScreenWhenThePhoneIsLockedOrTheAdultUsesIt() {
        open(YT);
        useFor(1);
        assertTrue(guard.isHoldingScreenOn());
        prefs.startAdultSession();
        guard.tick();
        assertFalse(guard.isHoldingScreenOn());
    }
}
