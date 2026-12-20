package app.miinicio.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.Calendar;
import java.util.List;
import java.util.Map;

/** Allowed hours, days, the daily limit and the screen-time store. Android 7 and Android 12. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 31})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class ScheduleTest {
    private static final int MON_TO_FRI = 0x1F;
    private static final int FRIDAY = 1 << 4;
    private Context ctx;
    private Prefs prefs;

    @Before
    public void setUp() throws Exception {
        TestPhone.resetPrefs();
        ctx = TestPhone.ctx();
        prefs = Prefs.get(ctx);
    }

    @After
    public void tearDown() {
        Clock.setForTests(-1);
    }

    /** 18 December 2026 is a Friday. */
    private static long fri(int h, int m) {
        return TestPhone.at(2026, 12, 18, h, m);
    }

    @Test
    public void testDatesAreWhatTheTestsAssume() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(fri(12, 0));
        assertEquals(Calendar.FRIDAY, c.get(Calendar.DAY_OF_WEEK));
        assertEquals(4, Schedule.dayIndex(c));
    }

    @Test
    public void withoutScheduleEverythingIsAllowed() {
        assertTrue(Schedule.withinSchedule(prefs, fri(3, 0)));
        assertEquals(Schedule.State.OK, Schedule.state(ctx, fri(3, 0)));
    }

    @Test
    public void allowedHours() {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 20 * 60);
        assertFalse(Schedule.withinSchedule(prefs, fri(7, 59)));
        assertTrue(Schedule.withinSchedule(prefs, fri(8, 0)));
        assertTrue(Schedule.withinSchedule(prefs, fri(19, 59)));
        assertFalse(Schedule.withinSchedule(prefs, fri(20, 0)));
        assertEquals(Schedule.State.OUTSIDE_SCHEDULE, Schedule.state(ctx, fri(21, 0)));
    }

    @Test
    public void allowedDays() {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 20 * 60);
        prefs.setScheduleDays(MON_TO_FRI);
        assertTrue(Schedule.withinSchedule(prefs, fri(10, 0)));
        assertFalse(Schedule.withinSchedule(prefs, TestPhone.at(2026, 12, 19, 10, 0))); // Saturday
    }

    @Test
    public void windowAcrossMidnightBelongsToTheDayItStarted() {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(18 * 60, 60); // 18:00 to 01:00
        prefs.setScheduleDays(FRIDAY);
        assertTrue(Schedule.withinSchedule(prefs, fri(23, 0)));
        assertTrue(Schedule.withinSchedule(prefs, TestPhone.at(2026, 12, 19, 0, 30))); // Friday night
        assertFalse(Schedule.withinSchedule(prefs, TestPhone.at(2026, 12, 19, 18, 30))); // Saturday
        assertFalse(Schedule.withinSchedule(prefs, fri(0, 30))); // Thursday night
    }

    @Test
    public void nextStartIsDescribedInWords() {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 20 * 60);
        prefs.setScheduleDays(MON_TO_FRI);
        long now = fri(21, 0);
        long next = Schedule.nextAllowedStart(prefs, now);
        assertEquals(TestPhone.at(2026, 12, 21, 8, 0), next);
        assertTrue(Schedule.when(ctx, next, now), Schedule.when(ctx, next, now).startsWith("el lunes a las 8:00"));
        assertTrue(Schedule.when(ctx, Schedule.nextAllowedStart(prefs, fri(7, 0)), fri(7, 0)).startsWith("hoy a las 8:00"));
        long thu = TestPhone.at(2026, 12, 17, 21, 0);
        assertTrue(Schedule.when(ctx, Schedule.nextAllowedStart(prefs, thu), thu).startsWith("mañana a las 8:00"));
    }

    @Test
    public void timeLeftBeforeTheScheduleEnds() {
        prefs.setScheduleEnabled(true);
        prefs.setScheduleTimes(8 * 60, 20 * 60);
        assertEquals(30 * 60_000L, Schedule.msUntilScheduleEnd(prefs, fri(19, 30)));
        assertEquals(0, Schedule.msUntilScheduleEnd(prefs, fri(21, 0)));
    }

    @Test
    public void dailyLimitAndExtraTime() {
        long now = fri(16, 0);
        Clock.setForTests(now);
        prefs.setDailyLimitMinutes(60);
        UsageStore.get(ctx).add(now, "com.kids.paint", 59 * 60_000L);
        assertEquals(Schedule.State.OK, Schedule.state(ctx, now));
        assertEquals(60_000L, Schedule.remainingMs(ctx, now));

        UsageStore.get(ctx).add(now, "com.kids.paint", 60_000L);
        assertEquals(Schedule.State.LIMIT_REACHED, Schedule.state(ctx, now));

        prefs.addBonusMinutesToday(15);
        assertEquals(Schedule.State.OK, Schedule.state(ctx, now));
        assertEquals(15 * 60_000L, Schedule.remainingMs(ctx, now));
    }

    @Test
    public void limitAndExtraTimeStartOverTheNextDay() {
        long friday = fri(16, 0);
        Clock.setForTests(friday);
        prefs.setDailyLimitMinutes(60);
        prefs.addBonusMinutesToday(30);
        UsageStore.get(ctx).add(friday, "com.kids.paint", 90 * 60_000L);
        assertEquals(Schedule.State.LIMIT_REACHED, Schedule.state(ctx, friday));

        long saturday = TestPhone.at(2026, 12, 19, 9, 0);
        Clock.setForTests(saturday);
        assertEquals(0, prefs.bonusMinutesToday());
        assertEquals(Schedule.State.OK, Schedule.state(ctx, saturday));
        assertEquals(60 * 60_000L, Schedule.remainingMs(ctx, saturday));
    }

    @Test
    public void durationsInWordsAndNumbers() {
        assertEquals("45 min", Schedule.duration(45 * 60_000L));
        assertEquals("1 h", Schedule.duration(60 * 60_000L));
        assertEquals("1 h 05 min", Schedule.duration(65 * 60_000L));
        assertEquals("una hora", Schedule.spokenDuration(60 * 60_000L));
        assertEquals("una hora y 30 minutos", Schedule.spokenDuration(90 * 60_000L));
        assertEquals("2 horas", Schedule.spokenDuration(120 * 60_000L));
    }

    @Test
    public void storeKeepsTimePerAppAndTheLog() {
        UsageStore s = UsageStore.get(ctx);
        long now = fri(16, 0);
        s.add(now, "a", 60_000);
        s.add(now, "b", 180_000);
        s.add(now, "a", 30_000);
        String day = UsageStore.dayKey(now);
        assertEquals(270_000, s.total(day));
        List<Map.Entry<String, Long>> apps = s.apps(day);
        assertEquals("b", apps.get(0).getKey());
        assertEquals(90_000L, (long) apps.get(1).getValue());

        s.log(fri(16, 1), "Se abrió A");
        s.log(fri(16, 2), "Se cerró A");
        List<String[]> log = s.logFor(day);
        assertEquals("16:02", log.get(0)[0]);
        assertEquals("Se cerró A", log.get(0)[1]);
    }

    @Test
    public void oldDaysAreForgotten() {
        UsageStore s = UsageStore.get(ctx);
        long old = TestPhone.at(2026, 11, 20, 12, 0);
        s.add(old, "a", 60_000);
        s.add(fri(12, 0), "a", 60_000); // a new day: entries older than two weeks go
        assertEquals(0, s.total(UsageStore.dayKey(old)));
        assertTrue(s.apps(UsageStore.dayKey(old)).isEmpty());
        assertEquals(60_000, s.total(UsageStore.dayKey(fri(12, 0))));
    }
}
