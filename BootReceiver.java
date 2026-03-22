package com.focuslock.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * BootReceiver – Restores focus session after device reboot.
 * If a session was active when the device was rebooted, we restart
 * the foreground service and launch the lock screen.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent.getAction();
        if (!android.content.Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) return;

        TimerManager tm = TimerManager.get(ctx);
        if (!tm.isFocusActive()) return;

        // Restart foreground service
        Intent svc = new Intent(ctx, FocusForegroundService.class);
        svc.setAction(FocusForegroundService.ACTION_START);
        ctx.startForegroundService(svc);

        // Launch lock screen
        Intent lock = new Intent(ctx, FocusLockActivity.class);
        lock.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        ctx.startActivity(lock);
    }
}
