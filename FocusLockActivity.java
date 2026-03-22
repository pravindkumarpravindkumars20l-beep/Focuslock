package com.focuslock.app;

import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.AnimationUtils;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import java.text.SimpleDateFormat;
import java.util.*;

public class FocusLockActivity extends AppCompatActivity {

    public static final String ACTION_SESSION_DONE = "com.focuslock.SESSION_DONE";
    private static final long LONG_PRESS_MS = 10_000L;

    private static final String[] MESSAGES = {
        "LOCK IN. LEVEL UP.",
        "DEEP WORK = DEEP WIN.",
        "NO SHORTCUTS. NO DISTRACTIONS.",
        "YOUR FUTURE SELF IS WATCHING.",
        "DISTRACTION IS THE ENEMY.",
        "ONE HOUR. ALL IN.",
        "THE GRIND DOESN'T PAUSE.",
        "STAY THE COURSE.",
        "FOCUS IS A SUPERPOWER.",
        "DO THE WORK. ALWAYS."
    };

    private TimerManager tm;
    private TextView tvTimer, tvMotivation, tvMode, tvClock, tvAllowedLabel;
    private CircularProgressIndicator progressRing;
    private LinearLayout llAllowedApps;
    private MaterialButton btnEmergency;
    private View pressBarView;

    // Long-press state
    private Handler pressHandler = new Handler(Looper.getMainLooper());
    private Runnable pressRunnable;
    private long pressStartMs = -1;
    private boolean isPressing = false;

    // Tick handler
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private Runnable uiTickRunnable;
    private int msgIndex = 0;

    // Broadcast receiver for service ticks and session end
    private final BroadcastReceiver tickReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            if (ACTION_SESSION_DONE.equals(intent.getAction())) {
                onSessionComplete();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Full screen flags
        getWindow().addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD |
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        );

        setContentView(R.layout.activity_focus_lock);

        tm = TimerManager.get(this);

        // If session is not active, go back to setup
        if (!tm.isFocusActive()) {
            goToSetup();
            return;
        }

        bindViews();
        loadAllowedApps();
        startUITimer();
        startMotivationalCycle();
        registerReceiver(tickReceiver, new IntentFilter(ACTION_SESSION_DONE));

