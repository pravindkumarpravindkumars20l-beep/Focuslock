package com.focuslock.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import androidx.core.app.NotificationCompat;

/**
 * FocusForegroundService
 * Runs as a foreground service to:
 *  1. Keep the process alive so accessibility monitoring continues
 *  2. Tick the timer every second
 *  3. Broadcast timer ticks so FocusLockActivity can update the UI
 *  4. Auto-end session when timer hits zero
 */
public class FocusForegroundService extends Service {

    public static final String ACTION_TICK       = "com.focuslock.TICK";
    public static final String EXTRA_REMAINING   = "remaining_ms";
    public static final String ACTION_START      = "ACTION_START";
    public static final String ACTION_STOP       = "ACTION_STOP";

    private static final String CHANNEL_ID   = "focus_channel";
    private static final int    NOTIF_ID     = 1001;
    private static final long   TICK_INTERVAL = 1000L;

    private Handler handler;
    private Runnable tickRunnable;
    private TimerManager tm;
    private PowerManager.WakeLock wakeLock;
    private boolean running = false;

    @Override
    public void onCreate() {
        super.onCreate();
        tm = TimerManager.get(this);
        handler = new Handler(Looper.getMainLooper());
        createNotificationChannel();

        // Acquire partial wake lock so timer ticks even if screen off
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FocusLock::TimerWakeLock");
        wakeLock.acquire(24 * 60 * 60 * 1000L); // max 24h per wakelock call
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;

        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(NOTIF_ID, buildNotification("Focus session active…"));
        if (!running) startTicking();
        return START_STICKY;
    }

    private void startTicking() {
        running = true;
        tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!tm.isFocusActive()) {
                    // Session ended (timer expired or deactivated)
                    Intent done = new Intent(FocusLockActivity.ACTION_SESSION_DONE);
                    sendBroadcast(done);
                    stopSelf();
                    return;
                }

                long remaining = tm.getRemainingMs();

                // Broadcast tick to any listening activity
                Intent tick = new Intent(ACTION_TICK);
                tick.putExtra(EXTRA_REMAINING, remaining);
                sendBroadcast(tick);

                // Update notification
                NotificationManager nm =
                        (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                nm.notify(NOTIF_ID, buildNotification("⏱ " + TimerManager.formatTime(remaining) + " remaining"));

                handler.postDelayed(this, TICK_INTERVAL);
            }
        };
        handler.post(tickRunnable);
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, FocusLockActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("🔒 FocusLock Active")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setContentIntent(pi)
                .build();
    }

    private void createNotificationChannel() {
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "Focus Timer", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Running timer for focus session");
        ch.setShowBadge(false);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
    }

    @Override
    public void onDestroy() {
        running = false;
        if (tickRunnable != null) handler.removeCallbacks(tickRunnable);
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
