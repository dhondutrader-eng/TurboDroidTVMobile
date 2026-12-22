package com.turbodroid.tv;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;

public class GuardAccessibilityService extends AccessibilityService {

    private long lastEnsureMs = 0L;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        ensureGuardServiceRunning();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        long now = System.currentTimeMillis();
        if (now - lastEnsureMs > 30000L) {
            lastEnsureMs = now;
            ensureGuardServiceRunning();
        }
    }

    @Override
    public void onInterrupt() {}

    private void ensureGuardServiceRunning() {
        if (!GuardConfig.isGuardEnabled(this)) {
            return;
        }
        try {
            Intent serviceIntent = new Intent(this, ProcessGuardService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Throwable ignored) {}
    }
}
