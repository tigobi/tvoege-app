package com.example.tvoege_Java;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Проверяет правила зачёта ответа на карточке без Android и БД. */
public class AnswerAttemptTrackerTest {

    @Test
    public void wrongThenCorrectKeepsDebtAndDoesNotCountCorrect() {
        AnswerAttemptTracker tracker = new AnswerAttemptTracker();
        int debt = 0;
        int correctCount = 0;

        AnswerAttemptTracker.Outcome wrong = tracker.onAnswer(false);
        debt = AnswerAttemptTracker.applyDebt(debt, wrong);
        assertEquals(AnswerAttemptTracker.Outcome.RECORD_WRONG, wrong);
        assertEquals("Ошибка должна выставить долг 2", 2, debt);

        AnswerAttemptTracker.Outcome afterWrong = tracker.onAnswer(true);
        debt = AnswerAttemptTracker.applyDebt(debt, afterWrong);
        if (afterWrong == AnswerAttemptTracker.Outcome.RECORD_CORRECT) {
            correctCount++;
        }

        assertEquals(AnswerAttemptTracker.Outcome.ADVANCE_ONLY, afterWrong);
        assertEquals("Переход после ошибки не должен уменьшать долг", 2, debt);
        assertEquals("Переход после ошибки не должен увеличивать correctCount", 0, correctCount);
    }

    @Test
    public void repeatedWrongIsRecordedOnlyOnce() {
        AnswerAttemptTracker tracker = new AnswerAttemptTracker();
        int debt = 0;
        int wrongCount = 0;

        AnswerAttemptTracker.Outcome first = tracker.onAnswer(false);
        debt = AnswerAttemptTracker.applyDebt(debt, first);
        if (first == AnswerAttemptTracker.Outcome.RECORD_WRONG) {
            wrongCount++;
        }

        AnswerAttemptTracker.Outcome second = tracker.onAnswer(false);
        debt = AnswerAttemptTracker.applyDebt(debt, second);
        if (second == AnswerAttemptTracker.Outcome.RECORD_WRONG) {
            wrongCount++;
        }

        assertEquals(AnswerAttemptTracker.Outcome.RECORD_WRONG, first);
        assertEquals(AnswerAttemptTracker.Outcome.IGNORE_WRONG, second);
        assertEquals("Повторная ошибка на той же карточке не пишется в БД", 1, wrongCount);
        assertEquals(2, debt);
    }

    @Test
    public void cleanCorrectDecrementsDebtUntilZero() {
        AnswerAttemptTracker tracker = new AnswerAttemptTracker();
        int debt = 2;

        AnswerAttemptTracker.Outcome first = tracker.onAnswer(true);
        assertEquals(AnswerAttemptTracker.Outcome.RECORD_CORRECT, first);
        debt = AnswerAttemptTracker.applyDebt(debt, first);
        assertEquals(1, debt);

        tracker.reset();
        AnswerAttemptTracker.Outcome second = tracker.onAnswer(true);
        assertEquals(AnswerAttemptTracker.Outcome.RECORD_CORRECT, second);
        debt = AnswerAttemptTracker.applyDebt(debt, second);
        assertEquals(0, debt);

        tracker.reset();
        AnswerAttemptTracker.Outcome third = tracker.onAnswer(true);
        debt = AnswerAttemptTracker.applyDebt(debt, third);
        assertEquals("Долг не должен уходить в минус", 0, debt);
    }

    @Test
    public void resetAllowsRecordingNextAttemptAgain() {
        AnswerAttemptTracker tracker = new AnswerAttemptTracker();
        int debt = 0;

        AnswerAttemptTracker.Outcome wrong = tracker.onAnswer(false);
        debt = AnswerAttemptTracker.applyDebt(debt, wrong);
        assertEquals(2, debt);

        tracker.reset();
        AnswerAttemptTracker.Outcome correct = tracker.onAnswer(true);
        debt = AnswerAttemptTracker.applyDebt(debt, correct);

        assertEquals(AnswerAttemptTracker.Outcome.RECORD_CORRECT, correct);
        assertEquals(1, debt);
    }
}
