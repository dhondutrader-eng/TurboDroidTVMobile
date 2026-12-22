package com.turbodroid.tv;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Debug;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ProcessManagerHelper {

    private static final String TAG = "TurboDroidEngine";

    public static class AppProcessEntry {
        public String packageName;
        public String label;
        public int pid;
        public int ramMb;
        public long lastUsedMs;
        public boolean isWhitelisted;
        public boolean isForeground;
        public long cpuTicks;
    }

    public static class SweepResult {
        public int limit;
        public int totalBgBefore;
        public int killedCount;
        public int remainingBgCount;
        public long availableRamMb;
        public long totalRamMb;
        public boolean osLimitApplied;
        public String summary;
    }

    private ProcessManagerHelper() {}

    public static boolean hasUsageStatsPermission(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP_MR1) {
            return true;
        }
        try {
            AppOpsManager appOps = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            int mode = appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    ctx.getPackageName()
            );
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasWriteSecureSettings(Context ctx) {
        return ctx.checkCallingOrSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean applyGlobalProcessLimit(Context ctx, int limit) {
        if (!hasWriteSecureSettings(ctx)) {
            return false;
        }
        int safeLimit = Math.max(0, limit);
        try {
            Settings.Global.putString(
                    ctx.getContentResolver(),
                    "activity_manager_constants",
                    "max_cached_processes=" + safeLimit
            );
            Settings.Global.putInt(
                    ctx.getContentResolver(),
                    "background_process_limit",
                    safeLimit
            );
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Failed writing global process limit", t);
            return false;
        }
    }

    public static List<AppProcessEntry> getBackgroundApps(Context ctx) {
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        PackageManager pm = ctx.getPackageManager();
        Set<String> whitelist = GuardConfig.getWhitelist(ctx);
        String defaultHome = getDefaultLauncherPackage(pm);
        String selfPkg = ctx.getPackageName();

        Map<String, AppProcessEntry> entries = new HashMap<String, AppProcessEntry>();

        List<ActivityManager.RunningAppProcessInfo> running =
                (am != null) ? am.getRunningAppProcesses() : null;
        if (running != null) {
            for (ActivityManager.RunningAppProcessInfo info : running) {
                if (info.pkgList == null) continue;
                for (String pkgName : info.pkgList) {
                    if (shouldSkipSystemCore(pkgName, selfPkg, defaultHome)) continue;
                    AppProcessEntry e = new AppProcessEntry();
                    e.packageName = pkgName;
                    e.label = resolveLabel(pm, pkgName);
                    e.pid = info.pid;
                    e.isForeground = (info.importance
                            == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND);
                    e.isWhitelisted = whitelist.contains(pkgName);
                    e.ramMb = getProcessRamMb(am, info.pid);
                    e.cpuTicks = readProcCpuTicks(info.pid);
                    e.lastUsedMs = System.currentTimeMillis();
                    entries.put(pkgName, e);
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1
                && hasUsageStatsPermission(ctx)) {
            UsageStatsManager usm =
                    (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            long windowStart = now - (1000L * 60L * 60L * 4L);
            List<UsageStats> stats = (usm != null)
                    ? usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, windowStart, now)
                    : null;
            if (stats != null) {
                String mostRecentPkg = null;
                long mostRecentTs = 0L;
                for (UsageStats s : stats) {
                    if (s.getLastTimeUsed() > mostRecentTs) {
                        mostRecentTs = s.getLastTimeUsed();
                        mostRecentPkg = s.getPackageName();
                    }
                }
                for (UsageStats s : stats) {
                    String pkgName = s.getPackageName();
                    if (shouldSkipSystemCore(pkgName, selfPkg, defaultHome)) continue;
                    if (!isKillableUserOrHeavyApp(pm, pkgName)) continue;

                    AppProcessEntry e = entries.get(pkgName);
                    if (e == null) {
                        e = new AppProcessEntry();
                        e.packageName = pkgName;
                        e.label = resolveLabel(pm, pkgName);
                        e.pid = -1;
                        e.ramMb = estimateCachedRamMb(pkgName);
                        e.isWhitelisted = whitelist.contains(pkgName);
                        entries.put(pkgName, e);
                    }
                    e.lastUsedMs = Math.max(e.lastUsedMs, s.getLastTimeUsed());
                    if (pkgName.equals(mostRecentPkg)) {
                        e.isForeground = true;
                    }
                }
            }
        }

        return new ArrayList<AppProcessEntry>(entries.values());
    }

    public static SweepResult enforceLimit(Context ctx) {
        SweepResult result = new SweepResult();
        int limit = GuardConfig.getMaxProcesses(ctx);
        String strategy = GuardConfig.getStrategy(ctx);
        result.limit = limit;

        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (GuardConfig.shouldApplyOsLimit(ctx)) {
            result.osLimitApplied = applyGlobalProcessLimit(ctx, limit);
        }

        List<AppProcessEntry> all = getBackgroundApps(ctx);
        List<AppProcessEntry> candidates = new ArrayList<AppProcessEntry>();

        for (AppProcessEntry entry : all) {
            if (!entry.isForeground && !entry.isWhitelisted) {
                candidates.add(entry);
            }
        }

        result.totalBgBefore = candidates.size();

        if (GuardConfig.STRATEGY_RAM.equals(strategy)) {
            Collections.sort(candidates, new Comparator<AppProcessEntry>() {
                @Override
                public int compare(AppProcessEntry a, AppProcessEntry b) {
                    return Integer.compare(a.ramMb, b.ramMb);
                }
            });
        } else if (GuardConfig.STRATEGY_CPU.equals(strategy)) {
            Collections.sort(candidates, new Comparator<AppProcessEntry>() {
                @Override
                public int compare(AppProcessEntry a, AppProcessEntry b) {
                    return Long.compare(a.cpuTicks, b.cpuTicks);
                }
            });
        } else {
            Collections.sort(candidates, new Comparator<AppProcessEntry>() {
                @Override
                public int compare(AppProcessEntry a, AppProcessEntry b) {
                    return Long.compare(b.lastUsedMs, a.lastUsedMs);
                }
            });
        }

        int killed = 0;
        StringBuilder killedNames = new StringBuilder();
        if (am != null && candidates.size() > limit) {
            for (int i = limit; i < candidates.size(); i++) {
                AppProcessEntry victim = candidates.get(i);
                try {
                    am.killBackgroundProcesses(victim.packageName);
                    killed++;
                    if (killedNames.length() > 0) killedNames.append(", ");
                    killedNames.append(victim.label);
                } catch (Throwable t) {
                    Log.w(TAG, "Failed killing " + victim.packageName, t);
                }
            }
        }

        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) {
            am.getMemoryInfo(mi);
            result.availableRamMb = mi.availMem / (1024L * 1024L);
            result.totalRamMb = mi.totalMem / (1024L * 1024L);
        }

        result.killedCount = killed;
        result.remainingBgCount = Math.max(0, result.totalBgBefore - killed);
        result.summary = (killed > 0)
                ? "Closed: " + killedNames.toString()
                : "Within limit (" + result.totalBgBefore + "/" + limit + ")";

        GuardConfig.recordSweep(ctx, killed, result.summary);
        return result;
    }

    private static boolean shouldSkipSystemCore(String pkgName, String selfPkg, String homePkg) {
        if (pkgName == null || pkgName.isEmpty()) return true;
        if (pkgName.equals(selfPkg)) return true;
        if (pkgName.equals(homePkg)) return true;
        return BloatwareCatalog.isProtectedCore(pkgName);
    }

    private static boolean isKillableUserOrHeavyApp(PackageManager pm, String pkgName) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkgName, 0);
            boolean isSystem = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            boolean isUpdatedSystem = (info.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
            return !isSystem || isUpdatedSystem;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int getProcessRamMb(ActivityManager am, int pid) {
        if (am == null || pid <= 0) return 0;
        try {
            Debug.MemoryInfo[] info = am.getProcessMemoryInfo(new int[] { pid });
            if (info != null && info.length > 0) {
                return info[0].getTotalPss() / 1024;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private static long readProcCpuTicks(int pid) {
        if (pid <= 0) return 0L;
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader("/proc/" + pid + "/stat"));
            String line = reader.readLine();
            if (line == null) return 0L;
            String[] parts = line.split(" ");
            if (parts.length > 16) {
                long utime = Long.parseLong(parts[13]);
                long stime = Long.parseLong(parts[14]);
                return utime + stime;
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (reader != null) reader.close(); } catch (Throwable ignored) {}
        }
        return 0L;
    }

    private static int estimateCachedRamMb(String pkgName) {
        return 80 + Math.abs(pkgName.hashCode() % 140);
    }

    private static String resolveLabel(PackageManager pm, String pkgName) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkgName, 0);
            CharSequence label = pm.getApplicationLabel(info);
            return label != null ? label.toString() : pkgName;
        } catch (Throwable t) {
            return pkgName;
        }
    }

    private static String getDefaultLauncherPackage(PackageManager pm) {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) {
                return ri.activityInfo.packageName;
            }
        } catch (Throwable ignored) {}
        return "";
    }
}
