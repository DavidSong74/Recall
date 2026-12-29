package io.recall.voice;

import java.util.regex.*;

final class Logic {
    static final long MIN = 60000L, DAY = 1440 * MIN;
    static String[] parse(String speech) {
        String raw = speech.trim();
        String q = raw.replaceFirst("(?i)^(question|front)\\b[\\s,:.-]*", "");
        Matcher m = Pattern.compile("(?i)\\b(answer|back side|back)\\b").matcher(q);
        while (m.find()) {
            if (m.start()==0) continue;
            // Avoid splitting a question about the back of something.
            if (m.group().equalsIgnoreCase("back") && !raw.matches("(?i)^front\\b.*")) continue;
            String front = q.substring(0,m.start()).replaceFirst("[\\s,:-]+$", "");
            String back = q.substring(m.end()).replaceFirst("^[\\s,:.-]+", "");
            if (!front.isEmpty()) return new String[]{front,back};
        }
        return new String[]{q,""};
    }

    // Graduated interval in days. A lapse restarts the learning sequence.
    static int days(int previous, String grade) {
        switch (grade) {
            case "Again": return 0;
            case "Hard": return Math.min(365, Math.max(1, Math.round(previous * 1.2f)));
            case "Good": return Math.min(365, previous==0 ? 2 : Math.round(previous * 2.5f));
            case "Easy": return Math.min(365, previous==0 ? 4 : previous * 4);
            default: throw new IllegalArgumentException(grade);
        }
    }
}
