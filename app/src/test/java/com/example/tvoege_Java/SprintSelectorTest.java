package com.example.tvoege_Java;

import com.example.tvoege_Java.data.QuestionEntity;
import com.example.tvoege_Java.data.TaskStats;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Проверяет чистый отбор вопросов для «Спринта 15» без Android. */
public class SprintSelectorTest {

    @Test
    public void respectsLimitAndReturnsUniqueQuestions() {
        List<QuestionEntity> all = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            all.add(question(i, 1, 1, 0));
        }
        List<TaskStats> stats = Collections.singletonList(stats(1, 10, 0, 0));

        List<QuestionEntity> sprint = SprintSelector.selectSprintQuestions(
                all, stats, SprintSelector.SPRINT_SIZE);
        assertEquals(15, sprint.size());
        assertEquals(15, uniqueIds(sprint).size());

        List<QuestionEntity> small = SprintSelector.selectSprintQuestions(all, stats, 5);
        assertEquals(5, small.size());
        assertEquals(5, uniqueIds(small).size());

        List<QuestionEntity> allQuestions = SprintSelector.selectSprintQuestions(all, stats, 100);
        assertEquals(20, allQuestions.size());
        assertTrue(SprintSelector.selectSprintQuestions(all, stats, 0).isEmpty());
        assertTrue(SprintSelector.selectSprintQuestions(null, stats, 15).isEmpty());
    }

    @Test
    public void mistakesComeFirstInPrioritizedOrder() {
        List<QuestionEntity> all = new ArrayList<>();
        all.add(question(1, 1, 2, 0));
        all.add(question(2, 2, 1, 2));
        all.add(question(3, 1, 3, 0));
        all.add(question(4, 1, 2, 1));
        all.add(question(5, 3, 0, 2));
        for (int id = 6; id <= 20; id++) {
            all.add(question(id, 4, 2, 0));
        }
        List<TaskStats> stats = Arrays.asList(
                stats(1, 5, 1, 1),
                stats(2, 2, 3, 2),
                stats(3, 0, 0, 0),
                stats(4, 10, 0, 0));

        List<QuestionEntity> sprint = SprintSelector.selectSprintQuestions(
                all, stats, SprintSelector.SPRINT_SIZE);

        assertEquals(15, sprint.size());
        assertEquals(Arrays.asList(2, 4, 5), Arrays.asList(
                sprint.get(0).id, sprint.get(1).id, sprint.get(2).id));
    }

    @Test
    public void unmasteredQuestionsComeFromWeakestTasksFirst() {
        List<QuestionEntity> all = Arrays.asList(
                question(1, 1, 0, 0),
                question(2, 2, 0, 0),
                question(3, 3, 0, 0),
                question(4, 2, 0, 0));
        TaskStats weak = stats(2, 1, 4, 4);
        TaskStats strong = stats(1, 4, 1, 1);
        TaskStats unstarted = new TaskStats();
        unstarted.taskId = 3;
        unstarted.totalCount = 2;

        List<QuestionEntity> sprint = SprintSelector.selectSprintQuestions(
                all, Arrays.asList(strong, weak, unstarted), SprintSelector.SPRINT_SIZE);

        assertEquals(4, sprint.size());
        assertEquals(Arrays.asList(2, 4, 1, 3), Arrays.asList(
                sprint.get(0).id, sprint.get(1).id, sprint.get(2).id, sprint.get(3).id));
    }

    @Test
    public void equalAccuracyTieBreaksByMoreMistakes() {
        List<QuestionEntity> all = Arrays.asList(
                question(1, 1, 0, 0),
                question(2, 2, 0, 0));
        TaskStats first = stats(1, 1, 1, 1);
        TaskStats second = stats(2, 1, 1, 5);

        List<QuestionEntity> sprint = SprintSelector.selectSprintQuestions(
                all, Arrays.asList(first, second), SprintSelector.SPRINT_SIZE);

        assertEquals(2, sprint.size());
        assertEquals(2, sprint.get(0).id);
        assertEquals(1, sprint.get(1).id);
    }

    @Test
    public void smallDatabaseReturnsAllAvailableQuestions() {
        List<QuestionEntity> all = Arrays.asList(
                question(1, 1, 0, 2),
                question(2, 1, 0, 0),
                question(3, 2, 1, 0),
                question(4, 2, 2, 0));

        List<QuestionEntity> sprint = SprintSelector.selectSprintQuestions(
                all, null, SprintSelector.SPRINT_SIZE);

        assertEquals(4, sprint.size());
        assertEquals(4, uniqueIds(sprint).size());
    }

    @Test
    public void mistakeQuotaLeavesRoomForWeakTaskQuestions() {
        List<QuestionEntity> all = new ArrayList<>();
        for (int id = 1; id <= 10; id++) {
            all.add(question(id, 1, 1, 2));
        }
        for (int id = 11; id <= 18; id++) {
            all.add(question(id, 2, 0, 0));
        }
        List<TaskStats> stats = Arrays.asList(
                stats(1, 10, 0, 10),
                stats(2, 0, 0, 0));

        List<QuestionEntity> sprint = SprintSelector.selectSprintQuestions(
                all, stats, SprintSelector.SPRINT_SIZE);

        assertEquals(15, sprint.size());
        assertEquals(1, sprint.get(0).id);
        assertEquals(7, sprint.get(6).id);
        assertEquals(11, sprint.get(7).id);
    }

    private List<Integer> uniqueIds(List<QuestionEntity> questions) {
        Set<Integer> ids = new HashSet<>();
        List<Integer> ordered = new ArrayList<>();
        for (QuestionEntity question : questions) {
            if (ids.add(question.id)) {
                ordered.add(question.id);
            }
        }
        return ordered;
    }

    private static QuestionEntity question(int id, int taskId, int correctCount, int debt) {
        QuestionEntity question = new QuestionEntity(
                id, taskId, "вопрос " + id, "правило", "верно",
                Collections.singletonList("неверно"));
        question.correctCount = correctCount;
        question.mistakeDebt = debt;
        return question;
    }

    private static TaskStats stats(int taskId, int correct, int wrong, int mistakes) {
        TaskStats stats = new TaskStats();
        stats.taskId = taskId;
        stats.totalCorrect = correct;
        stats.totalWrong = wrong;
        stats.totalCount = correct + wrong;
        stats.mistakesCount = mistakes;
        return stats;
    }
}
