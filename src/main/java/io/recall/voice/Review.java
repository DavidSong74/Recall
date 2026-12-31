package io.recall.voice;

import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Works through the due cards one at a time: question, flip, rate, next. */
public class Review extends Screen {
    private static final String TOKEN = "token", ANSWER = "answer";
    static final int UNDO_TIME = 6000, DONE_TIME = 4000;

    Card card;
    boolean answer, busy;
    LinearLayout page, face;
    Button later, undo;
    /** The completion screen is showing. */
    boolean done;
    private Fit.Body body;
    private boolean wide;
    private Card before;
    private final Fsrs[] predictions = new Fsrs[Fsrs.GRADES.length];
    private long ratedDue;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable forget = this::forgetRating;
    Fit scroll;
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
        android.content.res.Configuration config = getResources().getConfiguration();
        wide = config.screenHeightDp < 560 && config.screenWidthDp >= 540;
        scroll = new Fit(this, dp(wide ? 56 : 90));
        page = column();
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(18), dp(wide ? 4 : 16), dp(18), dp(wide ? 4 : 16));
        page.setClipToPadding(false);
        decorate();
        face = column();
        face.setCameraDistance(dp(2200));
        face.setElevation(dp(6));
        face.setPadding(dp(14), dp(10), dp(14), dp(14));
        face.setOnClickListener(v -> flip());
        face.setDefaultFocusHighlightEnabled(false); // It would draw square corners.
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            faceWidth(), ViewGroup.LayoutParams.WRAP_CONTENT);
        LinearLayout root = page;
        if (wide) {
            // A short display has room beside the card for the clock and secondary actions.
            root = new LinearLayout(this);
            root.setGravity(Gravity.CENTER);
            add(root, page, 0);
            p.setMarginEnd(dp(12));
        } else p.topMargin = dp(20);
        root.addView(face, p);
        drawFace();
        later = button(page, R.string.later, NONE, pageText(), 12, () -> rate("Later"));
        if (practice()) later.setVisibility(View.GONE);
        undo = button(page, R.string.undo, NONE, pageText(), 0, this::undo);
        undo.setVisibility(View.INVISIBLE);


        scroll.setBackgroundColor(pageColor());
        scroll.addView(root);
        pad(scroll);
        setContentView(scroll);
    }

    static final String PRACTICE = "practice";
    boolean practice() { return getIntent().hasExtra(PRACTICE); }

    Card firstCard() {
        if (!practice()) return Card.firstDue(this);
        Card preview = Card.load(this, getIntent().getStringExtra(PRACTICE));
        return preview == null || preview.archived ? null : preview;
    }
    int pageColor() { return PAPER; }
    int pageText() { return TEAL; }
    /** Adds anything shown above the card. */
    void decorate() {}
    /** The user closed the card without rating it. */
    void close() { finish(); }
    int closeLabel() { return R.string.close; }
    /** Small text beside the side's name. */
    CharSequence note() {
        if (practice()) return "Practice · unsaved";
        int due = Card.countDue(this);
        return due == 0 ? "" : getResources().getQuantityString(R.plurals.left, due, due);
    }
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
            if (practice()) finish(); else next();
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
        if (practice()) {
            setResult(RESULT_OK);
            finish();
            return;
        }
        Card old = Card.load(this, card.id);
        Fsrs prediction = "Later".equals(grade) ? null : predictions[Fsrs.rating(grade) - 1];
        boolean graded = Reviews.grade(this, card, grade, prediction);
        if (graded && !"Later".equals(grade)) offerUndo(old, grade);
        next();
    }

    private void offerUndo(Card old, String grade) {
        before = old;
        ratedDue = Card.load(this, old.id).due;
        undo.setText(getString(R.string.undo_grade, grade));
        undo.setVisibility(View.VISIBLE);
        forgetAfter(UNDO_TIME);
    }

    private void forgetAfter(int wait) {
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
        button(face, R.string.visit_recall, TEAL, WHITE, 6, this::visitRecall);
        face.announceForAccessibility(getString(R.string.all_done));
        scroll.scrollTo(0, 0);
        forgetAfter(DONE_TIME);
    }

    private void visitRecall() {
        // Open the normal app task behind the keyguard, just like tapping the launcher icon.
        startActivity(Intent.makeMainActivity(new ComponentName(this, Main.class))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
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
        java.util.Arrays.fill(predictions, null);
        face.removeAllViews();
        face.setBackground(box(0xfffafff8, 28));
        header(getString(answer ? R.string.answer : R.string.question));
        if (answer) {
            TextView question = label(face, card.front, 15, MUTED, false, 0);
            question.setGravity(Gravity.CENTER);
            question.setPadding(dp(10), 0, dp(10), dp(4));
            question.setMaxLines(wide ? 1 : 2);
            question.setEllipsize(TextUtils.TruncateAt.END);
        }
        body(answer ? card.back : card.front);
        if (answer) drawRatings();
        else button(face, R.string.show_answer, MINT, TEAL, 6, this::flip).setMinHeight(dp(68)); // As tall as the ratings.
    }

    private void header(CharSequence title) {
        LinearLayout header = add(face, new LinearLayout(this), 0);
        header.setGravity(Gravity.CENTER_VERTICAL);
        CharSequence note = done ? "" : note();
        TextView side = label(header, note.length() == 0 ? title : title + " · " + note, 14, TEAL, true, 0);
        side.setPadding(dp(10), 0, 0, 0);
        Button close = button(header, closeLabel(), NONE, MUTED, 0, this::close);
        // Both share one line, so these small labels grow less than the card at large font sizes.
        float size = 14 * Math.min(1.3f, getResources().getConfiguration().fontScale) * getResources().getDisplayMetrics().density;
        side.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        close.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        close.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void body(String content) {
        TextView text = new TextView(this);
        style(text, content, 28, INK, content.length() <= 180);
        text.setTypeface(getResources().getFont(content.length() <= 180 ? R.font.manrope_bold : R.font.manrope_medium));
        text.setPadding(dp(10), dp(8), dp(10), dp(16));
        text.setMinHeight(dp(answer && !done ? 126 : 150));
        fit(text, content);
        // The text sits in its own scroller, which would otherwise swallow a tap meant to flip the card.
        if (!done) text.setOnClickListener(v -> flip());
        text.setDefaultFocusHighlightEnabled(false);
        body = new Fit.Body(this);
        body.addView(text);
        scroll.body = body;
        add(face, body, 0);
    }

    /** Smaller and left-aligned as the text grows, and small enough not to split a long word if possible. */
    private void fit(TextView text, String content) {
        int length = content.length();
        int size = length <= 40 ? 28 : length <= 90 ? 23 : length <= 180 ? 19 : 17;
        text.setGravity(length <= 180 ? Gravity.CENTER : Gravity.START | Gravity.CENTER_VERTICAL);
        String longest = "";
        for (String word : content.split("\\s+")) if (word.length() > longest.length()) longest = word;
        int room = faceWidth() - face.getPaddingLeft() - face.getPaddingRight() - text.getPaddingLeft() - text.getPaddingRight();
        text.setTextSize(size);
        while (size > 16 && text.getPaint().measureText(longest) > room) text.setTextSize(--size);
    }

    private int faceWidth() {
        int width = dp(getResources().getConfiguration().screenWidthDp);
        return Math.min(wide ? width * 3 / 5 : width - dp(36), dp(464));
    }

    private void drawRatings() {
        int[] fill = {0xfff6e9e4, 0xfff5eeda, 0xffdff0e5, 0xffe4ecf2};
        LinearLayout row = add(face, new LinearLayout(this), 6);
        long now = System.currentTimeMillis();
        for (int i = 0; i < Fsrs.GRADES.length; i++) {
            String grade = Fsrs.GRADES[i];
            predictions[i] = card.predict(grade, now);
            CharSequence interval = interval(Reviews.interval(this, predictions[i], i + 1));
            LinearLayout choice = add(row, column(), i == 0 ? 0 : 6);
            choice.getLayoutParams().height = ViewGroup.LayoutParams.MATCH_PARENT;
            choice.setGravity(Gravity.CENTER);
            choice.setPadding(0, dp(wide ? 6 : 14), 0, dp(wide ? 6 : 14));
            choice.setBackground(ripple(fill[i], 16));
            choice.setContentDescription(grade + ", " + interval);
            ratingLabel(choice, grade, true);
            ratingLabel(choice, interval, false);
            choice.setOnClickListener(v -> rate(grade));
        }
    }

    private void ratingLabel(LinearLayout choice, CharSequence text, boolean title) {
        int size = title ? 16 : 12;
        TextView v = label(choice, text, size, title ? INK : MUTED, title, title ? 0 : 2);
        v.setGravity(Gravity.CENTER);
        controlFont(v, title);
        v.setMaxLines(1);
        v.setAutoSizeTextTypeUniformWithConfiguration(dp(9), Math.max(dp(10), Math.round(
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, getResources().getDisplayMetrics()))),
            1, TypedValue.COMPLEX_UNIT_PX);
    }
}
