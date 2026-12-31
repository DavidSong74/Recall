package io.recall.voice;

import static java.lang.Math.*;

/** FSRS-6, default weights from open-spaced-repetition/py-fsrs.
 * Equations: https://github.com/open-spaced-repetition/fsrs4anki/wiki/The-Algorithm
 * Recall uses a single ten-minute relearning step and deterministic whole days. */
final class Fsrs {
    static final String[] GRADES = {"Again", "Hard", "Good", "Easy"};
    private static final double[] W = {
        .212, 1.2931, 2.3065, 8.2956, 6.4133, .8334, 3.0194, .001, 1.8722, .1666,
        .796, 1.4835, .0614, .2629, 1.6483, .6014, 1.8729, .5425, .0912, .0658, .1542
    };
    private static final double RETENTION = .90, DECAY = -W[20];
    private static final double FACTOR = pow(.9, 1 / DECAY) - 1;

    final double stability, difficulty;

    Fsrs(double stability, double difficulty) {
        this.stability = max(.001, stability);
        this.difficulty = max(1, min(10, difficulty));
    }

    static int rating(String grade) {
        for (int i = 0; i < GRADES.length; i++) if (GRADES[i].equals(grade)) return i + 1;
        throw new IllegalArgumentException(grade);
    }

    private static double initialDifficulty(int rating) {
        return W[4] - exp(W[5] * (rating - 1)) + 1;
    }

    static Fsrs first(int rating) {
        return new Fsrs(W[rating - 1], initialDifficulty(rating));
    }

    Fsrs next(int rating, long elapsedDays) {
        double delta = -W[6] * (rating - 3) * (10 - difficulty) / 9;
        double d = W[7] * initialDifficulty(4) + (1 - W[7]) * (difficulty + delta);
        double s;
        if (elapsedDays < 1) {
            double growth = exp(W[17] * (rating - 3 + W[18])) * pow(stability, -W[19]);
            s = stability * (rating == 1 ? growth : max(1, growth));
        } else {
            double recall = pow(1 + FACTOR * elapsedDays / stability, DECAY);
            if (rating == 1) {
                s = min(stability / exp(W[17] * W[18]), W[11] * pow(difficulty, -W[12])
                    * (pow(stability + 1, W[13]) - 1) * exp(W[14] * (1 - recall)));
            } else {
                double scale = rating == 2 ? W[15] : rating == 4 ? W[16] : 1;
                s = stability * (1 + exp(W[8]) * (11 - difficulty) * pow(stability, -W[9])
                    * expm1(W[10] * (1 - recall)) * scale);
            }
        }
        return new Fsrs(s, d);
    }

    int days(int rating) {
        return days(rating, RETENTION, Logic.MAX_DAYS);
    }

    int days(int rating, double retention, int maximum) {
        if (rating == 1) return 0;
        double days = stability * (pow(retention, 1 / DECAY) - 1) / FACTOR;
        return (int) max(1, min(maximum, round(days)));
    }
}
