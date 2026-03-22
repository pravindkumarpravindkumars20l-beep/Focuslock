package com.focuslock.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * FocusAccessibilityService
 *
 * Monitors every foreground window change. If focus mode is active and
 * the app that comes to the foreground is NOT in the whitelist, we
 * immediately launch FocusLockActivity on top of it.
 *
 * Also intercepts the uninstall flow and Settings pages to prevent
 * tampering during an active session.
 */
public class FocusAccessibilityService extends AccessibilityService {

    private static final long RELAUNCH_DEBOUNCE_MS = 400;

    // System packages that must always be allowed (phone calls, etc.)
    private static final Set<String> ALWAYS_ALLOW = new HashSet<>(Arrays.asList(
            "com.android.phone",
            "com.android.server.telecom",
            "com.focuslock.app"   // our own package is always allowed
    ));

    // Packages that are used in the uninstall / Device Admin revoke flow
    private static final Set<String> BLOCK_SETTINGS_PACKAGES = new HashSet<>(Arrays.asList(
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.samsung.android.packageinstaller"
    ));

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String lastBlockedPkg = "";
    private long lastBlockTime = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;

        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();

        TimerManager tm = TimerManager.get(getApplicationContext());
        if (!tm.isFocusActive()) return;

        // Always allow our own app
        if (ALWAYS_ALLOW.contains(pkg)) return;

        Set<String> allowed = tm.getAllowedApps();

        // Block settings / uninstaller during focus session
        if (BLOCK_SETTINGS_PACKAGES.contains(pkg)) {
            redirectToLockScreen();
            return;
        }

        // If this package is not in the whitelist → redirect
        if (!allowed.contains(pkg)) {
            redirectToLockScreen();
        }
    }

    private void redirectToLockScreen() {
        long now = System.currentTimeMillis();
        // Debounce – don't spam launches
        if (now - lastBlockTime < RELAUNCH_DEBOUNCE_MS) return;
        lastBlockTime = now;

        handler.post(() -> {
            Intent i = new Intent(FocusAccessibilityService.this, FocusLockActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        });
    }

    @Override
    public void onInterrupt() { /* required */ }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
    }
}
