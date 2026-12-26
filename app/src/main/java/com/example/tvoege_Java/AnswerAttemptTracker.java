package com.example.tvoege_Java;

/**
 * Отслеживает попытку ответа на текущую карточку вопроса.
 *
 * <p>После первой ошибки на карточке повторные ошибки не должны повторно
 * штрафовать статистику, а правильный ответ, нажатый только чтобы перейти
 * дальше после показанного правила, не должен засчитываться как успех.
 */
final class AnswerAttemptTracker {

    /** Сколько правильных ответов подряд нужно, чтобы вопрос ушёл из работы над ошибками. */
    static final int MISTAKE_DEBT_ON_ERROR = 2;

    enum Outcome {
        /** Засчитать правильный ответ в статистике и уменьшить долг. */
        RECORD_CORRECT,
        /** Засчитать ошибку в статистике и выставить долг. */
        RECORD_WRONG,
        /** Карточка уже была провалена: просто перейти дальше без записи в БД. */
        ADVANCE_ONLY,
        /** Ошибка на уже проваленной карточке: ничего не записывать. */
        IGNORE_WRONG
    }

    private boolean failed;

    Outcome onAnswer(boolean isCorrect) {
        if (isCorrect) {
            return failed ? Outcome.ADVANCE_ONLY : Outcome.RECORD_CORRECT;
        }
        if (failed) {
            return Outcome.IGNORE_WRONG;
        }
        failed = true;
        return Outcome.RECORD_WRONG;
    }

    void reset() {
        failed = false;
    }

    boolean hasFailed() {
        return failed;
    }

    /** Применяет изменение «долга» к значению в памяти только для записываемых исходов. */
    static int applyDebt(int currentDebt, Outcome outcome) {
        if (outcome == Outcome.RECORD_WRONG) {
            return MISTAKE_DEBT_ON_ERROR;
        }
        if (outcome == Outcome.RECORD_CORRECT) {
            return Math.max(0, currentDebt - 1);
        }
        return currentDebt;
    }
}
