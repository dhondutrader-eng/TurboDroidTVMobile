package com.turbodroid.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class AppManagerActivity extends Activity {

    private static final int FILTER_BLOAT = 0;
    private static final int FILTER_USER = 1;
    private static final int FILTER_SYSTEM = 2;
    private static final int FILTER_ALL = 3;

    private static class AppEntry {
        String label;
        String packageName;
        boolean isSystem;
        boolean isBloat;
        boolean isCore;
        boolean isEnabled;
        long sizeMb;
    }

    private int currentFilter = FILTER_BLOAT;
    private final List<AppEntry> allApps = new ArrayList<AppEntry>();
    private final List<AppEntry> shownApps = new ArrayList<AppEntry>();
    private ListView listView;
    private TextView txtSummary;
    private boolean hasDeviceOwner;
    private boolean hasRoot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_manager);

        listView = findViewById(R.id.list_apps);
        txtSummary = findViewById(R.id.txt_app_manager_summary);

        Button btnBloat = findViewById(R.id.btn_filter_bloat);
        Button btnUser = findViewById(R.id.btn_filter_user);
        Button btnSys = findViewById(R.id.btn_filter_system);
        Button btnAll = findViewById(R.id.btn_filter_all);

        btnBloat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentFilter = FILTER_BLOAT;
                applyFilter();
            }
        });
        btnUser.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentFilter = FILTER_USER;
                applyFilter();
            }
        });
        btnSys.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentFilter = FILTER_SYSTEM;
                applyFilter();
            }
        });
        btnAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentFilter = FILTER_ALL;
                applyFilter();
            }
        });

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < shownApps.size()) {
                    showAppActions(shownApps.get(position));
                }
            }
        });

        btnBloat.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hasDeviceOwner = TurboDeviceAdminReceiver.isDeviceOwner(this);
        hasRoot = isDeviceRooted();
        loadInstalledApps();
        applyFilter();
    }

    private void loadInstalledApps() {
        allApps.clear();
        PackageManager pm = getPackageManager();
        int flags = PackageManager.GET_META_DATA;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            flags |= PackageManager.MATCH_UNINSTALLED_PACKAGES;
        }
        List<ApplicationInfo> installed = pm.getInstalledApplications(flags);
        String selfPkg = getPackageName();

        for (ApplicationInfo ai : installed) {
            if (ai.packageName.equals(selfPkg)) continue;
            AppEntry e = new AppEntry();
            CharSequence lbl = pm.getApplicationLabel(ai);
            e.label = (lbl != null) ? lbl.toString() : ai.packageName;
            e.packageName = ai.packageName;
            e.isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            e.isBloat = BloatwareCatalog.isKnownBloatware(ai.packageName);
            e.isCore = BloatwareCatalog.isProtectedCore(ai.packageName);
            e.isEnabled = ai.enabled;
            try {
                File apk = new File(ai.sourceDir);
                e.sizeMb = Math.max(1L, apk.length() / (1024L * 1024L));
            } catch (Throwable t) {
                e.sizeMb = 0L;
            }
            allApps.add(e);
        }

        Collections.sort(allApps, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                if (a.isBloat != b.isBloat) return a.isBloat ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
    }

    private void applyFilter() {
        shownApps.clear();
        List<String> rows = new ArrayList<String>();
        int bloatCount = 0;

        for (AppEntry e : allApps) {
            if (e.isBloat) bloatCount++;
            boolean include = false;
            if (currentFilter == FILTER_BLOAT) include = e.isBloat;
            else if (currentFilter == FILTER_USER) include = !e.isSystem;
            else if (currentFilter == FILTER_SYSTEM) include = e.isSystem;
            else include = true;

            if (include) {
                shownApps.add(e);
                String tag = e.isCore
                        ? "[CORE - LOCKED]"
                        : e.isBloat
                                ? "[BLOATWARE]"
                                : e.isSystem ? "[SYSTEM]" : "[USER]";
                String state = e.isEnabled ? "" : " · DISABLED";
                rows.add(e.label + "  " + tag + state + "\n"
                        + e.packageName + "  (" + e.sizeMb + " MB)");
            }
        }

        String modeLabel = hasRoot
                ? "Power: ROOT (Silent Remove)"
                : hasDeviceOwner
                        ? "Power: DEVICE OWNER (Silent Freeze)"
                        : "Power: STANDARD (Prompt / ADB)";
        txtSummary.setText(modeLabel + " · Bloatware: " + bloatCount
                + " · Showing: " + shownApps.size() + " / " + allApps.size());

        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this,
                android.R.layout.simple_list_item_1,
                rows
        );
        listView.setAdapter(adapter);
    }

    private void showAppActions(final AppEntry entry) {
        if (entry.isCore) {
            new AlertDialog.Builder(this)
                    .setTitle(entry.label + " (Protected Core)")
                    .setMessage("This package is critical for Android boot, display, TV inputs, or remote controls. Removal is locked to protect your device.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        List<String> options = new ArrayList<String>();
        if (hasRoot) {
            options.add("Force Uninstall Now (Root — No Prompt)");
            options.add(entry.isEnabled ? "Disable App (Root)" : "Re-Enable App (Root)");
        }
        if (hasDeviceOwner) {
            options.add(entry.isEnabled
                    ? "Silent Freeze / Hide Now (Device Owner)"
                    : "Unhide / Restore App (Device Owner)");
        }
        options.add("Uninstall App (Android Prompt)");
        options.add("Open System App Info (Manual Disable)");
        options.add("Copy ADB Remove Command");

        final String[] items = options.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle(entry.label + "\n" + entry.packageName)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String choice = items[which];
                        if (choice.startsWith("Force Uninstall Now")) {
                            runRootCommand("pm uninstall --user 0 " + entry.packageName,
                                    "Uninstalled " + entry.label);
                        } else if (choice.startsWith("Disable App")) {
                            runRootCommand("pm disable-user --user 0 " + entry.packageName,
                                    "Disabled " + entry.label);
                        } else if (choice.startsWith("Re-Enable App")) {
                            runRootCommand("pm enable " + entry.packageName,
                                    "Re-enabled " + entry.label);
                        } else if (choice.startsWith("Silent Freeze")) {
                            boolean ok = TurboDeviceAdminReceiver.setPackageHidden(
                                    AppManagerActivity.this, entry.packageName, true);
                            Toast.makeText(AppManagerActivity.this,
                                    ok ? "Silently frozen: " + entry.label : "Could not freeze app",
                                    Toast.LENGTH_SHORT).show();
                            loadInstalledApps();
                            applyFilter();
                        } else if (choice.startsWith("Unhide")) {
                            boolean ok = TurboDeviceAdminReceiver.setPackageHidden(
                                    AppManagerActivity.this, entry.packageName, false);
                            Toast.makeText(AppManagerActivity.this,
                                    ok ? "Restored: " + entry.label : "Could not restore app",
                                    Toast.LENGTH_SHORT).show();
                            loadInstalledApps();
                            applyFilter();
                        } else if (choice.startsWith("Uninstall App")) {
                            launchStandardUninstall(entry.packageName);
                        } else if (choice.startsWith("Open System App Info")) {
                            openAppSettings(entry.packageName);
                        } else if (choice.startsWith("Copy ADB")) {
                            String cmd = "adb shell pm uninstall --user 0 " + entry.packageName;
                            ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cb != null) {
                                cb.setPrimaryClip(ClipData.newPlainText("ADB Command", cmd));
                            }
                            Toast.makeText(AppManagerActivity.this, "Copied: " + cmd, Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void launchStandardUninstall(String pkgName) {
        try {
            Intent intent = new Intent(Intent.ACTION_DELETE);
            intent.setData(Uri.parse("package:" + pkgName));
            intent.putExtra(Intent.EXTRA_RETURN_RESULT, true);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "System app cannot be uninstalled without Device Owner / Root / ADB", Toast.LENGTH_LONG).show();
        }
    }

    private void openAppSettings(String pkgName) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + pkgName));
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "App details screen unavailable on this ROM", Toast.LENGTH_SHORT).show();
        }
    }

    private void runRootCommand(final String cmd, final String successMsg) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    java.lang.Process proc = Runtime.getRuntime().exec(new String[] { "su", "-c", cmd });
                    ok = (proc.waitFor() == 0);
                } catch (Throwable ignored) {}
                final boolean result = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(AppManagerActivity.this,
                                result ? successMsg : "Root command failed (check root grant)",
                                Toast.LENGTH_SHORT).show();
                        loadInstalledApps();
                        applyFilter();
                    }
                });
            }
        }).start();
    }

    private boolean isDeviceRooted() {
        String[] paths = {
                "/system/bin/su", "/system/xbin/su", "/sbin/su",
                "/su/bin/su", "/magisk/.core/bin/su"
        };
        for (String p : paths) {
            try {
                if (new File(p).exists()) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }
}
