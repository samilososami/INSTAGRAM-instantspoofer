package com.samilososami.instantspoofer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;

import com.samilososami.instantspoofer.util.Deps;
import com.samilososami.instantspoofer.util.Lang;
import com.samilososami.instantspoofer.util.Prefs;
import com.samilososami.instantspoofer.util.SpooferConfig;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground service that keeps the "InstantSpoofer está activo" notification alive. */
public class SpooferService extends Service {
    public static final String ACTION_START = "com.samilososami.instantspoofer.action.START";
    public static final String ACTION_STOP = "com.samilososami.instantspoofer.action.STOP";
    public static final String ACTION_STATE = "com.samilososami.instantspoofer.action.STATE";
    public static final String EXTRA_ACTIVE = "active";
    public static final String CHANNEL = "spoofer_status";
    public static final int NOTIF_ID = 4201;

    private ExecutorService exec;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Lang.wrap(newBase));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        exec = Executors.newSingleThreadExecutor();
        ensureChannel(this);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public static void ensureChannel(Context c) {
        try {
            Context lc = Lang.wrap(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            String name = lc.getString(R.string.n_channel_name);
            String desc = lc.getString(R.string.n_channel_desc);
            NotificationChannel existing = nm.getNotificationChannel(CHANNEL);
            if (existing != null) {
                if (name.contentEquals(existing.getName())) return;
                nm.deleteNotificationChannel(CHANNEL);
            }
            NotificationChannel ch = new NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW);
            ch.setDescription(desc);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) {}
    }

    private Notification buildNotification() {
        String target = Prefs.targetPackage(this);
        String label = Deps.labelOf(this, target);
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, SpooferService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Action action = new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_stop), getString(R.string.n_stop), stopPi).build();
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(getColor(R.color.ig_blue))
                .setContentTitle(getString(R.string.n_title))
                .setContentText(getString(R.string.n_text, label))
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(action);
        return b.build();
    }

    private void broadcast(boolean active) {
        try {
            Intent i = new Intent(ACTION_STATE).setPackage(getPackageName());
            i.putExtra(EXTRA_ACTIVE, active);
            sendBroadcast(i);
        } catch (Throwable ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            final String pkg = Prefs.targetPackage(this);
            Prefs.setActive(this, false);
            broadcast(false);
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } catch (Throwable ignored) {}
            stopSelf();
            if (exec != null && !exec.isShutdown()) {
                exec.execute(() -> SpooferConfig.deactivate(getApplicationContext(), pkg));
            }
            return START_NOT_STICKY;
        }
        Prefs.setActive(this, true);
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Throwable t) {
            startForeground(NOTIF_ID, n);
        }
        broadcast(true);
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (exec != null) exec.shutdown();
        super.onDestroy();
    }
}
