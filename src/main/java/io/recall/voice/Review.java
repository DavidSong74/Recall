package io.recall.voice;

import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Works through the due cards one at a time: question, flip, rate, next. */
public class Review extends Screen {
    private static final String TOKEN = "token", ANSWER = "answer";
    static final int UNDO_TIME = 6000;

    Card card;
    boolean answer, busy;
    LinearLayout page, face;
    Button later, undo;
    /** All cards are rated and only Undo is left on screen. */
    boolean done;
    private Card before;
    private long ratedDue;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable forget = this::forgetRating;
    ScrollView scroll;
    // Grading from the notification or editing in the app must not leave an old card on screen.
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (deck, id) -> sync();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        card = firstCard();
        if (card == null) {
            finish();
            return;
        }
        answer = state != null && card.token().equals(state.getString(TOKEN)) && state.getBoolean(ANSWER);
        page = column();
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(18), dp(16), dp(18), dp(16));
        page.setClipToPadding(false);
        decorate();
        face = column();
        face.setCameraDistance(dp(2200));
        face.setElevation(dp(6));
        face.setPadding(dp(14), dp(10), dp(14), dp(14));
        face.setOnClickListener(v -> flip());
        face.setDefaultFocusHighlightEnabled(false); // It would draw square corners.
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            Math.min(getResources().getDisplayMetrics().widthPixels - dp(36), dp(464)), ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(28);
        page.addView(face, p);
        drawFace();
        later = button(page, R.string.later, NONE, pageText(), 12, () -> rate("Later"));
        undo = button(page, R.string.undo, NONE, pageText(), 0, this::undo);
        undo.setVisibility(View.INVISIBLE);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(pageColor());
        scroll.addView(page);
        pad(scroll);
        setContentView(scroll);
    }

    Card firstCard() { return Card.firstDue(this); }
    int pageColor() { return PAPER; }
    int pageText() { return TEAL; }
    /** Adds anything shown above the card. */
    void decorate() {}
    /** The user closed the card without rating it. */
    void close() { finish(); }
    void queueEmpty() {
        toast(R.string.all_done);
        finish();
    }

    @Override protected void onStart() {
        super.onStart();
        Card.db(this).registerOnSharedPreferenceChangeListener(changes);
        sync();
    }

    @Override protected void onStop() {
        Card.db(this).unregisterOnSharedPreferenceChangeListener(changes);
        super.onStop();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(forget);
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (card == null) return;
        state.putString(TOKEN, card.token());
        state.putBoolean(ANSWER, answer);
    }

    /** Replaces the card if it was graded, edited, archived or deleted elsewhere. */
    void sync() {
        if (busy || isFinishing()) return;
        if (done) {
            if (Card.firstDue(this) != null) next();
            return;
        }
        Card stored = Card.load(this, card.id);
        if (stored == null || stored.archived || stored.due != card.due) {
            next();
        } else if (!stored.front.equals(card.front) || !stored.back.equals(card.back)) {
            card = stored;
            drawFace();
        }
    }

    void flip() {
        if (busy || done) return;
        busy = true;
        face.animate().rotationY(90).setDuration(120).withEndAction(() -> {
            answer = !answer;
            drawFace();
            announce();
            scroll.scrollTo(0, 0);
            face.setRotationY(-90);
            face.animate().rotationY(0).setDuration(150).withEndAction(this::settled).start();
        }).start();
    }

    private void settled() {
        busy = false;
        sync();
    }

    void rate(String grade) {
        if (busy || done) return;
        busy = true;
        Card old = Card.load(this, card.id);
        boolean graded = Reviews.grade(this, card, grade);
        if ("Later".equals(grade)) {
            close();
            return;
        }
        if (graded) offerUndo(old, grade);
        next();
    }

    private void offerUndo(Card old, String grade) {
        before = old;
        ratedDue = Card.load(this, old.id).due;
        undo.setText(getString(R.string.undo_grade, grade));
        undo.setVisibility(View.VISIBLE);
        int wait = UNDO_TIME;
        if (Build.VERSION.SDK_INT >= 29) {
            wait = getSystemService(AccessibilityManager.class)
                .getRecommendedTimeoutMillis(wait, AccessibilityManager.FLAG_CONTENT_CONTROLS);
        }
        handler.removeCallbacks(forget);
        handler.postDelayed(forget, wait);
    }

    private void forgetRating() {
        before = null;
        undo.setVisibility(View.INVISIBLE);
        if (done) finish();
    }

    /** Returns to the answer, so the right rating is one tap away. */
    void undo() {
        if (busy || before == null) return;
        busy = true;
        Card restored = Reviews.undo(this, before, ratedDue);
        done = false;
        handler.removeCallbacks(forget);
        forgetRating();
        if (restored == null) next();
        else show(restored, true);
    }

    /** Moves on to the earliest due card, or ends the review when none is left. */
    void next() {
        Card next = Card.firstDue(this);
        if (next == null) {
            if (before == null) queueEmpty();
            else showDone();
            return;
        }
        show(next, false);
    }

    @SuppressWarnings("deprecation")
    private void showDone() {
        busy = false;
        done = true;
        later.setVisibility(View.GONE);
        face.removeAllViews();
        header("");
        body(getString(R.string.all_done));
        face.announceForAccessibility(getString(R.string.all_done));
        scroll.scrollTo(0, 0);
    }

    private void show(Card next, boolean flipped) {
        busy = true;
        done = false;
        later.setVisibility(View.VISIBLE);
        card = next;
        answer = flipped;
        drawFace();
        announce();
        scroll.scrollTo(0, 0);
        face.setAlpha(0.3f);
        face.setTranslationY(dp(12));
        face.animate().alpha(1).translationY(0).setDuration(180).withEndAction(this::settled).start();
    }

    @SuppressWarnings("deprecation")
    private void announce() {
        face.announceForAccessibility(answer ? card.back : card.front);
    }

    private void drawFace() {
        face.removeAllViews();
        face.setBackground(box(0xfffafff8, 28));
        header(getString(answer ? R.string.answer : R.string.question));
        if (answer) {
            TextView question = label(face, card.front, 15, MUTED, false, 0);
            question.setGravity(Gravity.CENTER);
            question.setPadding(dp(10), 0, dp(10), dp(4));
            question.setMaxLines(3);
            question.setEllipsize(TextUtils.TruncateAt.END);
        }
        body(answer ? card.back : card.front);
        if (answer) drawRatings();
        else button(face, R.string.show_answer, MINT, TEAL, 0, this::flip).setMinHeight(dp(68)); // As tall as the ratings.
    }

    private void header(CharSequence title) {
        LinearLayout header = add(face, new LinearLayout(this), 0);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView side = label(header, title, 14, TEAL, true, 0);
        side.setPadding(dp(10), 0, 0, 0);
        Button close = button(header, R.string.close_symbol, NONE, MUTED, 0, this::close);
        close.setTextSize(24);
        close.setContentDescription(getString(R.string.close));
        close.setLayoutParams(new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void body(String content) {
        TextView body = label(face, content, content.length() > 90 ? 20 : content.length() > 40 ? 25 : 30, INK, true, 0);
        body.setGravity(Gravity.CENTER);
        body.setMinHeight(dp(answer && !done ? 126 : 150));
        body.setPadding(dp(10), dp(8), dp(10), dp(20));
    }

    private void drawRatings() {
        int[] fill = {0xffffe4dd, 0xffffedc5, 0xffdfeaff, MINT};
        int[] ink = {0xff8c3426, 0xff764500, 0xff214886, TEAL};
        LinearLayout row = add(face, new LinearLayout(this), 0);
        for (int i = 0; i < Reviews.GRADES.length; i++) {
            String grade = Reviews.GRADES[i];
            CharSequence interval = interval(Logic.days(card.interval, grade));
            LinearLayout choice = add(row, column(), i == 0 ? 0 : 6);
            choice.getLayoutParams().height = ViewGroup.LayoutParams.MATCH_PARENT;
            choice.setGravity(Gravity.CENTER);
            choice.setPadding(0, dp(14), 0, dp(14));
            choice.setBackground(ripple(fill[i], 16));
            choice.setContentDescription(grade + ", " + interval);
            label(choice, grade, 16, ink[i], true, 0).setGravity(Gravity.CENTER);
            label(choice, interval, 12, ink[i], false, 2).setGravity(Gravity.CENTER);
            choice.setOnClickListener(v -> rate(grade));
        }
    }
}
