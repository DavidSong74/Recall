package io.recall.voice;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Reads and writes a whole deck as a JSON file, including schedules. */
final class Backup {
    private Backup() {}

    static String export(List<Card> cards) throws JSONException {
        JSONObject entries = new JSONObject();
        for (Card card : cards) entries.put(card.id, card.json());
        return new JSONObject().put("recall", 1).put("cards", entries).toString(2);
    }

    /** Adds cards that are not in the deck yet and never overwrites existing ones. Returns the number added. */
    static int merge(Context c, String file) throws JSONException {
        JSONObject root = new JSONObject(file);
        if (root.getInt("recall") != 1) throw new JSONException("Unknown version");
        JSONObject entries = root.getJSONObject("cards");
        Map<String, ?> existing = Card.db(c).getAll();
        SharedPreferences.Editor edit = Card.db(c).edit();
        int added = 0;
        for (Iterator<String> ids = entries.keys(); ids.hasNext(); ) {
            String id = ids.next();
            Card card = Card.read(id, entries.get(id).toString());
            if (card == null || existing.containsKey(id) || !id.matches("[A-Za-z0-9-]{1,64}")) continue;
            card.front = clean(card.front, Card.MAX_TEXT);
            card.back = clean(card.back, Card.MAX_TEXT);
            card.folder = clean(card.folder, Card.MAX_FOLDER);
            if (card.front.isEmpty() || card.back.isEmpty()) continue;
            edit.putString(id, card.json().toString());
            added++;
        }
        edit.apply();
        return added;
    }

    private static String clean(String text, int max) {
        text = text.trim();
        return text.length() > max ? text.substring(0, max) : text;
    }
}
