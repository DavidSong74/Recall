package io.recall.voice;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class LogicTest {
    private static void parses(String speech, String front, String back) {
        assertArrayEquals(speech, new String[]{front, back}, Logic.parse(speech));
    }

    @Test public void splitsBothSpokenForms() {
        parses("Question, what is the capital of Australia? Answer, Canberra", "what is the capital of Australia?", "Canberra");
        parses("Front: red. Back: rouge", "red.", "rouge");
        parses("front dog back side chien", "dog", "chien");
        parses("What is two plus two answer four", "What is two plus two", "four");
        parses("Question - capital of Peru - Answer - Lima", "capital of Peru", "Lima");
        parses("Question.Capital of Peru.Answer.Lima", "Capital of Peru.", "Lima");
        parses("Question capital of Peru answer-Lima", "capital of Peru", "Lima");
    }

    @Test public void keepsSignsAndDecimals() {
        parses("Question what is zero minus five Answer -5", "what is zero minus five", "-5");
        parses("Question zero minus five Answer, -5", "zero minus five", "-5");
        parses("Question one half Answer .5", "one half", ".5");
        parses("Question minus a half. Answer: -.5", "minus a half.", "-.5");
        parses("Front -40 Celsius Back -40 Fahrenheit", "-40 Celsius", "-40 Fahrenheit");
        parses("Question derivative of cos x Answer -sin x", "derivative of cos x", "-sin x");
        parses("Question universal recipient's opposite, O- Answer donor", "universal recipient's opposite, O-", "donor");
    }

    @Test public void leavesTextWithoutADividerOnTheFront() {
        parses("Question only", "only", "");
        parses("just some words", "just some words", "");
        parses("Answer forty two", "Answer forty two", "");
        parses("", "", "");
    }

    @Test public void questionsMayMentionBacks() {
        parses("Question, what is on the back side of the moon? Answer, craters", "what is on the back side of the moon?", "craters");
        parses("Front the answer to life back 42", "the answer to life", "42");
    }

    @Test public void initialIntervalsAndCap() {
        int[] days = {0, 1, 2, 8};
        for (int r = 1; r <= 4; r++) {
            assertEquals(days[r - 1], Fsrs.first(r).days(r));
            assertEquals(r == 1 ? 0 : 365, new Fsrs(900, 5).days(r));
        }
    }

    @Test public void retentionAndIntervalPreferences() {
        Fsrs state = new Fsrs(100, 4);
        assertEquals(30, state.days(3, .90, 30));
        assertEquals(0, state.days(1, .85, 30));
        org.junit.Assert.assertTrue(state.days(3, .95, 365) < state.days(3));
        org.junit.Assert.assertTrue(state.days(3, .85, 365) > state.days(3));
    }

    @Test public void matchesPyFsrsWithoutFuzz() {
        int[] grades = {3, 2, 3, 1, 3, 4};
        int[] elapsed = {0, 2, 8, 23, 0, 2};
        double[] stability = {2.3065, 7.513320367, 26.407944217, 2.173350371, 2.173350371, 7.174276490};
        double[] difficulty = {2.118103970, 4.752858489, 4.743333999, 8.257398000, 8.244368972, 7.642947263};
        Fsrs state = Fsrs.first(grades[0]);
        for (int i = 0; i < grades.length; i++) {
            if (i > 0) state = state.next(grades[i], elapsed[i]);
            assertEquals(stability[i], state.stability, 1e-8);
            assertEquals(difficulty[i], state.difficulty, 1e-8);
        }
    }

    @Test public void successfulOverdueRecallAndRepeatedHard() {
        Fsrs hard = Fsrs.first(2);
        org.junit.Assert.assertTrue(hard.next(2, 1).days(2) > 1);
        org.junit.Assert.assertTrue(hard.next(3, 10).days(3) > hard.next(3, 1).days(3));
    }
}
