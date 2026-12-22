# TurboDroid(TV Mobile)

- **Package:** `com.turbodroid.tv`
- **Minimum Android:** Android 5.0 (API 21) — compatible with old TVs & old phones
- **Target Android:** Android 14 (API 34)
- **Default Background Process Limit:** 3
- **Kill Strategy:** RAM
- **Sweep Interval:** 15s
- **Home Launcher Role:** Enabled (can start FIRST on boot)
- **Built-in Features:** Auto-start process limiter, full installed app scanner, TV & Mobile bloatware detector, silent Device Owner freeze/hide, Root silent uninstall, and ADB removal command copy.

## One-Time ADB Setup (Maximum Non-Root Power)

```bash
adb install -r app-debug.apk
adb shell pm grant com.turbodroid.tv android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.turbodroid.tv GET_USAGE_STATS allow
adb shell appops set com.turbodroid.tv SYSTEM_ALERT_WINDOW allow
adb shell appops set com.turbodroid.tv RUN_IN_BACKGROUND allow
adb shell dumpsys deviceidle whitelist +com.turbodroid.tv
adb shell settings put global activity_manager_constants max_cached_processes=3
adb shell cmd package set-home-activity com.turbodroid.tv/com.turbodroid.tv.MainActivity
```

## Optional: Enable Device Owner Mode (Silent Bloatware Freeze/Hide, No Root)

Run ONLY on a device/TV with accounts temporarily removed:
```bash
adb shell dpm set-device-owner com.turbodroid.tv/.TurboDeviceAdminReceiver
```
