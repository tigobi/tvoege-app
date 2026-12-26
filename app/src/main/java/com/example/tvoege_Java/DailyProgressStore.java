package com.example.tvoege_Java;

import android.content.Context;
import android.content.SharedPreferences;

/** Простое хранилище ежедневной цели и серии в SharedPreferences. */
public final class DailyProgressStore {

    private static final String PREFS_NAME = "daily_progress";
    private static final String KEY_LAST_ACTIVE_DAY = "last_active_day";
    private static final String KEY_TODAY_COUNT = "today_count";
    private static final String KEY_CURRENT_STREAK = "current_streak";
    private static final String KEY_BEST_STREAK = "best_streak";

    private final SharedPreferences prefs;

    public DailyProgressStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public DailyProgressTracker.Snapshot load() {
        return new DailyProgressTracker.Snapshot(
                prefs.getLong(KEY_LAST_ACTIVE_DAY, -1L),
                prefs.getInt(KEY_TODAY_COUNT, 0),
                prefs.getInt(KEY_CURRENT_STREAK, 0),
                prefs.getInt(KEY_BEST_STREAK, 0));
    }

    public void save(DailyProgressTracker.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        prefs.edit()
                .putLong(KEY_LAST_ACTIVE_DAY, snapshot.lastActiveDay)
                .putInt(KEY_TODAY_COUNT, snapshot.todayCount)
                .putInt(KEY_CURRENT_STREAK, snapshot.currentStreak)
                .putInt(KEY_BEST_STREAK, snapshot.bestStreak)
                .apply();
    }

    public void reset() {
        prefs.edit().clear().apply();
    }
}
