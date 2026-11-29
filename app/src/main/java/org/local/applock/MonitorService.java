package org.local.applock;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;

/** Usage access method: checks a few times a second which app came to the front. */
public class MonitorService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long since;
    private long seen;

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            long now = System.currentTimeMillis();
            if (getSystemService(PowerManager.class).isInteractive()) read(now);
            handler.postDelayed(this, 300);
        }
    };

    private void read(long now) {
        // look back a little because events can be written late
        UsageEvents events = getSystemService(UsageStatsManager.class).queryEvents(since - 2000, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (events != null && events.hasNextEvent()) {
            events.getNextEvent(e);
            if (e.getEventType() != UsageEvents.Event.ACTIVITY_RESUMED || e.getTimeStamp() <= seen) continue;
            seen = e.getTimeStamp();
            LockEngine.get(this).onForeground(e.getPackageName(), String.valueOf(e.getClassName()));
        }
        since = now;
    }

    static boolean usageAllowed(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    static boolean ready(Context c) {
        return usageAllowed(c) && Settings.canDrawOverlays(c);
    }

    /** Starts or stops the service to match the chosen method. */
    static void sync(Context c) {
        Intent i = new Intent(c, MonitorService.class);
        if (new Store(c).usageMode() && ready(c)) c.startForegroundService(i);
        else c.stopService(i);
    }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager n = getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel("lock", "Protection",
                NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "lock")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("App Lock is running")
                .build());
        since = seen = System.currentTimeMillis();
        LockEngine.get(this);
        handler.post(poll);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }

    @Override public void onDestroy() {
        handler.removeCallbacks(poll);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
