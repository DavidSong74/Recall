package io.recall.voice;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Works through the due cards one at a time: question, flip, rate, next. */
public class Review extends Screen {
    private static final String TOKEN = "token", ANSWER = "answer";

    Card card;
    boolean answer, busy;
    LinearLayout page, face;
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
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            Math.min(getResources().getDisplayMetrics().widthPixels - dp(36), dp(464)), ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(28);
        page.addView(face, p);
        drawFace();
        button(page, R.string.later, NONE, pageText(), 12, () -> rate("Later"));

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

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (card == null) return;
        state.putString(TOKEN, card.token());
        state.putBoolean(ANSWER, answer);
    }

    /** Replaces the card if it was graded, edited or deleted elsewhere. */
    void sync() {
        if (busy || isFinishing()) return;
        Card stored = Card.load(this, card.id);
        if (stored == null || stored.due != card.due) {
            next();
        } else if (!stored.front.equals(card.front) || !stored.back.equals(card.back)) {
            card = stored;
            drawFace();
        }
    }

    void flip() {
        if (busy) return;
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
        if (busy) return;
        busy = true;
        Reviews.grade(this, card, grade);
        if ("Later".equals(grade)) close();
        else next();
    }

    /** Moves on to the earliest due card, or ends the review when none is left. */
    void next() {
        Card next = Card.firstDue(this);
        if (next == null) {
            queueEmpty();
            return;
        }
        busy = true;
        card = next;
        answer = false;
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
        LinearLayout header = add(face, new LinearLayout(this), 0);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView side = label(header, getString(answer ? R.string.answer : R.string.question), 14, TEAL, true, 0);
        side.setPadding(dp(10), 0, 0, 0);
        Button close = button(header, R.string.close_symbol, NONE, MUTED, 0, this::close);
        close.setTextSize(24);
        close.setContentDescription(getString(R.string.close));
        close.setLayoutParams(new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT));

        String content = answer ? card.back : card.front;
        TextView body = label(face, content, content.length() > 90 ? 20 : content.length() > 40 ? 25 : 30, INK, true, 0);
        body.setGravity(Gravity.CENTER);
        body.setMinHeight(dp(150));
        body.setPadding(dp(10), dp(8), dp(10), dp(20));
        if (answer) drawRatings();
        else button(face, R.string.show_answer, MINT, TEAL, 0, this::flip).setMinHeight(dp(68)); // As tall as the ratings.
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
