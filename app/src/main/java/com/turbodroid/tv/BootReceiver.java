package com.turbodroid.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "TurboDroidBoot";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        Log.i(TAG, "Received boot action: " + action);

        if (!GuardConfig.DEFAULT_AUTO_START_ON_BOOT) {
            return;
        }

        boolean isBootEvent =
                Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || "com.htc.intent.action.QUICKBOOT_POWERON".equals(action)
                || Intent.ACTION_REBOOT.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);

        if (!isBootEvent) {
            return;
        }

        Intent serviceIntent = new Intent(context, ProcessGuardService.class);
        serviceIntent.setAction(ProcessGuardService.ACTION_BOOT_START);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Could not start guard service on boot", t);
        }

        if (GuardConfig.shouldLaunchUiOnBoot(context)
                && !Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            try {
                Intent uiIntent = new Intent(context, MainActivity.class);
                uiIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(uiIntent);
            } catch (Throwable t) {
                Log.w(TAG, "Activity launch blocked by OS background restriction", t);
            }
        }
    }
}
