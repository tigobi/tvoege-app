package com.example.tvoege_Java;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.tvoege_Java.data.QuestionEntity;
import com.example.tvoege_Java.data.QuestionRepository;
import com.example.tvoege_Java.data.TaskStats;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Хранит состояние тренировки: текущее задание, список вопросов, индекс текущего вопроса
 * и перемешанные варианты ответа. Живёт дольше Activity, поэтому поворот экрана
 * не сбрасывает прогресс и не перезапрашивает базу данных.
 */
public class TaskViewModel extends AndroidViewModel {

    /** Режим тренировки: все вопросы задания, только ошибки или спринт по слабым местам. */
    public enum Mode { ALL, MISTAKES, SPRINT }

    /** Итог завершённого спринта: чистые ответы с первой попытки и всего вопросов. */
    public static final class SprintResult {
        public final int correct;
        public final int total;

        public SprintResult(int correct, int total) {
            this.correct = correct;
            this.total = total;
        }
    }

    /** Псевдозадание «Микс»: вопросы всех заданий вперемешку. */
    public static final int TASK_ID_MIX = -1;

    private final QuestionRepository repository;
    private final AnswerAttemptTracker attemptTracker = new AnswerAttemptTracker();
    private final DailyProgressStore dailyProgressStore;
    private DailyProgressTracker.Snapshot savedDailyProgress;
    private final MutableLiveData<DailyProgressTracker.Snapshot> dailyProgress =
            new MutableLiveData<>(DailyProgressTracker.Snapshot.empty());
    private final MutableLiveData<Boolean> dailyGoalReachedEvent =
            new MutableLiveData<>(false);

    private final MutableLiveData<Integer> currentTaskId = new MutableLiveData<>();
    private final MutableLiveData<List<QuestionEntity>> questions =
            new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Integer> currentIndex = new MutableLiveData<>(0);
    private final MutableLiveData<List<String>> currentOptions =
            new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(true);
    private final MutableLiveData<List<Integer>> availableTaskIds =
            new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> mistakesMode = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> mistakesCompleted = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> sprintMode = new MutableLiveData<>(false);
    private final MutableLiveData<SprintResult> sprintFinishedEvent = new MutableLiveData<>();
    private final MutableLiveData<TaskStats> currentTaskStats = new MutableLiveData<>();
    private final MutableLiveData<List<TaskStats>> allTasksStats =
            new MutableLiveData<>(Collections.emptyList());

    /** Задание, для которого уже запущена загрузка (защищает от повторного запроса при повороте). */
    private int requestedTaskId = Integer.MIN_VALUE;
    private Mode requestedMode = Mode.ALL;
    private int initialTaskId = Integer.MIN_VALUE;
    private int sprintCorrect;
    private int sprintTotal;
    private boolean sprintCompleted;
    private int sprintRequestId;

    public TaskViewModel(@NonNull Application application) {
        super(application);
        repository = new QuestionRepository(application);
        dailyProgressStore = new DailyProgressStore(application);
        savedDailyProgress = dailyProgressStore.load();
        dailyProgress.setValue(DailyProgressTracker.viewForDay(
                savedDailyProgress, DailyProgressTracker.todayEpochDay()));
        repository.getTaskIds(taskIds -> {
            List<Integer> safeTaskIds = taskIds == null
                    ? Collections.emptyList()
                    : taskIds;
            availableTaskIds.setValue(safeTaskIds);
            if (safeTaskIds.isEmpty()) {
                loading.setValue(false);
            } else {
                ensureSessionStarted();
            }
        });
    }

    public LiveData<Integer> getCurrentTaskId() {
        return currentTaskId;
    }

    public LiveData<List<QuestionEntity>> getQuestions() {
        return questions;
    }

    public LiveData<Integer> getCurrentIndex() {
        return currentIndex;
    }

