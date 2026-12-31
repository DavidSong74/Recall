package io.recall.voice;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Version 1 JSON. Stream one card at a time, including its schedule and history. */
final class Backup {
    private Backup() {}

    static void write(Writer out, List<Card> cards) throws IOException {
        out.write("{\"recall\":1,\"cards\":{");
        boolean first = true;
        for (Card card : cards) {
            if (!first) out.write(',');
            first = false;
            out.write(JSONObject.quote(card.id));
            out.write(':');
            out.write(card.json().toString());
        }
        out.write("}}");
    }

    static final class Restore {
        private final Map<String,String> pending = new HashMap<>();
        int added, duplicates, skipped;

        /** Apply only after the entire document has parsed. Recheck IDs on the UI thread. */
        void apply(Context c) {
            SharedPreferences db = Card.db(c);
            SharedPreferences.Editor edit = db.edit();
            for (Map.Entry<String,String> entry : pending.entrySet()) {
                if (db.contains(entry.getKey())) duplicates++;
                else {
                    edit.putString(entry.getKey(), entry.getValue());
                    added++;
                }
            }
            edit.apply();
        }
    }

    static Restore read(Reader input) throws IOException, JSONException {
        JsonReader in = new JsonReader(input);
        Restore result = new Restore();
        boolean version = false, cards = false;
        try {
            in.beginObject();
            while (in.hasNext()) {
                String name = in.nextName();
                if ("recall".equals(name)) {
                    if (version || in.nextInt() != 1) throw new JSONException("Unsupported backup version");
                    version = true;
                } else if ("cards".equals(name)) {
                    if (cards) throw new JSONException("Repeated card list");
                    cards = true;
                    in.beginObject();
                    while (in.hasNext()) {
                        String id = in.nextName();
                        if (!id.matches("[A-Za-z0-9-]{1,64}") || in.peek() != JsonToken.BEGIN_ARRAY) {
                            in.skipValue();
                            result.skipped++;
                            continue;
                        }
                        JSONArray entry = array(in, 0);
                        Card card = entry == null ? null : Card.read(id, entry.toString());
                        if (card == null || card.front.trim().isEmpty() || card.back.trim().isEmpty()
                                || card.front.length() > Card.MAX_TEXT || card.back.length() > Card.MAX_TEXT
                                || card.folder.length() > Card.MAX_FOLDER) result.skipped++;
                        else if (result.pending.containsKey(id)) result.duplicates++;
                        else result.pending.put(id, card.json().toString());
                    }
                    in.endObject();
                } else in.skipValue();
            }
            in.endObject();
            if (!cards || !version || in.peek() != JsonToken.END_DOCUMENT)
                throw new JSONException("Missing Recall data");
            return result;
        } catch (IllegalStateException | NumberFormatException | android.util.MalformedJsonException
                | java.io.EOFException e) {
            throw new JSONException("Invalid or incomplete JSON");
        }
    }

    // Only the card, its log and a log row are arrays. Never recurse into arbitrary input.
    private static JSONArray array(JsonReader in, int depth) throws IOException, JSONException {
        JSONArray values = new JSONArray();
        boolean valid = true;
        in.beginArray();
        while (in.hasNext()) {
            switch (in.peek()) {
                case STRING: values.put(in.nextString()); break;
                case BOOLEAN: values.put(in.nextBoolean()); break;
                case NUMBER:
                    String number = in.nextString();
                    try { values.put(Long.parseLong(number)); }
                    catch (NumberFormatException e) {
                        double value = Double.parseDouble(number);
                        if (Double.isFinite(value)) values.put(value);
                        else valid = false;
                    }
                    break;
                case BEGIN_ARRAY:
                    if (depth < 2) {
                        JSONArray nested = array(in, depth + 1);
                        if (nested == null) valid = false;
                        values.put(nested);
                        break;
                    }
                    // fall through
                default: in.skipValue(); valid = false;
            }
        }
        in.endArray();
        return valid ? values : null;
    }
}
