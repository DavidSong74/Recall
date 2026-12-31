package io.recall.voice;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** One flashcard, stored under its ID as a JSON array: front, back, due time in ms, interval in days,
 * folder name, archived, review log. Cards saved before 1.3 have only the first four. */
final class Card {
    static final int MAX_TEXT = 500, MAX_FOLDER = 40;

    String id = UUID.randomUUID().toString();
    String front;
    String back;
    long due = System.currentTimeMillis() + Logic.FIRST_REVIEW;
    int interval;
    /** Empty when the card is in no folder. Folders exist only while a card names them. */
    String folder = "";
    /** Archived cards keep their progress but never come up for review. */
    boolean archived;

    // Each entry records the actual review time, rating, resulting interval and FSRS state.
    // The last entry is the current state, so history and scheduler cannot drift apart.
    JSONArray history = new JSONArray();

    Fsrs predict(String grade, long now) {
        int rating = Fsrs.rating(grade);
        if (history.length() == 0) {
            if (interval == 0) return Fsrs.first(rating);
            // Older versions have no review timestamps. Estimate from their last schedule.
            long overdue = Math.max(0, now - due) / Logic.DAY;
            return new Fsrs(interval, 5).next(rating, interval + overdue);
        }
        JSONArray last = history.optJSONArray(history.length() - 1);
        return new Fsrs(last.optDouble(3), last.optDouble(4))
            .next(rating, (now - last.optLong(0)) / Logic.DAY);
    }

    void record(String grade, long now, Fsrs prediction) {
        interval = prediction.days(Fsrs.rating(grade));
        history.put(new JSONArray().put(now).put(grade).put(interval)
            .put((Object) prediction.stability).put((Object) prediction.difficulty));
        due = now + (interval == 0 ? Logic.FIRST_REVIEW : interval * Logic.DAY);
    }

    Card(String front, String back) {
        this.front = front;
        this.back = back;
    }

    static SharedPreferences db(Context c) {
        return c.getSharedPreferences("deck", Context.MODE_PRIVATE);
    }

    /** Returns null for an unreadable entry, which stays in storage untouched. */
    static Card read(String id, Object stored) {
        try {
            JSONArray a = new JSONArray((String) stored);
            Card card = new Card(a.getString(0), a.getString(1));
            card.id = id;
            card.due = a.getLong(2);
            card.interval = Math.max(0, Math.min(Logic.MAX_DAYS, a.getInt(3)));
            card.folder = a.optString(4, "");
            card.archived = a.optBoolean(5, false);
            if (a.length() > 6) {
                card.history = a.getJSONArray(6);
                for (int i = 0; i < card.history.length(); i++) {
                    JSONArray row = card.history.getJSONArray(i);
                    double s = row.getDouble(3), d = row.getDouble(4);
                    int days = row.getInt(2);
                    if (row.getLong(0) < 0 || !java.util.Arrays.asList(Fsrs.GRADES).contains(row.getString(1))
                        || days < 0 || days > Logic.MAX_DAYS || !(s > 0 && s <= 1e12 && d >= 1 && d <= 10))
                        throw new JSONException("Invalid review");
                }
            }
            return card;
        } catch (JSONException | ClassCastException | NullPointerException e) {
            Log.w("Recall", "Skipping unreadable card " + id);
            return null;
        }
    }

    static Card load(Context c, String id) {
        Object stored = db(c).getAll().get(id);
        return stored == null ? null : read(id, stored);
    }

    /** Every readable card, archived ones included, earliest due first. */
    static List<Card> all(Context c) {
        List<Card> cards = new ArrayList<>();
        for (Map.Entry<String, ?> e : db(c).getAll().entrySet()) {
            Card card = read(e.getKey(), e.getValue());
            if (card != null) cards.add(card);
        }
        cards.sort(Comparator.comparingLong(card -> card.due));
        return cards;
    }

    static Card firstDue(Context c) {
        Card card = firstActive(all(c));
        return card == null || !card.isDue() ? null : card;
    }

    static int countDue(Context c) {
        int due = 0;
        for (Card card : all(c)) if (card.isDue()) due++;
        return due;
    }

    /** The next card to review, now or later. */
    static Card firstActive(List<Card> cards) {
        for (Card card : cards) if (!card.archived) return card;
        return null;
    }

    static Set<String> folders(List<Card> cards) {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        for (Card card : cards) if (!card.folder.isEmpty()) names.add(card.folder);
        return names;
    }

    boolean isDue() {
        return !archived && due <= System.currentTimeMillis();
    }

    JSONArray json() {
        return new JSONArray().put(front).put(back).put(due).put(interval).put(folder).put(archived).put(history);
    }

    void save(Context c) {
        db(c).edit().putString(id, json().toString()).apply();
    }

    /** Identifies one scheduled review, so a stale button cannot grade the card twice. */
    String token() {
        return id + "/" + due;
    }
}
