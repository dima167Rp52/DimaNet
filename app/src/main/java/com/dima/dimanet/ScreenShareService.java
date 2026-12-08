package com.dima.dimanet;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

public class ScreenShareService extends Service {
    private static final String CHANNEL = "dimanet_screen_share";
    public static volatile boolean active = false;

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Демонстрация экрана", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Notification notification = builder.setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("DimaNet").setContentText("Идёт демонстрация экрана").setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(7312, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(7312, notification);
        active = true;
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() { active = false; super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
