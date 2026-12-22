package com.turbodroid.tv;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

public class ProcessGuardService extends Service {

    public static final String ACTION_BOOT_START = "com.turbodroid.tv.ACTION_BOOT_START";
    public static final String ACTION_SWEEP_NOW = "com.turbodroid.tv.ACTION_SWEEP_NOW";
    public static final String ACTION_APPLY_LIMIT = "com.turbodroid.tv.ACTION_APPLY_LIMIT";
    public static final String ACTION_STOP = "com.turbodroid.tv.ACTION_STOP";

    private static final String CHANNEL_ID = "turbodroid_guard_channel";
    private static final int NOTIFICATION_ID = 1001;
    private static final String TAG = "TurboDroidService";

    private Handler handler;
    private boolean running = false;

    private final Runnable sweepRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            if (GuardConfig.isGuardEnabled(ProcessGuardService.this)) {
                runSweep();
            }
            long delayMs = GuardConfig.getSweepSeconds(ProcessGuardService.this) * 1000L;
            handler.postDelayed(this, delayMs);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        createNotificationChannel();
        startForegroundSafe("Active · Limit: " + GuardConfig.getMaxProcesses(this) + " background apps");
        running = true;

        if (GuardConfig.shouldApplyOsLimit(this)) {
            ProcessManagerHelper.applyGlobalProcessLimit(this, GuardConfig.getMaxProcesses(this));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = (intent != null) ? intent.getAction() : null;

        if (ACTION_STOP.equals(action)) {
            running = false;
            handler.removeCallbacks(sweepRunnable);
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_APPLY_LIMIT.equals(action)) {
            int limit = GuardConfig.getMaxProcesses(this);
            if (GuardConfig.shouldApplyOsLimit(this)) {
                ProcessManagerHelper.applyGlobalProcessLimit(this, limit);
            }
            runSweep();
        } else if (ACTION_SWEEP_NOW.equals(action) || ACTION_BOOT_START.equals(action)) {
            runSweep();
        }

        handler.removeCallbacks(sweepRunnable);
        handler.postDelayed(sweepRunnable, 1500L);

        return START_STICKY;
    }

    private void runSweep() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ProcessManagerHelper.SweepResult result =
                            ProcessManagerHelper.enforceLimit(ProcessGuardService.this);
                    String statusText = "Limit: " + result.limit
                            + " · Active: " + result.remainingBgCount
                            + " · Killed: " + result.killedCount;
                    updateNotification(statusText);
                    Log.i(TAG, statusText + " (" + result.summary + ")");
                } catch (Throwable t) {
                    Log.e(TAG, "Sweep failed", t);
                }
            }
        }).start();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "TurboDroid Background Guard",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keeps background apps within your configured limit");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0, openIntent, piFlags);

        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return builder
                .setContentTitle(GuardConfig.APP_DISPLAY_NAME)
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .build();
    }

    private void startForegroundSafe(String text) {
        if (GuardConfig.DEFAULT_ALWAYS_ON_FOREGROUND) {
            try {
                startForeground(NOTIFICATION_ID, buildNotification(text));
            } catch (Throwable t) {
                Log.w(TAG, "startForeground failed", t);
            }
        }
    }

    private void updateNotification(String text) {
        if (!GuardConfig.DEFAULT_ALWAYS_ON_FOREGROUND) {
            return;
        }
        try {
            NotificationManager manager =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.notify(NOTIFICATION_ID, buildNotification(text));
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        scheduleRestart(getApplicationContext(), 2000L);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        running = false;
        if (handler != null) {
            handler.removeCallbacks(sweepRunnable);
        }
        if (GuardConfig.isGuardEnabled(this)) {
            scheduleRestart(getApplicationContext(), 3000L);
        }
        super.onDestroy();
    }

    public static void scheduleRestart(Context ctx, long delayMs) {
        try {
            Intent restart = new Intent(ctx, ProcessGuardService.class);
            restart.setAction(ACTION_BOOT_START);
            int flags = PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getService(ctx, 42, restart, flags);
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + delayMs, pi);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
