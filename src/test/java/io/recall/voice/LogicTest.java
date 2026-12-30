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

    @Test public void intervalsGrowAndStayInRange() {
        assertEquals(0, Logic.days(5, "Again"));
        assertEquals(1, Logic.days(0, "Hard"));
        assertEquals(2, Logic.days(0, "Good"));
        assertEquals(4, Logic.days(0, "Easy"));
        assertEquals(5, Logic.days(2, "Good"));
        for (String grade : new String[]{"Hard", "Good", "Easy"}) assertEquals(365, Logic.days(365, grade));
    }
}
