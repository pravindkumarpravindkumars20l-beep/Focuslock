package com.focuslock.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/**
 * TimerManager – Single source of truth for focus session state.
 * All state is persisted in SharedPreferences so it survives reboots.
 */
public class TimerManager {

    private static final String PREFS      = "focus_prefs";
    private static TimerManager sInstance;

    // ── SharedPreference Keys ──
    public static final String KEY_ACTIVE          = "is_active";
    public static final String KEY_MODE            = "timer_mode";       // "fixed" | "recurring"
    public static final String KEY_START_TIME      = "start_time";
    public static final String KEY_END_TIME        = "end_time";         // fixed mode absolute end
    public static final String KEY_TOTAL_DURATION  = "total_duration";
    public static final String KEY_RECURR_S_HOUR   = "r_start_hour";
    public static final String KEY_RECURR_S_MIN    = "r_start_min";
    public static final String KEY_RECURR_E_HOUR   = "r_end_hour";
    public static final String KEY_RECURR_E_MIN    = "r_end_min";
    public static final String KEY_RECURR_UNTIL    = "r_until";          // recurring expires at
    public static final String KEY_ALLOWED_APPS    = "allowed_apps";
    public static final String KEY_EMERGENCY_PASS  = "emergency_pass";

    public static final String MODE_FIXED     = "fixed";
    public static final String MODE_RECURRING = "recurring";

    private final SharedPreferences prefs;

