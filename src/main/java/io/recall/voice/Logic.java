package io.recall.voice;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure rules with no Android dependencies: spoken dividers and review intervals. */
final class Logic {
    static final long MIN = 60_000L;
    static final long DAY = 1440 * MIN;
    /** Long enough that a new card has to be remembered, and that adding several is not interrupted. */
    static final long FIRST_REVIEW = 10 * MIN;
    static final int MAX_DAYS = 365;

    private static final Pattern FRONT_PREFIX = Pattern.compile("(?i)^front\\b");
    private static final Pattern PREFIX = Pattern.compile("(?i)^(question|front)\\b");
    private static final Pattern ANSWER = Pattern.compile("(?i)\\banswer\\b");
    private static final Pattern BACK = Pattern.compile("(?i)\\bback(\\s+side)?\\b");

    private Logic() {}

    /** Splits a transcript into front and back. Back is empty when no divider was heard. */
    static String[] parse(String speech) {
        String raw = speech.trim();
        String text = PREFIX.matcher(raw).replaceFirst("");
        if (text.length() != raw.length()) text = afterKeyword(text);
        // "Back" only divides cards that began with "Front", so questions may mention backs.
        String[] pair = FRONT_PREFIX.matcher(raw).find() ? split(text, BACK) : null;
        if (pair == null) pair = split(text, ANSWER);
        return pair == null ? new String[]{text, ""} : pair;
    }

    private static String[] split(String text, Pattern divider) {
        Matcher m = divider.matcher(text);
        while (m.find()) {
            String front = text.substring(0, m.start()).replaceFirst("(?:[\\s,:]|\\s[-–—])+$", "");
            if (!front.isEmpty()) return new String[]{front, afterKeyword(text.substring(m.end()))};
        }
        return null;
    }

    /** Drops punctuation that belongs to the keyword but keeps signs and decimals such as -5 or .5. */
    private static String afterKeyword(String text) {
        return text.replaceFirst("^[.\\-–—](?=\\p{L})", "")
            .replaceFirst("^(?:[\\s,:]+|[.\\-–—]+(?=\\s|$))+", "");
    }

    /** Next interval in days. Zero means the card was forgotten and returns in ten minutes. */
    static int days(int previous, String grade) {
        switch (grade) {
            case "Again": return 0;
            case "Hard": return Math.min(MAX_DAYS, Math.max(1, Math.round(previous * 1.2f)));
            case "Good": return Math.min(MAX_DAYS, previous == 0 ? 2 : Math.round(previous * 2.5f));
            case "Easy": return Math.min(MAX_DAYS, previous == 0 ? 4 : previous * 4);
            default: throw new IllegalArgumentException(grade);
        }
    }
}
