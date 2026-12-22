package com.turbodroid.tv;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class GuardConfig {

    public static final String PREFS_NAME = "turbodroid_prefs";

    public static final String KEY_MAX_PROCESSES = "max_background_processes";
    public static final String KEY_SWEEP_SECONDS = "sweep_interval_seconds";
    public static final String KEY_STRATEGY = "kill_strategy";
    public static final String KEY_AUTO_LAUNCH_UI = "launch_ui_on_boot";
    public static final String KEY_GUARD_ENABLED = "guard_enabled";
    public static final String KEY_APPLY_OS_LIMIT = "apply_os_limit";
    public static final String KEY_WHITELIST = "whitelisted_packages";
    public static final String KEY_TOTAL_KILLED = "total_killed_count";
    public static final String KEY_LAST_SWEEP_TIME = "last_sweep_timestamp";
    public static final String KEY_LAST_KILLED_SUMMARY = "last_killed_summary";

    public static final String STRATEGY_RAM = "ram";
    public static final String STRATEGY_CPU = "cpu";
    public static final String STRATEGY_LRU = "lru";

    public static final String APP_DISPLAY_NAME = "TurboDroid(TV Mobile)";
    public static final int DEFAULT_MAX_PROCESSES = 3;
    public static final int DEFAULT_SWEEP_SECONDS = 15;
    public static final int DEFAULT_RAM_THRESHOLD_MB = 120;
    public static final String DEFAULT_STRATEGY = STRATEGY_RAM;
    public static final boolean DEFAULT_AUTO_START_ON_BOOT = true;
    public static final boolean DEFAULT_LAUNCH_UI_ON_BOOT = true;
    public static final boolean DEFAULT_ALWAYS_ON_FOREGROUND = true;
    public static final boolean DEFAULT_APPLY_OS_LIMIT = true;
    public static final boolean DEFAULT_KEEP_SCREEN_AWAKE_TV = false;

    private static final String[] DEFAULT_WHITELIST_ARRAY = new String[] {
        "com.turbodroid.tv",
        "com.android.systemui",
        "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin",
        "com.android.settings",
        "com.android.providers.tv",
        "org.xbmc.kodi",
        "com.teamsmart.videomanager.tv",
        "com.whatsapp"
    };

    private GuardConfig() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static int getMaxProcesses(Context ctx) {
        return Math.max(0, prefs(ctx).getInt(KEY_MAX_PROCESSES, DEFAULT_MAX_PROCESSES));
    }

    public static void setMaxProcesses(Context ctx, int value) {
        prefs(ctx).edit().putInt(KEY_MAX_PROCESSES, Math.max(0, value)).apply();
    }

    public static int getSweepSeconds(Context ctx) {
        return Math.max(5, prefs(ctx).getInt(KEY_SWEEP_SECONDS, DEFAULT_SWEEP_SECONDS));
    }

    public static void setSweepSeconds(Context ctx, int seconds) {
        prefs(ctx).edit().putInt(KEY_SWEEP_SECONDS, Math.max(5, seconds)).apply();
    }

    public static String getStrategy(Context ctx) {
        return prefs(ctx).getString(KEY_STRATEGY, DEFAULT_STRATEGY);
    }

    public static void setStrategy(Context ctx, String strategy) {
        prefs(ctx).edit().putString(KEY_STRATEGY, strategy).apply();
    }

    public static boolean isGuardEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_GUARD_ENABLED, true);
    }

    public static void setGuardEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_GUARD_ENABLED, enabled).apply();
    }

    public static boolean shouldLaunchUiOnBoot(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_LAUNCH_UI, DEFAULT_LAUNCH_UI_ON_BOOT);
    }

    public static void setLaunchUiOnBoot(Context ctx, boolean launch) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_LAUNCH_UI, launch).apply();
    }

    public static boolean shouldApplyOsLimit(Context ctx) {
        return prefs(ctx).getBoolean(KEY_APPLY_OS_LIMIT, DEFAULT_APPLY_OS_LIMIT);
    }

    public static Set<String> getWhitelist(Context ctx) {
        Set<String> saved = prefs(ctx).getStringSet(KEY_WHITELIST, null);
        if (saved == null) {
            return new HashSet<String>(Arrays.asList(DEFAULT_WHITELIST_ARRAY));
        }
        return new HashSet<String>(saved);
    }

    public static void setWhitelist(Context ctx, Set<String> packages) {
        Set<String> copy = new HashSet<String>(packages);
        copy.add(ctx.getPackageName());
        prefs(ctx).edit().putStringSet(KEY_WHITELIST, copy).apply();
    }

    public static long getTotalKilled(Context ctx) {
        return prefs(ctx).getLong(KEY_TOTAL_KILLED, 0L);
    }

    public static void recordSweep(Context ctx, int killedNow, String summary) {
        long total = getTotalKilled(ctx) + killedNow;
        prefs(ctx).edit()
                .putLong(KEY_TOTAL_KILLED, total)
                .putLong(KEY_LAST_SWEEP_TIME, System.currentTimeMillis())
                .putString(KEY_LAST_KILLED_SUMMARY, summary)
                .apply();
    }

    public static String getLastSummary(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_KILLED_SUMMARY, "Waiting for first sweep");
    }
}
