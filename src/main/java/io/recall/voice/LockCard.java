package io.recall.voice;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.Build;
import android.text.format.DateFormat;
import android.widget.TextView;
import android.os.Bundle;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextClock;

/** The review shown above the lock screen. It never wakes the display or dismisses the keyguard. */
public class LockCard extends Review {
    static final String DEMO = "demo", TAPPED = "tapped";

    boolean demo;
    private final BroadcastReceiver unlocked = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            leaveUnlocked(false);
        }
    };

    @Override public void onCreate(Bundle state) {
        demo = getIntent().getBooleanExtra(DEMO, false);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        // System broadcast, which other apps cannot send.
        registerReceiver(unlocked, new IntentFilter(Intent.ACTION_USER_PRESENT));
        super.onCreate(state);
        if (!Reviews.isLocked(this)) leaveUnlocked(state == null && getIntent().getBooleanExtra(TAPPED, false));
    }

    @Override protected void onDestroy() {
        unregisterReceiver(unlocked);
        super.onDestroy();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!Reviews.isLocked(this)) {
            leaveUnlocked(intent.getBooleanExtra(TAPPED, false));
        } else if (!demo && intent.getBooleanExtra(DEMO, false)) {
            // A real card never replaces a waiting test card, or the test could not finish.
            setIntent(intent);
            recreate();
        }
    }

    /** Continues in the app only if the user tapped the notification. Unlocking alone must not open Recall. */
    private void leaveUnlocked(boolean tapped) {
        if (tapped) startActivity(new Intent(this, Review.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if (demo && Reviews.BLOCKED.equals(Reviews.prefs(this).getString(Reviews.TEST_RESULT, null))) {
            Reviews.testResult(this, Reviews.UNSEEN);
        }
        finish();
    }

    @Override protected void onStart() {
        super.onStart();
        if (!Reviews.isLocked(this)) leaveUnlocked(false);
    }

    /**
     * A card that comes due while the phone sleeps is stopped as soon as it opens. It must stay
     * open then, because that is what puts it on screen when the phone next wakes.
     */
    @Override protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations() && getSystemService(PowerManager.class).isInteractive()) finish();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && demo && Reviews.testing(this) && Reviews.isLocked(this) && getSystemService(PowerManager.class).isInteractive()) {
            Reviews.testResult(this, Reviews.SHOWN);
            Reviews.refresh(this);
        }
    }

    @Override Card firstCard() {
        if (!Reviews.publicCards(this) || (demo && !Reviews.large(this))) return null;
        if (!demo) return super.firstCard();
        String newest = Reviews.prefs(this).getString(Reviews.NEWEST, null);
        Card card = newest == null ? null : Card.load(this, newest);
        return card != null && !card.archived ? card : new Card(getString(R.string.demo_question), getString(R.string.demo_answer));
    }

    @Override void sync() {
        if (!Reviews.publicCards(this)) finish();
        else if (!demo) super.sync();
    }

    @Override void rate(String grade) {
        if (!Reviews.publicCards(this)) { finish(); return; }
        if (!demo) {
            super.rate(grade);
        } else if (!busy) {
            // Test ratings are never saved. Carry on with any cards that are due.
            demo = false;
            setIntent(new Intent(this, LockCard.class));
            if (Card.firstDue(this) != null) toast("Practice finished. Ratings now count.");
            next();
        }
    }

    @Override boolean practice() { return demo; }

    @Override CharSequence note() {
        return demo ? getString(R.string.test_note) : super.note();
    }

    @Override int closeLabel() {
        return demo || done ? R.string.close : R.string.not_now;
    }

    @Override void close() {
        if (!demo && !done) Reviews.quiet(this);
        finish();
    }

    @Override void queueEmpty() { finish(); }
    @Override int pageColor() { return 0x73051620; }
    @Override int pageText() { return WHITE; }

    @Override void controlFont(TextView v, boolean bold) {
        if (!appFont()) v.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    @Override void decorate() {
        java.util.Locale locale = getResources().getConfiguration().getLocales().get(0);
        clock(DateFormat.getBestDateTimePattern(locale, "hm"), DateFormat.getBestDateTimePattern(locale, "Hm"), 40);
        String date = DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd");
        clock(date, date, 14);
    }

    private void clock(String format12, String format24, int size) {
        TextClock v = new TextClock(this);
        v.setFormat12Hour(format12);
        v.setFormat24Hour(format24);
        v.setTextSize(size);
        v.setTextColor(WHITE);
        v.setTypeface(clockFont());
        v.setGravity(Gravity.CENTER);
        add(page, v, 0);
    }
}
