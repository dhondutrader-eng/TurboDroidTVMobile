package com.turbodroid.tv;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView txtLimitValue;
    private TextView txtStatus;
    private TextView txtRamInfo;
    private TextView txtLastSweep;
    private TextView txtPermissions;
    private EditText editCustomLimit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (GuardConfig.DEFAULT_KEEP_SCREEN_AWAKE_TV) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        setContentView(R.layout.activity_main);

        txtLimitValue = findViewById(R.id.txt_limit_value);
        txtStatus = findViewById(R.id.txt_status);
        txtRamInfo = findViewById(R.id.txt_ram_info);
        txtLastSweep = findViewById(R.id.txt_last_sweep);
        txtPermissions = findViewById(R.id.txt_permissions);
        editCustomLimit = findViewById(R.id.edit_custom_limit);

        Button btnMinus = findViewById(R.id.btn_minus);
        Button btnPlus = findViewById(R.id.btn_plus);
        Button btnApply = findViewById(R.id.btn_apply_limit);
        Button btnSweepNow = findViewById(R.id.btn_sweep_now);
        Button btnAppManager = findViewById(R.id.btn_app_manager);
        Button btnWhitelist = findViewById(R.id.btn_whitelist);
        Button btnUsagePerm = findViewById(R.id.btn_usage_perm);
        Button btnBatteryPerm = findViewById(R.id.btn_battery_perm);
        Button btnHomePicker = findViewById(R.id.btn_home_picker);
        Button btnToggleGuard = findViewById(R.id.btn_toggle_guard);

        btnMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateLimit(Math.max(0, GuardConfig.getMaxProcesses(MainActivity.this) - 1));
            }
        });

        btnPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateLimit(GuardConfig.getMaxProcesses(MainActivity.this) + 1);
            }
        });

        btnApply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String raw = editCustomLimit.getText().toString().trim();
                try {
                    updateLimit(Math.max(0, Integer.parseInt(raw)));
                } catch (NumberFormatException e) {
                    Toast.makeText(MainActivity.this, "Enter a valid number (0 or higher)", Toast.LENGTH_SHORT).show();
                }
            }
        });

        btnSweepNow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendServiceAction(ProcessGuardService.ACTION_SWEEP_NOW);
                txtLastSweep.setText("Sweeping background apps now...");
                txtLastSweep.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        refreshStats();
                    }
                }, 1200L);
            }
        });

        btnAppManager.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AppManagerActivity.class));
            }
        });

        btnWhitelist.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, WhitelistActivity.class));
            }
        });

        btnUsagePerm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "Usage access screen not available on this TV ROM", Toast.LENGTH_LONG).show();
                }
            }
        });

        btnBatteryPerm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestIgnoreBatteryOptimizations();
            }
        });

        btnHomePicker.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                } catch (Throwable t) {
                    Intent home = new Intent(Intent.ACTION_MAIN);
                    home.addCategory(Intent.CATEGORY_HOME);
                    startActivity(home);
                }
            }
        });

        btnToggleGuard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !GuardConfig.isGuardEnabled(MainActivity.this);
                GuardConfig.setGuardEnabled(MainActivity.this, next);
                if (next) {
                    sendServiceAction(ProcessGuardService.ACTION_BOOT_START);
                } else {
                    sendServiceAction(ProcessGuardService.ACTION_STOP);
                }
                refreshStats();
            }
        });

        if (GuardConfig.isGuardEnabled(this)) {
            sendServiceAction(ProcessGuardService.ACTION_BOOT_START);
        }

        btnSweepNow.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStats();
    }

    private void updateLimit(int newLimit) {
        GuardConfig.setMaxProcesses(this, newLimit);
        editCustomLimit.setText(String.valueOf(newLimit));
        sendServiceAction(ProcessGuardService.ACTION_APPLY_LIMIT);
        Toast.makeText(this, "Background limit set to " + newLimit, Toast.LENGTH_SHORT).show();
        refreshStats();
    }

    private void sendServiceAction(String action) {
        Intent intent = new Intent(this, ProcessGuardService.class);
        intent.setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ProcessGuardService.ACTION_STOP.equals(action)) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
        } catch (Throwable ignored) {}
    }

    private void requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                    return;
                }
            } catch (Throwable ignored) {}
        }
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Throwable t) {
            Toast.makeText(this, "Battery settings not available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshStats() {
        int limit = GuardConfig.getMaxProcesses(this);
        boolean enabled = GuardConfig.isGuardEnabled(this);
        txtLimitValue.setText(String.valueOf(limit));
        editCustomLimit.setText(String.valueOf(limit));

        txtStatus.setText(enabled
                ? "Guard Active · Strategy: " + GuardConfig.getStrategy(this).toUpperCase()
                + " · Sweep every " + GuardConfig.getSweepSeconds(this) + "s"
                : "Guard Paused");

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long availMb = mi.availMem / (1024L * 1024L);
            long totalMb = mi.totalMem / (1024L * 1024L);
            txtRamInfo.setText("Free RAM: " + availMb + " MB / " + totalMb + " MB"
                    + " · Total Killed: " + GuardConfig.getTotalKilled(this));
        }

        txtLastSweep.setText(GuardConfig.getLastSummary(this));

        boolean usageOk = ProcessManagerHelper.hasUsageStatsPermission(this);
        boolean adbOk = ProcessManagerHelper.hasWriteSecureSettings(this);
        boolean ownerOk = TurboDeviceAdminReceiver.isDeviceOwner(this);
        txtPermissions.setText(
                "Usage: " + (usageOk ? "OK" : "Off")
                + "  ·  OS Cap (ADB): " + (adbOk ? "OK" : "Optional")
                + "  ·  Device Owner: " + (ownerOk ? "ACTIVE" : "Off")
        );
    }
}
