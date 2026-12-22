package com.turbodroid.tv;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class TurboDeviceAdminReceiver extends DeviceAdminReceiver {

    public static ComponentName getAdminComponent(Context context) {
        return new ComponentName(context.getApplicationContext(), TurboDeviceAdminReceiver.class);
    }

    public static boolean isDeviceOwner(Context context) {
        try {
            DevicePolicyManager dpm =
                    (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean setPackageHidden(Context context, String targetPkg, boolean hidden) {
        try {
            DevicePolicyManager dpm =
                    (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
                return false;
            }
            return dpm.setApplicationHidden(getAdminComponent(context), targetPkg, hidden);
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void onEnabled(Context context, Intent intent) {
        super.onEnabled(context, intent);
        Toast.makeText(context, "TurboDroid Admin enabled", Toast.LENGTH_SHORT).show();
    }
}
