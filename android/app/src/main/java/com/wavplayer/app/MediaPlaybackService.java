package com.wavplayer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.widget.RemoteViews;

import androidx.core.app.NotificationCompat;

public class MediaPlaybackService extends Service {

    static final String CHANNEL_ID = "wav_playback";
    static final int NID = 1001;
    static final String EXTRA_TITLE = "t";
    static final String EXTRA_ALBUM = "a";
    static final String PREVIOUS = "com.wavplayer.app.notification.PREVIOUS";
    static final String NEXT = "com.wavplayer.app.notification.NEXT";

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Audio playback", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    private PendingIntent trackIntent(String action) {
        Intent command = new Intent(action).setPackage(getPackageName());
        return PendingIntent.getBroadcast(this, 0, command, PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        String title = intent.getStringExtra(EXTRA_TITLE);
        String album = intent.getStringExtra(EXTRA_ALBUM);

        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        PendingIntent pi = launch == null ? null :
            PendingIntent.getActivity(this, 0, launch.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (title == null || title.isEmpty()) title = "WAV Player";
        if (album == null || album.isEmpty()) album = "Audio playback";

        // MediaStyle can insert play/pause from PlaybackState on Android 13+.
        // Keep the headset session separate from these two notification controls.
        RemoteViews controls = new RemoteViews(getPackageName(), R.layout.notification_playback);
        controls.setTextViewText(R.id.notification_title, title);
        controls.setTextViewText(R.id.notification_album, album);
        controls.setOnClickPendingIntent(R.id.notification_previous, trackIntent(PREVIOUS));
        controls.setOnClickPendingIntent(R.id.notification_next, trackIntent(NEXT));
        Notification n = new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(album)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setStyle(new NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(controls)
            .setCustomBigContentView(controls)
            .setOngoing(true).setSilent(true).setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build();

        startForeground(NID, n);
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