    public LiveData<List<String>> getCurrentOptions() {
        return currentOptions;
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<List<Integer>> getAvailableTaskIds() {
        return availableTaskIds;
    }

    public LiveData<Boolean> getMistakesMode() {
        return mistakesMode;
    }

    /** true, когда в режиме ошибок не осталось ни одного вопроса. */
    public LiveData<Boolean> getMistakesCompleted() {
        return mistakesCompleted;
    }

    /** true, пока активен режим «Спринт 15». */
    public LiveData<Boolean> getSprintMode() {
        return sprintMode;
    }

    /** Разовое событие завершения спринта. */
    public LiveData<SprintResult> getSprintFinishedEvent() {
        return sprintFinishedEvent;
    }

    /** Помечает событие завершения спринта обработанным. */
    public void consumeSprintFinishedEvent() {
        sprintFinishedEvent.setValue(null);
    }

    /** Статистика по текущему заданию. */
    public LiveData<TaskStats> getCurrentTaskStats() {
        return currentTaskStats;
    }

    /** Статистика по всем заданиям из БД (для экрана сводки). */
    public LiveData<List<TaskStats>> getAllTasksStats() {
        return allTasksStats;
    }

    /** Текущий прогресс дневной цели и серии для экрана статистики. */
    public LiveData<DailyProgressTracker.Snapshot> getDailyProgress() {
        return dailyProgress;
    }

    /** Разовое событие: дневная цель только что достигнута. */
    public LiveData<Boolean> getDailyGoalReachedEvent() {
        return dailyGoalReachedEvent;
    }

    /** Помечает событие достижения цели обработанным. */
    public void consumeDailyGoalEvent() {
        dailyGoalReachedEvent.setValue(false);
    }

    /** Обновляет отображаемый прогресс дня (например, при открытии сводки после полуночи). */
    public void refreshDailyProgressForToday() {
        dailyProgress.setValue(DailyProgressTracker.viewForDay(
                savedDailyProgress, DailyProgressTracker.todayEpochDay()));
    }

    /**
     * Запускает тренировку с заданием по умолчанию, если сессия ещё не создана.
     * При пересоздании Activity состояние уже есть, поэтому повторной загрузки не будет.
     *
     * @param initialTaskId желаемое задание, {@link #TASK_ID_MIX} для микса
     *                      или значение, которого нет в БД, чтобы взять первое задание
     */
    public void startTask(int initialTaskId) {
        this.initialTaskId = initialTaskId;
        ensureSessionStarted();
    }

    private void ensureSessionStarted() {
        if (currentTaskId.getValue() != null) {
            return;
        }
        List<Integer> taskIds = availableTaskIds.getValue();
        if (taskIds == null || taskIds.isEmpty()) {
            return;
        }
        int taskId = taskIds.contains(initialTaskId) || initialTaskId == TASK_ID_MIX
                ? initialTaskId
                : taskIds.get(0);
        selectTask(taskId);
    }

    /** Переключает задание внутри текущей сессии и выходит из режима работы над ошибками. */
    public void selectTask(int taskId) {
        startSession(taskId, Mode.ALL);
    }

    /** Включает режим «Работа над ошибками» для текущего задания. */
    public void selectMistakes() {
        Integer taskId = currentTaskId.getValue();
        if (taskId == null) {
            return;
        }
        startSession(taskId, Mode.MISTAKES);
    }

    /** Переключает режим «Работа над ошибками»: включает его или возвращает все вопросы. */
    public void toggleMistakesMode() {
        Integer taskId = currentTaskId.getValue();
        if (taskId == null) {
            return;
        }
        if (Boolean.TRUE.equals(mistakesMode.getValue())) {
            selectTask(taskId);
        } else {
            selectMistakes();
        }
    }

    /** Запускает спринт из 15 вопросов по слабым местам и активным ошибкам. */
    public void startSprint() {
        requestedTaskId = TASK_ID_MIX;
        requestedMode = Mode.SPRINT;
        currentTaskId.setValue(TASK_ID_MIX);
        mistakesMode.setValue(false);
        mistakesCompleted.setValue(false);
        sprintMode.setValue(true);
        currentTaskStats.setValue(null);
        sprintCorrect = 0;
        sprintTotal = 0;
        sprintCompleted = false;
        attemptTracker.reset();
        loadSprintQuestions();
        loadCurrentTaskStats(TASK_ID_MIX);
        refreshAllTasksStats();
    }

    private void startSession(int taskId, Mode mode) {
        if (requestedTaskId == taskId && requestedMode == mode) {
            return;
        }
        requestedTaskId = taskId;
        requestedMode = mode;
        sprintRequestId++;
        sprintMode.setValue(false);
        sprintCorrect = 0;
        sprintTotal = 0;
        sprintCompleted = false;
        Integer activeTaskId = currentTaskId.getValue();
        if (activeTaskId == null || activeTaskId != taskId) {
            currentTaskStats.setValue(null);
        }
        currentTaskId.setValue(taskId);
        mistakesMode.setValue(mode == Mode.MISTAKES);
        mistakesCompleted.setValue(false);
        attemptTracker.reset();
        loadQuestions(taskId, mode);
        loadCurrentTaskStats(taskId);
        refreshAllTasksStats();
    }

    public QuestionEntity getCurrentQuestion() {
        List<QuestionEntity> list = questions.getValue();
        Integer index = currentIndex.getValue();
        if (list == null || list.isEmpty() || index == null || index >= list.size()) {
            return null;
        }
        return list.get(index);
    }

    public void recordAnswer(boolean isCorrect) {
        QuestionEntity question = getCurrentQuestion();
        if (question == null) {
            return;
        }
        AnswerAttemptTracker.Outcome outcome = attemptTracker.onAnswer(isCorrect);
        if (outcome == AnswerAttemptTracker.Outcome.ADVANCE_ONLY
                || outcome == AnswerAttemptTracker.Outcome.IGNORE_WRONG) {
            return;
        }
        if (outcome == AnswerAttemptTracker.Outcome.RECORD_CORRECT
                && Boolean.TRUE.equals(sprintMode.getValue())) {
            sprintCorrect++;
        }
        // Держим «долг» в памяти синхронно с БД, чтобы список ошибок
        // и подсказка о долге обновлялись сразу после ответа.
        recordDailyProgress();
        question.mistakeDebt = AnswerAttemptTracker.applyDebt(question.mistakeDebt, outcome);
        repository.recordAnswer(question.id,
                outcome == AnswerAttemptTracker.Outcome.RECORD_CORRECT);
        Integer activeTaskId = currentTaskId.getValue();
        // В режиме «Микс» статистика пересчитывается сразу по всей базе,
        // а не по заданию отвеченного вопроса.
        loadCurrentTaskStats(activeTaskId == null ? question.taskId : activeTaskId);
        refreshAllTasksStats();
    }

    /** Перечитывает статистику по текущему заданию (например, при открытии сводки). */
    public void refreshCurrentTaskStats() {
        Integer taskId = currentTaskId.getValue();
        if (taskId != null) {
            loadCurrentTaskStats(taskId);
        }
    }

    /** Перечитывает статистику по всем заданиям. */
    public void refreshAllTasksStats() {
        repository.getAllTasksStats(allTasksStats::setValue);
    }

    /** Учитывает зачтённую попытку в дневной цели и серии. */
    private void recordDailyProgress() {
        long today = DailyProgressTracker.todayEpochDay();
        DailyProgressTracker.Result result =
                DailyProgressTracker.recordCleanAnswer(savedDailyProgress, today);
        savedDailyProgress = result.snapshot;
        dailyProgressStore.save(savedDailyProgress);
        dailyProgress.setValue(DailyProgressTracker.viewForDay(savedDailyProgress, today));
        if (result.goalJustReached) {
            dailyGoalReachedEvent.setValue(true);
        }
    }

    /**
     * Сбрасывает весь прогресс ответов и перезагружает текущий список вопросов,
     * чтобы режим «Работа над ошибками» сразу опустел.
     */
    public void resetStatistics() {
        dailyProgressStore.reset();
        savedDailyProgress = DailyProgressTracker.Snapshot.empty();
        dailyProgress.setValue(DailyProgressTracker.Snapshot.empty());
        dailyGoalReachedEvent.setValue(false);
        repository.resetAllStats(ignored -> {
            Integer taskId = currentTaskId.getValue();
            if (taskId == null) {
                return;
            }
            if (requestedMode == Mode.SPRINT) {
                startSprint();
                return;
            }
            loadQuestions(taskId, requestedMode);
            loadCurrentTaskStats(taskId);
            refreshAllTasksStats();
        });
    }

    private void loadCurrentTaskStats(int taskId) {
        repository.getTaskStats(taskId, stats -> {
            Integer current = currentTaskId.getValue();
            if (current != null && current == taskId) {
                currentTaskStats.setValue(stats);
            }
        });
    }

    public void nextQuestion() {
        attemptTracker.reset();
        List<QuestionEntity> list = questions.getValue();
        if (list == null || list.isEmpty()) {
            return;
        }
        int index = currentIndex.getValue() == null ? 0 : currentIndex.getValue();
        if (index < 0 || index >= list.size()) {
            index = 0;
        }

        if (Boolean.TRUE.equals(sprintMode.getValue())) {
            if (sprintCompleted) {
                return;
            }
            int next = index + 1;
            if (next >= list.size()) {
                sprintCompleted = true;
                sprintTotal = list.size();
                sprintFinishedEvent.setValue(new SprintResult(sprintCorrect, sprintTotal));
                return;
            }
            currentIndex.setValue(next);
            updateOptions(list, next);
            return;
        }

        if (Boolean.TRUE.equals(mistakesMode.getValue())
                && list.get(index).mistakeDebt <= 0) {
            removeCurrentMistake(list, index);
            return;
        }

        int next = (index + 1) % list.size();
        currentIndex.setValue(next);
        updateOptions(list, next);
    }

    /**
     * Убирает отработанный вопрос из списка ошибок. Индекс остаётся на месте,
     * потому что следующий вопрос сдвигается на его позицию.
     */
    private void removeCurrentMistake(List<QuestionEntity> list, int index) {
        attemptTracker.reset();
        List<QuestionEntity> updated = new ArrayList<>(list);
        updated.remove(index);

        if (updated.isEmpty()) {
            questions.setValue(updated);
            currentIndex.setValue(0);
            currentOptions.setValue(Collections.emptyList());
            mistakesCompleted.setValue(true);
            return;
        }

        int next = index >= updated.size() ? 0 : index;
        currentIndex.setValue(next);
        questions.setValue(updated);
        updateOptions(updated, next);
    }

    private void loadQuestions(int taskId, Mode mode) {
        loading.setValue(true);
        QuestionRepository.Callback<List<QuestionEntity>> callback = loaded -> {
            if (requestedTaskId != taskId || requestedMode != mode) {
                return;
            }
            attemptTracker.reset();
            List<QuestionEntity> safeList = loaded == null ? Collections.emptyList() : loaded;
            questions.setValue(safeList);
            currentIndex.setValue(0);
            if (safeList.isEmpty()) {
                // При пустом списке сначала выключаем загрузку, чтобы не очищать
                // варианты ответа, пока индикатор ещё показан.
                loading.setValue(false);
                updateOptions(safeList, 0);
            } else {
                updateOptions(safeList, 0);
                loading.setValue(false);
            }
        };
        if (mode == Mode.MISTAKES) {
            repository.getMistakesForTask(taskId, callback);
        } else {
            repository.getQuestionsForTask(taskId, callback);
        }
    }

    private void loadSprintQuestions() {
        loading.setValue(true);
        final int requestId = ++sprintRequestId;
        repository.getSprintQuestions(SprintSelector.SPRINT_SIZE, loaded -> {
            if (requestId != sprintRequestId || requestedMode != Mode.SPRINT) {
                return;
            }
            attemptTracker.reset();
            List<QuestionEntity> safeList = loaded == null
                    ? Collections.emptyList()
                    : loaded;
            sprintCorrect = 0;
            sprintTotal = safeList.size();
            sprintCompleted = false;
            questions.setValue(safeList);
            currentIndex.setValue(0);
            if (safeList.isEmpty()) {
                loading.setValue(false);
                updateOptions(safeList, 0);
            } else {
                updateOptions(safeList, 0);
                loading.setValue(false);
            }
        });
    }

    private void updateOptions(List<QuestionEntity> list, int index) {
        if (list.isEmpty() || index < 0 || index >= list.size()) {
            currentOptions.setValue(Collections.emptyList());
            return;
        }
        List<String> options = new ArrayList<>(list.get(index).getAllOptions());
        Collections.shuffle(options);
        currentOptions.setValue(options);
    }
}
