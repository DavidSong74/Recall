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
import java.util.UUID;

/** One flashcard, stored under its ID as a JSON array: front, back, due time in ms, interval in days. */
final class Card {
    static final int MAX_TEXT = 500;

    String id = UUID.randomUUID().toString();
    String front;
    String back;
    long due = System.currentTimeMillis() + Logic.MIN;
    int interval;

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

    /** Every readable card, earliest due first. */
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
        List<Card> cards = all(c);
        return cards.isEmpty() || !cards.get(0).isDue() ? null : cards.get(0);
    }

    boolean isDue() {
        return due <= System.currentTimeMillis();
    }

    JSONArray json() {
        return new JSONArray().put(front).put(back).put(due).put(interval);
    }

    void save(Context c) {
        db(c).edit().putString(id, json().toString()).apply();
    }

    /** Identifies one scheduled review, so a stale button cannot grade the card twice. */
    String token() {
        return id + "/" + due;
    }
}
