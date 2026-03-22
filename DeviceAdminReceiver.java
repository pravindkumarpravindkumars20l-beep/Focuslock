package com.focuslock.app;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * DeviceAdminReceiver
 * Once the user grants Device Administrator rights, the app cannot be
 * uninstalled without first revoking those rights.
 * During an active focus session, our FocusAccessibilityService detects
 * the "Revoke Admin" UI and navigates away, effectively blocking removal.
 */
public class DeviceAdminReceiver extends android.app.admin.DeviceAdminReceiver {

    @Override
    public void onEnabled(Context ctx, Intent intent) {
        Toast.makeText(ctx, "FocusLock: Device Admin Enabled ✓", Toast.LENGTH_SHORT).show();
    }

    @Override
    public CharSequence onDisableRequested(Context ctx, Intent intent) {
        TimerManager tm = TimerManager.get(ctx);
        if (tm.isFocusActive()) {
            return "⚠ Focus session is ACTIVE. You cannot remove admin rights until the timer ends.";
        }
        return "Remove FocusLock admin rights?";
    }

    @Override
    public void onDisabled(Context ctx, Intent intent) {
        Toast.makeText(ctx, "FocusLock: Admin rights removed.", Toast.LENGTH_SHORT).show();
    }
}
