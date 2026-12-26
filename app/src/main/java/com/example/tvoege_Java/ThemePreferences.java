package com.example.tvoege_Java;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Хранит выбранный пользователем режим темы приложения. */
public final class ThemePreferences {

    public static final int MODE_FOLLOW_SYSTEM = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    public static final int MODE_NIGHT_NO = AppCompatDelegate.MODE_NIGHT_NO;
    public static final int MODE_NIGHT_YES = AppCompatDelegate.MODE_NIGHT_YES;

    private static final String PREFS_NAME = "theme_prefs";
    private static final String KEY_THEME_MODE = "theme_mode";

    private ThemePreferences() {
    }

    public static int getSavedMode(Context context) {
        int saved = prefs(context).getInt(KEY_THEME_MODE, MODE_FOLLOW_SYSTEM);
        if (saved == MODE_NIGHT_NO || saved == MODE_NIGHT_YES
                || saved == MODE_FOLLOW_SYSTEM) {
            return saved;
        }
        return MODE_FOLLOW_SYSTEM;
    }

    public static void saveMode(Context context, int mode) {
        prefs(context).edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
