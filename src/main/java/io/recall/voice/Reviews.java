package io.recall.voice;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import java.util.List;

/** Schedules reviews, posts the notification, and opens the lock-screen card. */
public class Reviews extends BroadcastReceiver {
    static final String CHANNEL = "reviews";
    static final int ID = 15;
    static final long RECHECK = 15 * Logic.MIN;

    private static final String DUE = "Due", REVEAL = "Reveal", LATER = "Later", TEST = "Test";

    /** Outcome of the last lock-screen test, stored under this preference key. */
    static final String TEST_RESULT = "test", TEST_TIME = "testTime";
    /** ID of the card made last, which the lock-screen test shows. */
    static final String NEWEST = "newest", FIRST_PRACTICE = "firstPractice";
    static final String WAITING = "waiting", BLOCKED = "blocked", UNSEEN = "unseen", SHOWN = "shown";

    private static String revealed;
    private static long quietUntil;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("prefs", Context.MODE_PRIVATE);
    }

    static int interval(Context c, Fsrs state, int rating) {
        SharedPreferences prefs = prefs(c);
        return state.days(rating, prefs.getInt("retention", 90) / 100.0, prefs.getInt("maximum", Logic.MAX_DAYS));
    }

    static boolean isLocked(Context c) {
        return c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    /** True when review notifications can be shown. */
    static boolean enabled(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, c.getString(R.string.channel),
            NotificationManager.IMPORTANCE_DEFAULT);
        channel.setSound(null, null);
        nm.createNotificationChannel(channel);
        return nm.areNotificationsEnabled()
            && nm.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static final String WAKE = "wake", PUBLIC = "public", PRIVATE = "private", MANUAL = "manual";

    static String mode(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.contains("mode")) {
            // Freeze the old choice once. A later permission grant must never opt a new user in.
            String legacy = p.contains("large") ? (p.getBoolean("large", false) ? WAKE : PUBLIC)
                : p.contains(NEWEST) && enabled(c) ? PUBLIC : "";
            p.edit().putString("mode", legacy).apply();
        }
        return p.getString("mode", "");
    }

    static void choose(Context c, String mode) {
        revealed = null;
        prefs(c).edit().putString("mode", mode).remove(FIRST_PRACTICE).remove(TEST_RESULT).remove(TEST_TIME).apply();
        c.getSystemService(NotificationManager.class).cancel(ID);
        refresh(c);
    }

    static boolean publicCards(Context c) {
        return WAKE.equals(mode(c)) || PUBLIC.equals(mode(c));
    }

    static boolean canNotify(Context c) {
        return (publicCards(c) || PRIVATE.equals(mode(c))) && enabled(c);
    }

    static boolean exact(Context c) {
        return exact(c.getSystemService(AlarmManager.class));
    }

    static boolean large(Context c) {
        return WAKE.equals(mode(c)) && Settings.canDrawOverlays(c) && exact(c);
    }

    static boolean ready(Context c) {
        return large(c) && enabled(c);
    }

    static boolean needsSetup(Context c) {
        if (MANUAL.equals(mode(c))) return false;
        if (!WAKE.equals(mode(c))) return !canNotify(c);
        return !ready(c) || !SHOWN.equals(prefs(c).getString(TEST_RESULT, ""))
            || prefs(c).getLong(TEST_TIME, 0) <= 0;
    }

    /** Brings the notification, alarm and screen watcher in line with the deck. */
    static void refresh(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent alarm = broadcast(c, DUE, "alarm");
        am.cancel(alarm);
        Card card = Card.firstActive(Card.all(c));
        boolean due = card != null && card.isDue(), notify = canNotify(c), large = large(c);
        if ((!large || !notify) && prefs(c).contains(TEST_RESULT))
            prefs(c).edit().remove(TEST_RESULT).remove(TEST_TIME).apply();
        if (!due) quietUntil = 0;
        if (large && (due || testing(c))) Watcher.start(c);
        else Watcher.stop();
        if (due && notify) nm.notify(ID, notification(c, card));
        else nm.cancel(ID);
        if (card == null || !(notify || large)) return;
        // Only an exact alarm may start the watcher while Recall is in the background.
        if (!due) {
            if (large && exact(am)) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, card.due, alarm);
                    return;
                } catch (SecurityException revoked) {
                    Log.w("Recall", "Exact alarm unavailable, using a delayed reminder", revoked);
                }
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, card.due, alarm);
        }
        // A recheck need not wake a sleeping phone. It arrives when the phone next wakes,
        // even if the system has killed Recall and its watcher.
        else am.setAndAllowWhileIdle(AlarmManager.RTC,
            System.currentTimeMillis() + (large ? RECHECK : Logic.DAY), alarm);
    }

    private static boolean exact(AlarmManager am) {
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
    }

    static Notification notification(Context c, Card card) {
        if (!publicCards(c)) {
            int count = Card.countDue(c);
            return new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.wave)
                .setColor(Screen.TEAL).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentTitle(count + (count == 1 ? " card due" : " cards due"))
                .setContentText("Open Recall to review").setOnlyAlertOnce(true).setShowWhen(false)
                .setContentIntent(PendingIntent.getActivity(c, 1, new Intent(c, Review.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE)).build();
        }
        boolean answer = card.token().equals(revealed);
        String text = answer ? card.back : card.front;
        Notification.Builder n = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.wave)
            .setColor(Screen.TEAL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentTitle(answer ? card.front : c.getString(R.string.notification_title))
            .setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            // LockCard may show above the keyguard. When unlocked it hands over to Review.
            .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, LockCard.class)
                .putExtra(LockCard.TAPPED, true).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
            .setDeleteIntent(broadcast(c, LATER, card.token()));
        if (Build.VERSION.SDK_INT >= 31) n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        // Android shows at most three actions, so Hard is only on the card.
        String[] actions = answer ? new String[]{"Again", "Good", "Easy"} : new String[]{REVEAL, LATER};
        for (String action : actions) {
            n.addAction(new Notification.Action.Builder(null, action, broadcast(c, action, card.token())).build());
        }
        return n.build();
    }

    static Notification testNotification(Context c) {
        enabled(c); // Creates the channel.
        return new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.wave).setColor(Screen.TEAL)
            .setContentTitle(c.getString(R.string.test_waiting)).build();
    }

    private static PendingIntent broadcast(Context c, String action, String token) {
        Intent i = new Intent(c, Reviews.class).setAction(action).setData(Uri.parse("recall://review/" + token));
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_IMMUTABLE);
    }

    /** Keeps the card away until the next recheck after it was closed. */
    static void quiet(Context c) {
        quietUntil = SystemClock.elapsedRealtime() + RECHECK;
        refresh(c);
    }

    /** Opens the card above the lock screen. Never turns the display on or dismisses the keyguard. */
    static void showLocked(Context c) {
        if (!large(c)) return;
        if (testing(c)) {
            if (!isLocked(c)) return;
            // LockCard replaces "blocked" with "shown" once the card is really on screen.
            testResult(c, BLOCKED);
            openLockCard(c, true);
            return;
        }
        boolean large = large(c), locked = isLocked(c), quiet = SystemClock.elapsedRealtime() < quietUntil;
        boolean due = Card.firstDue(c) != null;
        Log.i("Recall", "Lock-screen card: on=" + large + " locked=" + locked + " quiet=" + quiet + " due=" + due);
        if (large && locked && !quiet && due) openLockCard(c, false);
    }

    private static void openLockCard(Context c, boolean demo) {
        try {
            c.startActivity(new Intent(c, LockCard.class).putExtra(LockCard.DEMO, demo)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        } catch (SecurityException e) {
            Log.w("Recall", "Lock-screen card blocked, using the notification", e);
        }
    }

    /** Shows the newest card the next time the phone is locked, launched just as a real review is. */
    static void startTest(Context c) {
        if (!ready(c)) return;
        long now = System.currentTimeMillis();
        prefs(c).edit().putString(TEST_RESULT, WAITING).putLong(TEST_TIME, now).apply();
        c.getSystemService(AlarmManager.class)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + 9000, broadcast(c, TEST, "test")); // If the watcher fails.
        refresh(c);
    }

    /** True for a minute after a test starts, until its card is seen. Real cards wait meanwhile. */
    static boolean testing(Context c) {
        String result = prefs(c).getString(TEST_RESULT, "");
        long age = System.currentTimeMillis() - prefs(c).getLong(TEST_TIME, 0);
        return (WAITING.equals(result) || BLOCKED.equals(result)) && age >= 0 && age < Logic.MIN;
    }

    static void testResult(Context c, String result) {
        SharedPreferences.Editor edit = prefs(c).edit().putString(TEST_RESULT, result);
        if (SHOWN.equals(result)) edit.putLong(TEST_TIME, System.currentTimeMillis());
        edit.apply();
    }

    /** Applies a rating or Later. Returns false if this review was already handled elsewhere. */
    static boolean grade(Context c, Card card, String action) {
        return grade(c, card, action, null);
    }

    static boolean grade(Context c, Card card, String action, Fsrs prediction) {
        Card stored = Card.load(c, card.id);
        if (stored == null || !stored.isDue() || stored.due != card.due) return false;
        long now = System.currentTimeMillis();
        if (LATER.equals(action)) stored.due = now + 60 * Logic.MIN;
        else {
            Fsrs state = prediction == null ? stored.predict(action, now) : prediction;
            stored.record(action, now, state, interval(c, state, Fsrs.rating(action)));
        }
        stored.save(c);
        refresh(c);
        return true;
    }

    /** Puts a card back to before a rating, unless it has been reviewed again since. */
    static Card undo(Context c, Card before, long ratedDue) {
        Card stored = Card.load(c, before.id);
        if (stored == null || stored.archived || stored.due != ratedDue) return null;
        stored.due = before.due;
        stored.interval = before.interval;
        stored.history = before.history;
        stored.save(c);
        refresh(c);
        return stored;
    }

    @Override public void onReceive(Context c, Intent i) {
        String action = i.getAction();
        if (TEST.equals(action)) {
            if (testing(c)) showLocked(c);
            return;
        }
        if (i.getData() == null || DUE.equals(action)) {
            revealed = null;
            refresh(c);
            showLocked(c);
            return;
        }
        if (!publicCards(c)) return;
        List<String> token = i.getData().getPathSegments();
        Card card = token.size() == 2 ? Card.load(c, token.get(0)) : null;
        if (card == null || card.archived || !String.valueOf(card.due).equals(token.get(1))) return;
        if (REVEAL.equals(action)) {
            revealed = card.token();
            refresh(c);
        } else {
            grade(c, card, action);
        }
    }
}
