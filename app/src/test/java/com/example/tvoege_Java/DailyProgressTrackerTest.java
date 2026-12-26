package com.example.tvoege_Java;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Проверяет чистую логику дневной цели и серии без Android. */
public class DailyProgressTrackerTest {

    @Test
    public void firstAnswerStartsDayAndStreak() {
        DailyProgressTracker.Result result = DailyProgressTracker.recordCleanAnswer(
                DailyProgressTracker.Snapshot.empty(), 100L);

        assertEquals(100L, result.snapshot.lastActiveDay);
        assertEquals(1, result.snapshot.todayCount);
        assertEquals(1, result.snapshot.currentStreak);
        assertEquals(1, result.snapshot.bestStreak);
        assertFalse(result.goalJustReached);
    }

    @Test
    public void sameDayIncrementsTodayCountWithoutChangingStreak() {
        DailyProgressTracker.Snapshot start =
                new DailyProgressTracker.Snapshot(100L, 2, 4, 6);

        DailyProgressTracker.Result result =
                DailyProgressTracker.recordCleanAnswer(start, 100L);

        assertEquals(100L, result.snapshot.lastActiveDay);
        assertEquals(3, result.snapshot.todayCount);
        assertEquals(4, result.snapshot.currentStreak);
        assertEquals(6, result.snapshot.bestStreak);
        assertFalse(result.goalJustReached);
    }

    @Test
    public void sameDayZeroStreakBecomesOne() {
        DailyProgressTracker.Snapshot start =
                new DailyProgressTracker.Snapshot(100L, 0, 0, 2);

        DailyProgressTracker.Result result =
                DailyProgressTracker.recordCleanAnswer(start, 100L);

        assertEquals(1, result.snapshot.todayCount);
        assertEquals(1, result.snapshot.currentStreak);
        assertEquals(2, result.snapshot.bestStreak);
    }

    @Test
    public void nextDayStartsTodayCountAtOneAndExtendsStreak() {
        DailyProgressTracker.Snapshot start =
                new DailyProgressTracker.Snapshot(100L, 15, 3, 3);

        DailyProgressTracker.Result result =
                DailyProgressTracker.recordCleanAnswer(start, 101L);

        assertEquals(101L, result.snapshot.lastActiveDay);
        assertEquals(1, result.snapshot.todayCount);
        assertEquals(4, result.snapshot.currentStreak);
        assertEquals(4, result.snapshot.bestStreak);
        assertFalse(result.goalJustReached);
    }

    @Test
    public void gapMoreThanOneDayResetsStreakButKeepsBest() {
        DailyProgressTracker.Snapshot start =
                new DailyProgressTracker.Snapshot(100L, 8, 5, 9);

        DailyProgressTracker.Result result =
                DailyProgressTracker.recordCleanAnswer(start, 103L);

        assertEquals(103L, result.snapshot.lastActiveDay);
        assertEquals(1, result.snapshot.todayCount);
        assertEquals(1, result.snapshot.currentStreak);
        assertEquals(9, result.snapshot.bestStreak);
        assertFalse(result.goalJustReached);
    }

    @Test
    public void goalFiresOnceAtFifteenNotAtFourteenOrSixteen() {
        DailyProgressTracker.Snapshot snapshot = DailyProgressTracker.Snapshot.empty();

        for (int i = 1; i <= 13; i++) {
            DailyProgressTracker.Result result =
                    DailyProgressTracker.recordCleanAnswer(snapshot, 200L);
            snapshot = result.snapshot;
            assertFalse("Цель не должна срабатывать на ответе " + i, result.goalJustReached);
            assertEquals(i, snapshot.todayCount);
        }

        DailyProgressTracker.Result fourteenth =
                DailyProgressTracker.recordCleanAnswer(snapshot, 200L);
        snapshot = fourteenth.snapshot;
        assertFalse("На 14-м ответе цель ещё не достигнута", fourteenth.goalJustReached);
        assertEquals(14, snapshot.todayCount);

        DailyProgressTracker.Result fifteenth =
                DailyProgressTracker.recordCleanAnswer(snapshot, 200L);
        snapshot = fifteenth.snapshot;
        assertTrue("На 15-м ответе цель должна сработать", fifteenth.goalJustReached);
        assertEquals(15, snapshot.todayCount);

        DailyProgressTracker.Result sixteenth =
                DailyProgressTracker.recordCleanAnswer(snapshot, 200L);
        assertFalse("На 16-м ответе цель не должна срабатывать повторно",
                sixteenth.goalJustReached);
        assertEquals(16, sixteenth.snapshot.todayCount);
    }

    @Test
    public void clockMovedBackwardDoesNotBreakStreak() {
        DailyProgressTracker.Snapshot start =
                new DailyProgressTracker.Snapshot(100L, 14, 5, 7);

        DailyProgressTracker.Result result =
                DailyProgressTracker.recordCleanAnswer(start, 99L);

        assertEquals("Дата последней активности не откатывается назад",
                100L, result.snapshot.lastActiveDay);
        assertEquals(15, result.snapshot.todayCount);
        assertEquals(5, result.snapshot.currentStreak);
        assertEquals(7, result.snapshot.bestStreak);
        assertTrue("15-й ответ должен закрыть цель даже при переводе часов",
                result.goalJustReached);
    }

    @Test
    public void viewForDayShowsZeroTodayAndResetsMissedStreakButKeepsBest() {
        DailyProgressTracker.Snapshot saved =
                new DailyProgressTracker.Snapshot(100L, 5, 4, 7);

        DailyProgressTracker.Snapshot sameDay =
                DailyProgressTracker.viewForDay(saved, 100L);
        assertEquals(5, sameDay.todayCount);
        assertEquals(4, sameDay.currentStreak);
        assertEquals(7, sameDay.bestStreak);

        DailyProgressTracker.Snapshot nextDay =
                DailyProgressTracker.viewForDay(saved, 101L);
        assertEquals(0, nextDay.todayCount);
        assertEquals(4, nextDay.currentStreak);
        assertEquals(7, nextDay.bestStreak);

        DailyProgressTracker.Snapshot missedDay =
                DailyProgressTracker.viewForDay(saved, 102L);
        assertEquals(0, missedDay.todayCount);
        assertEquals(0, missedDay.currentStreak);
        assertEquals(7, missedDay.bestStreak);

        DailyProgressTracker.Snapshot emptyView =
                DailyProgressTracker.viewForDay(DailyProgressTracker.Snapshot.empty(), 102L);
        assertEquals(0, emptyView.todayCount);
        assertEquals(0, emptyView.currentStreak);
        assertEquals(0, emptyView.bestStreak);
    }

    @Test
    public void dayKeyIsStableForLocalDateAndChangesOnNextDay() {
        TimeZone zone = TimeZone.getTimeZone("Europe/Moscow");
        Calendar lateEvening = Calendar.getInstance(zone);
        lateEvening.clear();
        lateEvening.set(2026, Calendar.MARCH, 28, 23, 59, 0);
        Calendar nextMorning = Calendar.getInstance(zone);
        nextMorning.clear();
        nextMorning.set(2026, Calendar.MARCH, 29, 0, 1, 0);

        long firstDay = DailyProgressTracker.epochDay(lateEvening);
        long secondDay = DailyProgressTracker.epochDay(nextMorning);

        assertEquals("Соседние локальные даты должны отличаться на один день",
                1L, secondDay - firstDay);
    }
}
