package io.recall.voice;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

/**
 * Runs only while a card is due, using the due-card notification, or for a minute during a lock-screen test. Android freezes background apps,
 * so without this a card that came due while the phone was in use would miss the next lock or wake.
 */
public class Watcher extends Service {
    private static Watcher running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // Give the keyguard a moment to appear after the display turns off.
            long delay = Intent.ACTION_SCREEN_OFF.equals(i.getAction()) ? 1000 : 250;
            handler.postDelayed(() -> Reviews.showLocked(Watcher.this), delay);
        }
    };

    static void start(Context c) {
        if (running != null) return;
        try {
            c.startForegroundService(new Intent(c, Watcher.class));
        } catch (IllegalStateException | SecurityException e) {
            // Not allowed from the background just now. The recheck alarm still covers this card.
            Log.w("Recall", "Screen watcher not started: " + e.getMessage());
        }
    }

    static void stop() {
        if (running != null) running.end();
    }

    private void end() {
        running = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen, filter);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        running = this; // A restart can reuse an instance that was about to stop.
        Card card = Card.firstDue(this);
        // Android requires a notification even if the card was graded before the service started.
        startForeground(Reviews.ID, card == null ? Reviews.testNotification(this) : Reviews.notification(this, card));
        boolean testing = Reviews.testing(this);
        if (testing) handler.postDelayed(() -> Reviews.refresh(this), Logic.MIN + 1000);
        if (!Reviews.large(this)) {
            // A mode switch can race a queued foreground start. Restore the new mode’s notification.
            end();
            Reviews.refresh(this);
        } else if (card == null && !testing) end();
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        unregisterReceiver(screen);
        if (running == this) running = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