    private TimerManager(Context ctx) {
        prefs = ctx.getApplicationContext()
                   .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized TimerManager get(Context ctx) {
        if (sInstance == null) sInstance = new TimerManager(ctx);
        return sInstance;
    }

    // ══════════════════════════════════════════════════
    //  STATE QUERIES
    // ══════════════════════════════════════════════════

    /** True if focus is active RIGHT NOW (handles both modes). */
    public boolean isFocusActive() {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return false;

        String mode = getMode();
        if (MODE_FIXED.equals(mode)) {
            return System.currentTimeMillis() < prefs.getLong(KEY_END_TIME, 0L);
        } else {
            // Recurring: check overall expiry AND daily window
            long until = prefs.getLong(KEY_RECURR_UNTIL, 0L);
            if (System.currentTimeMillis() > until) {
                deactivate(); // Auto-expire
                return false;
            }
            return isWithinDailyWindow();
        }
    }

    /** Returns true if current clock time is inside today's recurring window. */
    public boolean isWithinDailyWindow() {
        Calendar now = Calendar.getInstance();
        int nowM = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int sM   = prefs.getInt(KEY_RECURR_S_HOUR, 6) * 60 + prefs.getInt(KEY_RECURR_S_MIN, 0);
        int eM   = prefs.getInt(KEY_RECURR_E_HOUR, 18) * 60 + prefs.getInt(KEY_RECURR_E_MIN, 0);

        if (eM <= sM) { // crosses midnight
            return nowM >= sM || nowM < eM;
        }
        return nowM >= sM && nowM < eM;
    }

    /**
     * Milliseconds remaining in the current focus block.
     * For recurring mode: ms until end of today's window.
     */
    public long getRemainingMs() {
        if (MODE_FIXED.equals(getMode())) {
            return Math.max(0, prefs.getLong(KEY_END_TIME, 0L) - System.currentTimeMillis());
        }
        // Recurring – ms until daily window end
        Calendar now = Calendar.getInstance();
        Calendar end = Calendar.getInstance();
        end.set(Calendar.HOUR_OF_DAY, prefs.getInt(KEY_RECURR_E_HOUR, 18));
        end.set(Calendar.MINUTE,      prefs.getInt(KEY_RECURR_E_MIN, 0));
        end.set(Calendar.SECOND, 0);
        end.set(Calendar.MILLISECOND, 0);
        if (!end.after(now)) end.add(Calendar.DAY_OF_MONTH, 1);
        return Math.max(0, end.getTimeInMillis() - now.getTimeInMillis());
    }

    /** Total session duration in ms (fixed mode only). */
    public long getTotalDuration() {
        return prefs.getLong(KEY_TOTAL_DURATION, 1L);
    }

    public long getStartTime()    { return prefs.getLong(KEY_START_TIME, 0L); }
    public String getMode()       { return prefs.getString(KEY_MODE, MODE_FIXED); }
    public String getEmergencyPass() { return prefs.getString(KEY_EMERGENCY_PASS, ""); }

    public Set<String> getAllowedApps() {
        Set<String> s = prefs.getStringSet(KEY_ALLOWED_APPS, null);
        return s != null ? new HashSet<>(s) : new HashSet<>();
    }

    public int getRecurrStartHour() { return prefs.getInt(KEY_RECURR_S_HOUR, 6); }
    public int getRecurrStartMin()  { return prefs.getInt(KEY_RECURR_S_MIN, 0); }
    public int getRecurrEndHour()   { return prefs.getInt(KEY_RECURR_E_HOUR, 18); }
    public int getRecurrEndMin()    { return prefs.getInt(KEY_RECURR_E_MIN, 0); }
    public long getRecurrUntil()    { return prefs.getLong(KEY_RECURR_UNTIL, 0L); }

    // ══════════════════════════════════════════════════
    //  ACTIVATION
    // ══════════════════════════════════════════════════

    /** Activate a fixed-duration session. */
    public void activateFixed(long endTimeMs, Set<String> allowed, String pass) {
        long now = System.currentTimeMillis();
        prefs.edit()
             .putBoolean(KEY_ACTIVE, true)
             .putString(KEY_MODE, MODE_FIXED)
             .putLong(KEY_START_TIME, now)
             .putLong(KEY_END_TIME, endTimeMs)
             .putLong(KEY_TOTAL_DURATION, endTimeMs - now)
             .putStringSet(KEY_ALLOWED_APPS, new HashSet<>(allowed))
             .putString(KEY_EMERGENCY_PASS, pass)
             .apply();
    }

    /** Activate a recurring (daily window) session until a given end date. */
    public void activateRecurring(int sHour, int sMin, int eHour, int eMin,
                                  long untilMs, Set<String> allowed, String pass) {
        prefs.edit()
             .putBoolean(KEY_ACTIVE, true)
             .putString(KEY_MODE, MODE_RECURRING)
             .putLong(KEY_START_TIME, System.currentTimeMillis())
             .putInt(KEY_RECURR_S_HOUR, sHour)
             .putInt(KEY_RECURR_S_MIN, sMin)
             .putInt(KEY_RECURR_E_HOUR, eHour)
             .putInt(KEY_RECURR_E_MIN, eMin)
             .putLong(KEY_RECURR_UNTIL, untilMs)
             .putStringSet(KEY_ALLOWED_APPS, new HashSet<>(allowed))
             .putString(KEY_EMERGENCY_PASS, pass)
             .apply();
    }

    /** Clear all focus state. */
    public void deactivate() {
        prefs.edit()
             .putBoolean(KEY_ACTIVE, false)
             .apply();
    }

    // ══════════════════════════════════════════════════
    //  HELPERS
    // ══════════════════════════════════════════════════

    /** Format ms → "HH:MM:SS" */
    public static String formatTime(long ms) {
        long s   = ms / 1000;
        long sec = s % 60;
        long min = (s / 60) % 60;
        long hr  = s / 3600;
        return String.format("%02d:%02d:%02d", hr, min, sec);
    }

    /** Format ms → human readable "2d 3h 15m" */
    public static String formatHuman(long ms) {
        long s    = ms / 1000;
        long days = s / 86400;
        long hrs  = (s % 86400) / 3600;
        long mins = (s % 3600) / 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hrs > 0 || days > 0) sb.append(hrs).append("h ");
        sb.append(mins).append("m");
        return sb.toString().trim();
    }
}