        // Ensure foreground service is running
        Intent svc = new Intent(this, FocusForegroundService.class);
        svc.setAction(FocusForegroundService.ACTION_START);
        startForegroundService(svc);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!tm.isFocusActive()) {
            onSessionComplete();
        }
    }

    // ═══════════════════════════════════════════
    //  VIEW BINDING
    // ═══════════════════════════════════════════

    private void bindViews() {
        tvTimer       = findViewById(R.id.tv_timer);
        tvMotivation  = findViewById(R.id.tv_motivation);
        tvMode        = findViewById(R.id.tv_mode_label);
        tvClock       = findViewById(R.id.tv_clock);
        tvAllowedLabel = findViewById(R.id.tv_allowed_label);
        progressRing  = findViewById(R.id.progress_ring);
        llAllowedApps = findViewById(R.id.ll_allowed_apps);
        btnEmergency  = findViewById(R.id.btn_emergency);
        pressBarView  = findViewById(R.id.view_press_bar);

        // Mode label
        if (TimerManager.MODE_RECURRING.equals(tm.getMode())) {
            int sH = tm.getRecurrStartHour(), sM = tm.getRecurrStartMin();
            int eH = tm.getRecurrEndHour(),   eM = tm.getRecurrEndMin();
            tvMode.setText(String.format(Locale.getDefault(),
                    "🔁 RECURRING  %02d:%02d → %02d:%02d", sH, sM, eH, eM));
        } else {
            tvMode.setText("⏱ FIXED DURATION SESSION");
        }

        setupEmergencyButton();
        startClockUpdate();
    }

    // ═══════════════════════════════════════════
    //  ALLOWED APPS
    // ═══════════════════════════════════════════

    private void loadAllowedApps() {
        PackageManager pm = getPackageManager();
        Set<String> apps = tm.getAllowedApps();
        llAllowedApps.removeAllViews();

        for (String pkg : apps) {
            View item = LayoutInflater.from(this).inflate(R.layout.item_allowed_app_lock, llAllowedApps, false);
            ImageView icon = item.findViewById(R.id.iv_app_icon_lock);
            TextView name  = item.findViewById(R.id.tv_app_name_lock);
            try {
                icon.setImageDrawable(pm.getApplicationIcon(pkg));
                name.setText(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
            } catch (PackageManager.NameNotFoundException e) {
                name.setText(pkg);
            }
            item.setOnClickListener(v -> {
                Intent launch = pm.getLaunchIntentForPackage(pkg);
                if (launch != null) startActivity(launch);
            });
            llAllowedApps.addView(item);
        }
    }

    // ═══════════════════════════════════════════
    //  TIMER UI
    // ═══════════════════════════════════════════

    private void startUITimer() {
        long totalMs = TimerManager.MODE_FIXED.equals(tm.getMode())
                ? tm.getTotalDuration()
                : 12 * 3600_000L; // 12h default for recurring

        progressRing.setMax(1000);

        uiTickRunnable = new Runnable() {
            @Override
            public void run() {
                long remaining = tm.getRemainingMs();
                tvTimer.setText(TimerManager.formatTime(remaining));

                // Ring progress
                long total = TimerManager.MODE_FIXED.equals(tm.getMode())
                        ? tm.getTotalDuration()
                        : totalMs;
                int progress = (int) (1000 - (remaining * 1000L / Math.max(total, 1L)));
                progressRing.setProgress(Math.min(progress, 1000), true);

                if (remaining <= 0) {
                    onSessionComplete();
                    return;
                }
                uiHandler.postDelayed(this, 500);
            }
        };
        uiHandler.post(uiTickRunnable);
    }

    private void startClockUpdate() {
        Handler h = new Handler(Looper.getMainLooper());
        Runnable r = new Runnable() {
            @Override
            public void run() {
                tvClock.setText(new SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                                        .format(new Date()));
                h.postDelayed(this, 1000);
            }
        };
        h.post(r);
    }

    private void startMotivationalCycle() {
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                msgIndex = (msgIndex + 1) % MESSAGES.length;
                tvMotivation.startAnimation(AnimationUtils.loadAnimation(
                        FocusLockActivity.this, android.R.anim.fade_in));
                tvMotivation.setText(MESSAGES[msgIndex]);
                uiHandler.postDelayed(this, 10_000);
            }
        }, 10_000);
    }

    // ═══════════════════════════════════════════
    //  EMERGENCY EXIT
    // ═══════════════════════════════════════════

    private void setupEmergencyButton() {
        btnEmergency.setOnClickListener(v -> {
            // If password is set, show password dialog on click
            String pass = tm.getEmergencyPass();
            if (!TextUtils.isEmpty(pass)) {
                showPasswordDialog();
            }
            // else: only long press allowed (no action on short click)
        });

        btnEmergency.setOnLongClickListener(v -> {
            // Start long-press timer
            isPressing = true;
            pressStartMs = System.currentTimeMillis();
            animatePressBar();
            return true;
        });

        btnEmergency.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP ||
                event.getAction() == MotionEvent.ACTION_CANCEL) {
                if (isPressing) {
                    isPressing = false;
                    pressHandler.removeCallbacks(pressRunnable != null ? pressRunnable : () -> {});
                    resetPressBar();
                }
            }
            return false;
        });
    }

    private void animatePressBar() {
        pressRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isPressing) { resetPressBar(); return; }
                long elapsed = System.currentTimeMillis() - pressStartMs;
                float pct = Math.min(elapsed / (float) LONG_PRESS_MS, 1f);
                pressBarView.setScaleX(pct);
                pressBarView.setPivotX(0);

                if (elapsed >= LONG_PRESS_MS) {
                    resetPressBar();
                    doEmergencyExit("LONG PRESS");
                } else {
                    pressHandler.postDelayed(this, 50);
                }
            }
        };
        pressHandler.post(pressRunnable);
    }

    private void resetPressBar() {
        isPressing = false;
        pressBarView.setScaleX(0f);
    }

    private void showPasswordDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_password, null);
        EditText etPass = dialogView.findViewById(R.id.et_pass_dialog);
        TextView tvErr  = dialogView.findViewById(R.id.tv_pass_error);

        AlertDialog dlg = new AlertDialog.Builder(this, R.style.DialogTheme)
                .setTitle("Emergency Exit")
                .setView(dialogView)
                .setPositiveButton("CONFIRM", null)
                .setNegativeButton("CANCEL", null)
                .create();

        dlg.setOnShowListener(d -> {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String input = etPass.getText() != null ? etPass.getText().toString() : "";
                if (input.equals(tm.getEmergencyPass())) {
                    dlg.dismiss();
                    doEmergencyExit("PASSWORD");
                } else {
                    tvErr.setVisibility(View.VISIBLE);
                    etPass.setText("");
                    Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                    if (vib != null) vib.vibrate(
                            VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            });
        });
        dlg.show();
    }

    private void doEmergencyExit(String method) {
        tm.deactivate();
        stopService(new Intent(this, FocusForegroundService.class));
        goToSetup();
    }

    // ═══════════════════════════════════════════
    //  SESSION COMPLETE
    // ═══════════════════════════════════════════

    private void onSessionComplete() {
        tm.deactivate();
        stopService(new Intent(this, FocusForegroundService.class));

        // Stop UI
        uiHandler.removeCallbacks(uiTickRunnable);

        // Show success screen
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        i.putExtra("session_complete", true);
        startActivity(i);
        finish();
    }

    // ═══════════════════════════════════════════
    //  BLOCK BACK / RECENTS
    // ═══════════════════════════════════════════

    @Override
    public void onBackPressed() {
        // Block back button during focus
        Toast.makeText(this, "🔒 Focus mode active. Stay focused!", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // If we're pausing due to another app trying to open, re-launch ourselves
        if (tm.isFocusActive()) {
            uiHandler.postDelayed(() -> {
                Intent i = new Intent(this, FocusLockActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                startActivity(i);
            }, 200);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        uiHandler.removeCallbacksAndMessages(null);
        pressHandler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(tickReceiver); } catch (Exception ignored) {}
    }

    private void goToSetup() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
