package com.focuslock.app;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    // ── Permissions request codes ──
    private static final int RC_DEVICE_ADMIN = 101;

    // ── State ──
    private Set<String> allowedApps = new HashSet<>();
    private TimerManager tm;

    // ── Fixed mode pickers ──
    private NumberPicker npYears, npMonths, npDays, npHours, npMinutes;
    private TextView tvEndPreview;

    // ── Recurring mode pickers ──
    private NumberPicker npRStartH, npRStartM, npREndH, npREndM;
    private NumberPicker npRYears, npRMonths, npRDays;
    private TextView tvRecurrPreview;

    // ── Common ──
    private TextInputEditText etPassword;
    private MaterialButton btnActivate;
    private ChipGroup cgAllowedApps;
    private TextView tvAppCount;
    private TabLayout tabLayout;
    private View layoutFixed, layoutRecurring;
    private View rootView;

    // ── App picker launcher ──
    private ActivityResultLauncher<Intent> appPickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tm = TimerManager.get(this);

        // If focus is already active, go straight to lock screen
        if (tm.isFocusActive()) {
            goToLockScreen();
            return;
        }

        bindViews();
        setupTabs();
        setupNumberPickers();
        setupAppPicker();
        setupActivateButton();
        requestRequiredPermissions();
    }

    // ══════════════════════════════════════════════
    //  VIEW BINDING
    // ══════════════════════════════════════════════

    private void bindViews() {
        rootView        = findViewById(R.id.root_main);
        tabLayout       = findViewById(R.id.tab_mode);
        layoutFixed     = findViewById(R.id.layout_fixed);
        layoutRecurring = findViewById(R.id.layout_recurring);

        npYears   = findViewById(R.id.np_years);
        npMonths  = findViewById(R.id.np_months);
        npDays    = findViewById(R.id.np_days);
        npHours   = findViewById(R.id.np_hours);
        npMinutes = findViewById(R.id.np_minutes);
        tvEndPreview = findViewById(R.id.tv_end_preview);

        npRStartH = findViewById(R.id.np_r_start_h);
        npRStartM = findViewById(R.id.np_r_start_m);
        npREndH   = findViewById(R.id.np_r_end_h);
        npREndM   = findViewById(R.id.np_r_end_m);
        npRYears  = findViewById(R.id.np_r_years);
        npRMonths = findViewById(R.id.np_r_months);
        npRDays   = findViewById(R.id.np_r_days);
        tvRecurrPreview = findViewById(R.id.tv_recurr_preview);

        etPassword  = findViewById(R.id.et_password);
        btnActivate = findViewById(R.id.btn_activate);
        cgAllowedApps = findViewById(R.id.cg_allowed_apps);
        tvAppCount    = findViewById(R.id.tv_app_count);
    }

    // ══════════════════════════════════════════════
    //  TABS
    // ══════════════════════════════════════════════

    private void setupTabs() {
        tabLayout.addTab(tabLayout.newTab().setText("⏱ Fixed Duration"));
        tabLayout.addTab(tabLayout.newTab().setText("🔁 Recurring Schedule"));

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean isFixed = tab.getPosition() == 0;
                layoutFixed.setVisibility(isFixed ? View.VISIBLE : View.GONE);
                layoutRecurring.setVisibility(isFixed ? View.GONE : View.VISIBLE);
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    // ══════════════════════════════════════════════
    //  NUMBER PICKERS
    // ══════════════════════════════════════════════

    private void setupNumberPickers() {
        // Fixed mode
        setupPicker(npYears,   0, 10, 0);
        setupPicker(npMonths,  0, 11, 0);
        setupPicker(npDays,    0, 30, 0);
        setupPicker(npHours,   0, 23, 0);
        setupPicker(npMinutes, 0, 59, 25); // default 25 min

        NumberPicker.OnValueChangeListener fixedListener = (p, o, n) -> updateFixedPreview();
        npYears.setOnValueChangedListener(fixedListener);
        npMonths.setOnValueChangedListener(fixedListener);
        npDays.setOnValueChangedListener(fixedListener);
        npHours.setOnValueChangedListener(fixedListener);
        npMinutes.setOnValueChangedListener(fixedListener);
        updateFixedPreview();

        // Recurring – hours
        setupPicker(npRStartH, 0, 23, 6);
        setupPicker(npRStartM, 0, 59, 0);
        setupPicker(npREndH,   0, 23, 18);
        setupPicker(npREndM,   0, 59, 0);

        // Recurring – until
        setupPicker(npRYears,  0, 5, 0);
        setupPicker(npRMonths, 0, 11, 6);
        setupPicker(npRDays,   0, 30, 0);

        String[] hh = new String[24];
        String[] mm = new String[60];
        for (int i = 0; i < 24; i++) hh[i] = String.format(Locale.getDefault(), "%02d", i);
        for (int i = 0; i < 60; i++) mm[i] = String.format(Locale.getDefault(), "%02d", i);
        npRStartH.setDisplayedValues(hh); npREndH.setDisplayedValues(hh);
        npRStartM.setDisplayedValues(mm); npREndM.setDisplayedValues(mm);

        NumberPicker.OnValueChangeListener rListener = (p, o, n) -> updateRecurrPreview();
        npRStartH.setOnValueChangedListener(rListener);
        npRStartM.setOnValueChangedListener(rListener);
        npREndH.setOnValueChangedListener(rListener);
        npREndM.setOnValueChangedListener(rListener);
        npRYears.setOnValueChangedListener(rListener);
        npRMonths.setOnValueChangedListener(rListener);
        npRDays.setOnValueChangedListener(rListener);
        updateRecurrPreview();
    }

    private void setupPicker(NumberPicker p, int min, int max, int val) {
        p.setMinValue(min);
        p.setMaxValue(max);
        p.setValue(val);
        p.setWrapSelectorWheel(true);
    }

    private void updateFixedPreview() {
        long ms = getFixedDurationMs();
        if (ms <= 0) { tvEndPreview.setText("Select a duration"); return; }
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(System.currentTimeMillis() + ms);
        String fmt = new SimpleDateFormat("EEE, dd MMM yyyy  HH:mm", Locale.getDefault())
                             .format(end.getTime());
        tvEndPreview.setText("Ends: " + fmt + "\n(" + TimerManager.formatHuman(ms) + ")");
    }

    private void updateRecurrPreview() {
        int sH = npRStartH.getValue(), sM = npRStartM.getValue();
        int eH = npREndH.getValue(),   eM = npREndM.getValue();
        long until = getRecurrUntilMs();
        String untilStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                                  .format(new java.util.Date(until));
        tvRecurrPreview.setText(String.format(Locale.getDefault(),
                "Daily %02d:%02d → %02d:%02d\nUntil: %s", sH, sM, eH, eM, untilStr));
    }

    private long getFixedDurationMs() {
        long y = npYears.getValue();
        long mo = npMonths.getValue();
        long d  = npDays.getValue();
        long h  = npHours.getValue();
        long m  = npMinutes.getValue();
        return (y * 365 + mo * 30 + d) * 86400000L + h * 3600000L + m * 60000L;
    }

    private long getRecurrUntilMs() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.YEAR,  npRYears.getValue());
        c.add(Calendar.MONTH, npRMonths.getValue());
        c.add(Calendar.DAY_OF_MONTH, npRDays.getValue());
        return c.getTimeInMillis();
    }

    // ══════════════════════════════════════════════
    //  APP PICKER
    // ══════════════════════════════════════════════

    private void setupAppPicker() {
        appPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        ArrayList<String> picked = result.getData()
                                .getStringArrayListExtra(AppPickerActivity.RESULT_ALLOWED_APPS);
                        if (picked != null) {
                            allowedApps = new HashSet<>(picked);
                            refreshAppChips();
                        }
                    }
                });

        MaterialButton btnPick = findViewById(R.id.btn_pick_apps);
        btnPick.setOnClickListener(v ->
                appPickerLauncher.launch(new Intent(this, AppPickerActivity.class)));
    }

    private void refreshAppChips() {
        cgAllowedApps.removeAllViews();
        PackageManager pm = getPackageManager();
        for (String pkg : allowedApps) {
            Chip chip = new Chip(this);
            try {
                String name = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
                chip.setText(name);
                chip.setChipIcon(pm.getApplicationIcon(pkg));
            } catch (PackageManager.NameNotFoundException e) {
                chip.setText(pkg);
            }
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v -> {
                allowedApps.remove(pkg);
                refreshAppChips();
            });
            cgAllowedApps.addView(chip);
        }
        tvAppCount.setText(allowedApps.size() + " / 5 apps selected");
    }

    // ══════════════════════════════════════════════
    //  ACTIVATE
    // ══════════════════════════════════════════════

    private void setupActivateButton() {
        btnActivate.setOnClickListener(v -> {
            if (!validateAndActivate()) return;
        });
    }

    private boolean validateAndActivate() {
        boolean isFixed = tabLayout.getSelectedTabPosition() == 0;

        // Validate duration
        if (isFixed) {
            long ms = getFixedDurationMs();
            if (ms < 60000) {
                showSnack("Please set at least 1 minute.");
                return false;
            }
        }

        // Validate apps
        if (allowedApps.isEmpty()) {
            showSnack("Select at least 1 allowed app.");
            return false;
        }

        // Check permissions before activating
        if (!isAccessibilityEnabled()) {
            showPermissionDialog("Accessibility Service",
                    "FocusLock needs Accessibility Service to block other apps during focus. " +
                    "Please enable 'FocusLock' in Accessibility settings.",
                    () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
            return false;
        }

        // Show final confirmation
        String pass = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";
        String summary = buildSummary(isFixed, pass);
        new AlertDialog.Builder(this, R.style.DialogTheme)
                .setTitle("🔒 Activate Focus Mode?")
                .setMessage(summary)
                .setPositiveButton("LOCK IT IN", (d, w) -> doActivate(isFixed, pass))
                .setNegativeButton("CANCEL", null)
                .show();
        return true;
    }

    private String buildSummary(boolean isFixed, String pass) {
        StringBuilder sb = new StringBuilder();
        if (isFixed) {
            long ms = getFixedDurationMs();
            Calendar end = Calendar.getInstance();
            end.setTimeInMillis(System.currentTimeMillis() + ms);
            sb.append("Mode: Fixed Duration\n")
              .append("Duration: ").append(TimerManager.formatHuman(ms)).append("\n")
              .append("Ends: ").append(
                      new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                                .format(end.getTime())).append("\n\n");
        } else {
            int sH = npRStartH.getValue(), sM = npRStartM.getValue();
            int eH = npREndH.getValue(),   eM = npREndM.getValue();
            long until = getRecurrUntilMs();
            sb.append("Mode: Recurring Schedule\n")
              .append(String.format("Daily: %02d:%02d → %02d:%02d\n", sH, sM, eH, eM))
              .append("Until: ").append(
                      new SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                                .format(new java.util.Date(until))).append("\n\n");
        }
        sb.append("Allowed Apps: ").append(allowedApps.size()).append("\n");
        sb.append("Emergency Exit: ")
          .append(TextUtils.isEmpty(pass) ? "Long press 10s only" : "Password set ✓").append("\n\n");
        sb.append("⚠ Once activated, you CANNOT cancel until the timer ends.");
        return sb.toString();
    }

    private void doActivate(boolean isFixed, String pass) {
        if (isFixed) {
            long end = System.currentTimeMillis() + getFixedDurationMs();
            tm.activateFixed(end, allowedApps, pass);
        } else {
            tm.activateRecurring(
                    npRStartH.getValue(), npRStartM.getValue(),
                    npREndH.getValue(),   npREndM.getValue(),
                    getRecurrUntilMs(), allowedApps, pass);
        }

        // Start foreground service
        Intent svc = new Intent(this, FocusForegroundService.class);
        svc.setAction(FocusForegroundService.ACTION_START);
        startForegroundService(svc);

        goToLockScreen();
    }

    // ══════════════════════════════════════════════
    //  PERMISSIONS
    // ══════════════════════════════════════════════

    private void requestRequiredPermissions() {
        // Device Admin
        if (!isDeviceAdminEnabled()) {
            ComponentName admin = new ComponentName(this, DeviceAdminReceiver.class);
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Required to prevent app uninstall during focus sessions.");
            startActivityForResult(intent, RC_DEVICE_ADMIN);
        }

        // Battery optimisation
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        }
    }

    private boolean isDeviceAdminEnabled() {
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, DeviceAdminReceiver.class);
        return dpm != null && dpm.isAdminActive(admin);
    }

    private boolean isAccessibilityEnabled() {
        try {
            int accessEnabled = Settings.Secure.getInt(getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED);
            if (accessEnabled != 1) return false;
            String services = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return services != null && services.contains(getPackageName());
        } catch (Exception e) { return false; }
    }

    private void showPermissionDialog(String title, String msg, Runnable action) {
        new AlertDialog.Builder(this, R.style.DialogTheme)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("OPEN SETTINGS", (d, w) -> action.run())
                .setNegativeButton("LATER", null)
                .show();
    }

    // ══════════════════════════════════════════════
    //  HELPERS
    // ══════════════════════════════════════════════

    private void goToLockScreen() {
        Intent i = new Intent(this, FocusLockActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    private void showSnack(String msg) {
        Snackbar.make(rootView, msg, Snackbar.LENGTH_LONG).show();
    }
}
