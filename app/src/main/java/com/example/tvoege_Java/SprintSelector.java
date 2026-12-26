package com.example.tvoege_Java;

import com.example.tvoege_Java.data.QuestionEntity;
import com.example.tvoege_Java.data.TaskStats;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Чистый отбор вопросов для «Спринта 15»: сначала активные ошибки,
 * затем непройденные вопросы самых слабых заданий, затем добор по приоритету.
 */
public final class SprintSelector {

    public static final int SPRINT_SIZE = 15;

    private SprintSelector() {
    }

    public static List<QuestionEntity> selectSprintQuestions(
            List<QuestionEntity> allPrioritized,
            List<TaskStats> allStats,
            int limit) {
        if (allPrioritized == null || allPrioritized.isEmpty() || limit <= 0) {
            return Collections.emptyList();
        }
        int target = Math.min(limit, allPrioritized.size());
        List<Integer> rankedTaskIds = rankTaskIds(allPrioritized, allStats);
        List<QuestionEntity> result = new ArrayList<>(target);
        Set<Integer> selectedIds = new HashSet<>();

        int mistakeQuota = Math.max(1, target / 2);
        int mistakesTaken = 0;
        for (QuestionEntity question : allPrioritized) {
            if (mistakesTaken >= mistakeQuota || result.size() >= target) {
                break;
            }
            if (question != null && question.mistakeDebt > 0 && selectedIds.add(question.id)) {
                result.add(question);
                mistakesTaken++;
            }
        }

        for (Integer taskId : rankedTaskIds) {
            if (result.size() >= target) {
                break;
            }
            for (QuestionEntity question : allPrioritized) {
                if (result.size() >= target) {
                    break;
                }
                if (question != null
                        && question.taskId == taskId
                        && question.correctCount == 0
                        && selectedIds.add(question.id)) {
                    result.add(question);
                }
            }
        }

        for (QuestionEntity question : allPrioritized) {
            if (result.size() >= target) {
                break;
            }
            if (question != null && selectedIds.add(question.id)) {
                result.add(question);
            }
        }
        return result;
    }

    private static List<Integer> rankTaskIds(
            List<QuestionEntity> allPrioritized,
            List<TaskStats> allStats) {
        List<TaskStats> answered = new ArrayList<>();
        List<TaskStats> unstarted = new ArrayList<>();
        Set<Integer> seenStats = new HashSet<>();
        if (allStats != null) {
            for (TaskStats stats : allStats) {
                if (stats == null || !seenStats.add(stats.taskId)) {
                    continue;
                }
                if (stats.hasAnswers()) {
                    answered.add(stats);
                } else {
                    unstarted.add(stats);
                }
            }
        }

        answered.sort(Comparator
                .comparingInt(TaskStats::getAccuracyPercent)
                .thenComparing((first, second) ->
                        Integer.compare(second.mistakesCount, first.mistakesCount))
                .thenComparingInt(stats -> stats.taskId));
        unstarted.sort(Comparator.comparingInt(stats -> stats.taskId));

        LinkedHashSet<Integer> ordered = new LinkedHashSet<>();
        for (TaskStats stats : answered) {
            ordered.add(stats.taskId);
        }
        for (TaskStats stats : unstarted) {
            ordered.add(stats.taskId);
        }
        for (QuestionEntity question : allPrioritized) {
            if (question != null) {
                ordered.add(question.taskId);
            }
        }
        return new ArrayList<>(ordered);
    }
}
