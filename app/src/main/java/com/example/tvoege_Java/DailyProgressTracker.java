package com.example.tvoege_Java;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Чистая логика ежедневной цели и серии ответов.
 * Не зависит от Android и использует только {@link Calendar} (без java.time).
 */
public final class DailyProgressTracker {

    public static final int DAILY_GOAL = 15;
    private static final long MILLIS_PER_DAY = 86_400_000L;

    private DailyProgressTracker() {
    }

    /** Неизменяемое состояние прогресса дня и серии. */
    public static final class Snapshot {
        public final long lastActiveDay;
        public final int todayCount;
        public final int currentStreak;
        public final int bestStreak;

        public Snapshot(long lastActiveDay, int todayCount, int currentStreak, int bestStreak) {
            this.lastActiveDay = lastActiveDay;
            this.todayCount = todayCount;
            this.currentStreak = currentStreak;
            this.bestStreak = bestStreak;
        }

        public static Snapshot empty() {
            return new Snapshot(-1L, 0, 0, 0);
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Snapshot)) {
                return false;
            }
            Snapshot that = (Snapshot) other;
            return lastActiveDay == that.lastActiveDay
                    && todayCount == that.todayCount
                    && currentStreak == that.currentStreak
                    && bestStreak == that.bestStreak;
        }

        @Override
        public int hashCode() {
            int result = (int) (lastActiveDay ^ (lastActiveDay >>> 32));
            result = 31 * result + todayCount;
            result = 31 * result + currentStreak;
            result = 31 * result + bestStreak;
            return result;
        }
    }

    /** Результат зачёта одного ответа. */
    public static final class Result {
        public final Snapshot snapshot;
        public final boolean goalJustReached;

        public Result(Snapshot snapshot, boolean goalJustReached) {
            this.snapshot = snapshot;
            this.goalJustReached = goalJustReached;
        }
    }

    /**
     * Учитывает зачтённый ответ (верный или первый неверный на карточке).
     * Повторные ошибки и переход после ошибки сюда не передаются.
     */
    public static Result recordCleanAnswer(Snapshot prev, long currentEpochDay) {
        if (prev == null) {
            prev = Snapshot.empty();
        }
        long lastDay = prev.lastActiveDay;
        int newTodayCount;
        int newCurrentStreak;
        int prevTodayForCurrentDay;

        if (lastDay < 0L) {
            newTodayCount = 1;
            newCurrentStreak = 1;
            prevTodayForCurrentDay = 0;
        } else if (currentEpochDay < lastDay) {
            // Часы перевели назад: серию не рвём, но ответ засчитываем.
            newTodayCount = prev.todayCount + 1;
            newCurrentStreak = Math.max(1, prev.currentStreak);
            prevTodayForCurrentDay = prev.todayCount;
        } else if (currentEpochDay == lastDay) {
            newTodayCount = prev.todayCount + 1;
            newCurrentStreak = Math.max(1, prev.currentStreak);
            prevTodayForCurrentDay = prev.todayCount;
        } else if (currentEpochDay == lastDay + 1L) {
            newTodayCount = 1;
            newCurrentStreak = prev.currentStreak + 1;
            prevTodayForCurrentDay = 0;
        } else {
            newTodayCount = 1;
            newCurrentStreak = 1;
            prevTodayForCurrentDay = 0;
        }

        long newLastActiveDay = Math.max(lastDay, currentEpochDay);
        int newBestStreak = Math.max(prev.bestStreak, newCurrentStreak);
        boolean goalJustReached = prevTodayForCurrentDay < DAILY_GOAL
                && newTodayCount >= DAILY_GOAL;
        return new Result(
                new Snapshot(newLastActiveDay, newTodayCount, newCurrentStreak, newBestStreak),
                goalJustReached);
    }

    /** Возвращает состояние для отображения на указанный день без изменения сохранённых данных. */
    public static Snapshot viewForDay(Snapshot saved, long currentEpochDay) {
        if (saved == null) {
            return Snapshot.empty();
        }
        if (saved.lastActiveDay < 0L) {
            return new Snapshot(saved.lastActiveDay, 0, 0, saved.bestStreak);
        }
        if (currentEpochDay <= saved.lastActiveDay) {
            return saved;
        }
        if (currentEpochDay == saved.lastActiveDay + 1L) {
            return new Snapshot(saved.lastActiveDay, 0, saved.currentStreak, saved.bestStreak);
        }
        return new Snapshot(saved.lastActiveDay, 0, 0, saved.bestStreak);
    }

    /** Номер локального календарного дня, приведённый к полуночи UTC. */
    public static long epochDay(Calendar calendar) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(Calendar.YEAR, calendar.get(Calendar.YEAR));
        utc.set(Calendar.MONTH, calendar.get(Calendar.MONTH));
        utc.set(Calendar.DAY_OF_MONTH, calendar.get(Calendar.DAY_OF_MONTH));
        return utc.getTimeInMillis() / MILLIS_PER_DAY;
    }

    public static long todayEpochDay() {
        return epochDay(Calendar.getInstance());
    }
}
