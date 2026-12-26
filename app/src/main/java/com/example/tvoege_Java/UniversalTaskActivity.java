package com.example.tvoege_Java;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.lifecycle.ViewModelProvider;

import com.example.tvoege_Java.data.QuestionEntity;
import com.example.tvoege_Java.data.TaskStats;
import com.example.tvoege_Java.databinding.ActivityUniversalTaskBinding;
import com.example.tvoege_Java.databinding.DialogStatisticsBinding;
import com.example.tvoege_Java.databinding.ItemTaskButtonBinding;
import com.example.tvoege_Java.databinding.ItemTaskStatsBinding;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Единственный экран тренировки: переключение заданий происходит внутри этой Activity,
 * а состояние сессии хранится в {@link TaskViewModel}. Список доступных заданий
 * берётся из БД, поэтому новые задания появляются без правок кода.
 */
public class UniversalTaskActivity extends AppCompatActivity {

    private static final String EXTRA_TASK_ID = "EXTRA_TASK_ID";
    private static final int NO_TASK_ID = Integer.MIN_VALUE;

    private ActivityUniversalTaskBinding binding;
    private TaskViewModel viewModel;
    private GestureDetector gestureDetector;
    private MaterialButton[] answerButtons;
    private final Map<Integer, MaterialButton> taskButtons = new LinkedHashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private BottomSheetDialog statsSheet;
    private DialogStatisticsBinding statsSheetBinding;
    private AlertDialog ruleDialog;
    private AlertDialog resetDialog;
    private AlertDialog sprintDialog;
    private TaskStats currentStats;
    private boolean mistakesModeActive;
    private boolean ignoreSwipe;
    private final int[] taskButtonsLocation = new int[2];
    private String lastQuestionRenderKey;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(ThemePreferences.getSavedMode(this));
        super.onCreate(savedInstanceState);
        binding = ActivityUniversalTaskBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        answerButtons = new MaterialButton[]{
                binding.btnAnswer1,
                binding.btnAnswer2,
                binding.btnAnswer3,
                binding.btnAnswer4
        };

        viewModel = new ViewModelProvider(this).get(TaskViewModel.class);

        setupListeners();
        setupGestureDetector();
        observeViewModel();

        viewModel.startTask(getIntent().getIntExtra(EXTRA_TASK_ID, NO_TASK_ID));
    }

    private void setupListeners() {
        binding.btnRule.setOnClickListener(v -> showRule());
        binding.btnFeedback.setOnClickListener(v -> {
            try {
                startActivity(new Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://forms.yandex.ru/u/69a46131eb61465caad99bec")));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, R.string.toast_feedback_unavailable,
                        Toast.LENGTH_SHORT).show();
            }
        });
        binding.btnStats.setOnClickListener(v -> showStatistics());
        binding.tvLogo.setOnClickListener(v ->
                Toast.makeText(this, R.string.toast_author, Toast.LENGTH_SHORT).show());
        binding.btnMistakes.setOnClickListener(v -> {
            mainHandler.removeCallbacksAndMessages(null);
            viewModel.toggleMistakesMode();
        });

        for (MaterialButton button : answerButtons) {
            button.setOnClickListener(v -> handleAnswer(button));
        }
    }

    private void setupGestureDetector() {
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onFling(@NonNull MotionEvent e1, @NonNull MotionEvent e2,
                                   float velocityX, float velocityY) {
                if (statsSheet != null && statsSheet.isShowing()) {
                    return false;
                }
                float diffX = e2.getX() - e1.getX();
                float diffY = e2.getY() - e1.getY();
                if (Math.abs(diffX) > Math.abs(diffY)
                        && Math.abs(diffX) > dp(60)
                        && Math.abs(velocityX) > dp(100)) {
                    navigateToTaskByOffset(diffX < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
    }

    private void observeViewModel() {
        viewModel.getAvailableTaskIds().observe(this, this::renderTaskButtons);

        viewModel.getCurrentTaskId().observe(this, taskId -> {
            highlightCurrentTask(taskId);
            renderQuestionLabel();
        });

        viewModel.getMistakesMode().observe(this, this::renderMistakesState);
        viewModel.getSprintMode().observe(this, sprint -> renderCurrentQuestion());

        viewModel.getMistakesCompleted().observe(this, completed -> renderCurrentQuestion());

        viewModel.getQuestions().observe(this, questions -> renderCurrentQuestion());
        viewModel.getCurrentIndex().observe(this, index -> renderCurrentQuestion());
        viewModel.getLoading().observe(this, loading -> {
            renderCurrentQuestion();
            renderOptions(viewModel.getCurrentOptions().getValue());
        });
        viewModel.getCurrentOptions().observe(this, this::renderOptions);

        viewModel.getCurrentTaskStats().observe(this, this::renderCurrentTaskStats);
        viewModel.getDailyProgress().observe(this, this::renderDailyProgress);
        viewModel.getDailyGoalReachedEvent().observe(this, reached -> {
            if (Boolean.TRUE.equals(reached)) {
                Toast.makeText(this, R.string.toast_daily_goal_reached,
                        Toast.LENGTH_SHORT).show();
                viewModel.consumeDailyGoalEvent();
            }
        });
        viewModel.getSprintFinishedEvent().observe(this, result -> {
            if (result != null) {
                showSprintFinishedDialog(result);
                viewModel.consumeSprintFinishedEvent();
            }
        });
        viewModel.getAllTasksStats().observe(this, stats -> {
            if (statsSheetBinding != null) {
                renderStatistics(stats);
            }
        });
    }

    private void navigateTo(int taskId) {
        Integer current = viewModel.getCurrentTaskId().getValue();
        boolean isMistakes = Boolean.TRUE.equals(viewModel.getMistakesMode().getValue());
        boolean isSprint = Boolean.TRUE.equals(viewModel.getSprintMode().getValue());
        if (current != null && current == taskId && !isMistakes && !isSprint) {
            return;
        }
        mainHandler.removeCallbacksAndMessages(null);
        viewModel.selectTask(taskId);
    }

    private void navigateToTaskByOffset(int offset) {
        List<Integer> taskIds = navigationTaskIds();
        Integer current = viewModel.getCurrentTaskId().getValue();
        if (current == null) {
            return;
        }
        int currentPosition = taskIds.indexOf(current);
        int nextPosition = currentPosition + offset;
        if (currentPosition < 0 || nextPosition < 0 || nextPosition >= taskIds.size()) {
            return;
        }
        navigateTo(taskIds.get(nextPosition));
    }

    /** Порядок вкладок: «Микс» всегда первая, дальше задания из БД по возрастанию. */
    private List<Integer> navigationTaskIds() {
        return navigationTaskIds(viewModel.getAvailableTaskIds().getValue());
    }

    private List<Integer> navigationTaskIds(List<Integer> taskIds) {
        List<Integer> navigation = new ArrayList<>();
        navigation.add(TaskViewModel.TASK_ID_MIX);
        if (taskIds != null) {
            navigation.addAll(taskIds);
        }
        return navigation;
    }

    private void renderTaskButtons(List<Integer> taskIds) {
        binding.taskButtonsContainer.removeAllViews();
        taskButtons.clear();
        if (taskIds == null || taskIds.isEmpty()) {
            return;
        }

        List<Integer> navigation = navigationTaskIds(taskIds);
        for (int i = 0; i < navigation.size(); i++) {
            int taskId = navigation.get(i);
            ItemTaskButtonBinding item = ItemTaskButtonBinding.inflate(
                    getLayoutInflater(), binding.taskButtonsContainer, false);
            MaterialButton button = item.getRoot();
            button.setText(taskId == TaskViewModel.TASK_ID_MIX
                    ? getString(R.string.task_mix)
                    : String.valueOf(taskId));

            ViewGroup.MarginLayoutParams params =
                    (ViewGroup.MarginLayoutParams) button.getLayoutParams();
            params.setMarginEnd(i == navigation.size() - 1 ? 0 : dp(8));
            button.setLayoutParams(params);

            button.setOnClickListener(v -> navigateTo(taskId));
            binding.taskButtonsContainer.addView(button);
            taskButtons.put(taskId, button);
        }

        Integer current = viewModel.getCurrentTaskId().getValue();
        if (current != null) {
            highlightCurrentTask(current);
        }
    }

    private void highlightCurrentTask(int taskId) {
        for (Map.Entry<Integer, MaterialButton> entry : taskButtons.entrySet()) {
            applyTaskButtonState(entry.getValue(), entry.getKey() == taskId);
        }
        scrollToCurrentTask(taskId);
    }

    /** Плавно подкручивает панель заданий так, чтобы активная кнопка была видна. */
    private void scrollToCurrentTask(int taskId) {
        MaterialButton button = taskButtons.get(taskId);
        if (button == null) {
            return;
        }
        binding.taskButtonsScroll.post(() -> {
            int viewportWidth = binding.taskButtonsScroll.getWidth();
            int contentWidth = binding.taskButtonsContainer.getWidth();
            int target = button.getLeft() - (viewportWidth - button.getWidth()) / 2;
            int maxScroll = Math.max(0, contentWidth - viewportWidth);
            binding.taskButtonsScroll.smoothScrollTo(
                    Math.max(0, Math.min(target, maxScroll)), 0);
        });
    }

    private void applyTaskButtonState(MaterialButton button, boolean isCurrent) {
        if (isCurrent) {
            button.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.active_back)));
            button.setTextColor(getColor(R.color.active_text));
            button.setElevation(8f);
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.unActive_back)));
            button.setTextColor(getColor(R.color.unActive_text));
            button.setElevation(0f);
        }
    }

    private void renderMistakesState(Boolean isActive) {
        boolean active = Boolean.TRUE.equals(isActive);
        mistakesModeActive = active;
        int foreground = getColor(active ? R.color.active_text : R.color.unActive_text);
        binding.btnMistakes.setBackgroundTintList(ColorStateList.valueOf(getColor(
                active ? R.color.active_back : R.color.unActive_back)));
        binding.btnMistakes.setTextColor(foreground);
        binding.btnMistakes.setIconTint(ColorStateList.valueOf(foreground));
        renderMistakesLabel();
        renderQuestionLabel();
    }

    /** Показывает количество активных ошибок прямо на компактной кнопке режима отработки. */
    private void renderMistakesLabel() {
        int mistakes = currentStats == null ? 0 : currentStats.mistakesCount;
        binding.btnMistakes.setText(mistakes > 0 ? String.valueOf(mistakes) : "");
        if (mistakes > 0) {
            binding.btnMistakes.setIconPadding(dp(4));
            binding.btnMistakes.setPadding(dp(8), 0, dp(10), 0);
        } else {
            // Без текста иконка должна стоять строго по центру квадратной кнопки.
            binding.btnMistakes.setIconPadding(0);
            binding.btnMistakes.setPadding(dp(10), 0, dp(10), 0);
        }
        String state = getString(mistakesModeActive
                ? R.string.mistakes_state_on
                : R.string.mistakes_state_off);
        String count = mistakes > 0
                ? getString(R.string.mistakes_count_some, mistakes)
                : getString(R.string.mistakes_count_none);
        String action = getString(mistakesModeActive
                ? R.string.mistakes_action_disable
                : R.string.mistakes_action_enable);
        binding.btnMistakes.setContentDescription(getString(
                R.string.mistakes_content_description, state, count, action));
    }

    private void renderCurrentTaskStats(TaskStats stats) {
        currentStats = stats;
        renderMistakesLabel();
        renderQuestionLabel();
        renderCounter();
    }

    /** Счётчик под вкладками: освоенные вопросы или позиция в спринте. */
    private void renderCounter() {
        boolean sprint = Boolean.TRUE.equals(viewModel.getSprintMode().getValue());
        if (sprint) {
            boolean loading = Boolean.TRUE.equals(viewModel.getLoading().getValue());
            List<QuestionEntity> list = viewModel.getQuestions().getValue();
            int total = list == null ? 0 : list.size();
            if (loading || total <= 0) {
                binding.tvMasteredCounter.setVisibility(View.INVISIBLE);
                return;
            }
            Integer index = viewModel.getCurrentIndex().getValue();
            int position = Math.min(total, Math.max(0, index == null ? 0 : index) + 1);
            binding.tvMasteredCounter.setText(getString(
                    R.string.sprint_counter, position, total));
            binding.tvMasteredCounter.setVisibility(View.VISIBLE);
            return;
        }
        TaskStats stats = currentStats;
        if (stats == null || stats.totalCount <= 0) {
            binding.tvMasteredCounter.setVisibility(View.INVISIBLE);
            return;
        }
        binding.tvMasteredCounter.setText(getString(
                R.string.mastered_counter, stats.masteredCount, stats.totalCount));
        binding.tvMasteredCounter.setVisibility(View.VISIBLE);
    }

    private void handleAnswer(MaterialButton selectedButton) {
        QuestionEntity question = viewModel.getCurrentQuestion();
        if (question == null) {
            return;
        }

        setAnswerButtonsEnabled(false);
        boolean isCorrect = selectedButton.getText().toString().equals(question.correctAnswer);
        viewModel.recordAnswer(isCorrect);
        renderQuestionLabel();

        if (isCorrect) {
            selectedButton.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.green)));
            mainHandler.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    selectedButton.setBackgroundTintList(
                            ColorStateList.valueOf(getColor(R.color.answer_back)));
                }
                viewModel.nextQuestion();
            }, 400);
        } else {
            selectedButton.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.red)));
            selectedButton.startAnimation(AnimationUtils.loadAnimation(this, R.anim.shake));
            mainHandler.postDelayed(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                selectedButton.setBackgroundTintList(
                        ColorStateList.valueOf(getColor(R.color.answer_back)));
                setAnswerButtonsEnabled(true);
                showRule();
            }, 400);
        }
    }

    private void setAnswerButtonsEnabled(boolean enabled) {
        for (MaterialButton button : answerButtons) {
            button.setEnabled(enabled);
        }
    }

    private void renderCurrentQuestion() {
        QuestionEntity question = viewModel.getCurrentQuestion();
        boolean isLoading = Boolean.TRUE.equals(viewModel.getLoading().getValue());
        boolean showQuestion = question != null && !isLoading;
        binding.btnRule.setVisibility(showQuestion ? View.VISIBLE : View.GONE);
        renderQuestionLabel();
        renderCounter();
        if (!showQuestion) {
            if (isLoading) {
                String loadingText = getString(R.string.question_loading);
                renderQuestionText("empty:" + loadingText, loadingText, 22f);
                return;
            }
            boolean isMix = isMixTask();
            boolean isMistakes = Boolean.TRUE.equals(viewModel.getMistakesMode().getValue());
            String emptyText;
            if (isMistakes) {
                boolean completed = Boolean.TRUE.equals(
                        viewModel.getMistakesCompleted().getValue());
                if (isMix) {
                    emptyText = getString(completed
                            ? R.string.mistakes_empty_mix_completed
                            : R.string.mistakes_empty_mix_none);
                } else {
                    emptyText = getString(completed
                            ? R.string.mistakes_empty_task_completed
                            : R.string.mistakes_empty_task_none);
                }
            } else {
                emptyText = getString(R.string.questions_not_found);
            }
            renderQuestionText("empty:" + emptyText, emptyText, 22f);
            return;
        }

        renderQuestionText("question:" + question.id, question.text,
                questionTextSizeSp(question.text));
    }

    /** Чем длиннее формулировка, тем меньше кегль, чтобы текст оставался читаемым. */
    private float questionTextSizeSp(String text) {
        int length = text == null ? 0 : text.length();
        if (length <= 24) {
            return 34f;
        }
        if (length <= 55) {
            return 28f;
        }
        if (length <= 110) {
            return 24f;
        }
        return 20f;
    }

    /** Подпись над вопросом: номер задания в миксе и остаток долга в режиме ошибок. */
    private void renderQuestionLabel() {
        QuestionEntity question = viewModel.getCurrentQuestion();
        boolean isLoading = Boolean.TRUE.equals(viewModel.getLoading().getValue());
        if (question == null || isLoading) {
            binding.tvQuestionTaskLabel.setVisibility(View.GONE);
            return;
        }
        boolean isMix = isMixTask();
        boolean isSprint = Boolean.TRUE.equals(viewModel.getSprintMode().getValue());
        boolean isMistakes = Boolean.TRUE.equals(viewModel.getMistakesMode().getValue());
        String label;
        if (isSprint) {
            label = getString(R.string.question_task_label, question.taskId);
        } else if (isMistakes) {
            int debt = question.mistakeDebt;
            if (isMix) {
                label = debt > 0
                        ? getString(R.string.question_task_debt_label, question.taskId, debt)
                        : getString(R.string.question_task_debt_completed, question.taskId);
            } else {
                label = debt > 0
                        ? getString(R.string.question_debt_label, debt)
                        : getString(R.string.question_debt_completed);
            }
        } else if (isMix) {
            label = getString(R.string.question_task_label, question.taskId);
        } else {
            binding.tvQuestionTaskLabel.setVisibility(View.GONE);
            return;
        }
        binding.tvQuestionTaskLabel.setText(label);
        binding.tvQuestionTaskLabel.setVisibility(View.VISIBLE);
    }

    /** Обновляет текст вопроса и запускает анимацию только при смене отображаемого контента. */
    private void renderQuestionText(String renderKey, String text, float textSizeSp) {
        if (renderKey.equals(lastQuestionRenderKey)) {
            return;
        }
        lastQuestionRenderKey = renderKey;
        binding.tvQuestion.animate().cancel();
        binding.tvQuestion.setText(text);
        binding.tvQuestion.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        binding.questionScroll.scrollTo(0, 0);
        binding.tvQuestion.setAlpha(0f);
        binding.tvQuestion.animate().alpha(1f).setDuration(500).start();
    }

    private boolean isMixTask() {
        Integer taskId = viewModel.getCurrentTaskId().getValue();
        return taskId != null && taskId == TaskViewModel.TASK_ID_MIX;
    }

    private void renderOptions(List<String> options) {
        boolean loading = Boolean.TRUE.equals(viewModel.getLoading().getValue());
        int optionCount = options == null ? 0 : options.size();
        for (int i = 0; i < answerButtons.length; i++) {
            MaterialButton button = answerButtons[i];
            if (i < optionCount) {
                button.setText(options.get(i));
                button.setBackgroundTintList(
                        ColorStateList.valueOf(getColor(R.color.answer_back)));
                if (loading) {
                    // Во время загрузки сохраняем место и текст кнопок, но не даём нажать.
                    button.setVisibility(View.INVISIBLE);
                    button.setEnabled(false);
                } else {
                    button.setVisibility(View.VISIBLE);
                    button.setEnabled(true);
                }
            } else {
                if (!loading) {
                    button.setVisibility(View.GONE);
                }
                button.setEnabled(false);
            }
        }
    }

    private void showStatistics() {
        if (statsSheet != null && statsSheet.isShowing()) {
            return;
        }
        viewModel.refreshCurrentTaskStats();
        viewModel.refreshAllTasksStats();
        viewModel.refreshDailyProgressForToday();

        statsSheetBinding = DialogStatisticsBinding.inflate(getLayoutInflater());
        statsSheet = new BottomSheetDialog(this);
        statsSheet.setContentView(statsSheetBinding.getRoot());
        setupThemeToggle();
        statsSheetBinding.btnStartSprint.setOnClickListener(v -> {
            if (statsSheet != null) {
                statsSheet.dismiss();
            }
            mainHandler.removeCallbacksAndMessages(null);
            viewModel.startSprint();
        });
        statsSheetBinding.btnResetStats.setOnClickListener(v -> confirmResetStatistics());
        statsSheet.setOnDismissListener(dialog -> {
            statsSheet = null;
            statsSheetBinding = null;
        });

        renderStatistics(viewModel.getAllTasksStats().getValue());
        renderDailyProgress(viewModel.getDailyProgress().getValue());
        statsSheet.show();
    }

    private void setupThemeToggle() {
        if (statsSheetBinding == null) {
            return;
        }
        int savedMode = ThemePreferences.getSavedMode(this);
        int checkedId = R.id.btnThemeAuto;
        if (savedMode == ThemePreferences.MODE_NIGHT_NO) {
            checkedId = R.id.btnThemeLight;
        } else if (savedMode == ThemePreferences.MODE_NIGHT_YES) {
            checkedId = R.id.btnThemeDark;
        }
        statsSheetBinding.themeToggleGroup.check(checkedId);
        statsSheetBinding.themeToggleGroup.addOnButtonCheckedListener(
                (group, buttonId, isChecked) -> {
                    if (!isChecked) {
                        return;
                    }
                    int selectedMode;
                    if (buttonId == R.id.btnThemeLight) {
                        selectedMode = ThemePreferences.MODE_NIGHT_NO;
                    } else if (buttonId == R.id.btnThemeDark) {
                        selectedMode = ThemePreferences.MODE_NIGHT_YES;
                    } else {
                        selectedMode = ThemePreferences.MODE_FOLLOW_SYSTEM;
                    }
                    ThemePreferences.saveMode(this, selectedMode);
                    AppCompatDelegate.setDefaultNightMode(selectedMode);
                });
    }

    private void renderDailyProgress(DailyProgressTracker.Snapshot snapshot) {
        if (statsSheetBinding == null) {
            return;
        }
        DailyProgressTracker.Snapshot safe = snapshot == null
                ? DailyProgressTracker.Snapshot.empty()
                : snapshot;
        int today = Math.min(safe.todayCount, DailyProgressTracker.DAILY_GOAL);
        statsSheetBinding.tvDailyProgress.setText(getString(
                R.string.daily_progress_summary,
                today,
                DailyProgressTracker.DAILY_GOAL,
                safe.currentStreak,
                safe.bestStreak));
        statsSheetBinding.pbDailyGoal.setMax(DailyProgressTracker.DAILY_GOAL);
        statsSheetBinding.pbDailyGoal.setProgress(today);
    }

    private void renderStatistics(List<TaskStats> stats) {
        if (statsSheetBinding == null) {
            return;
        }
        List<TaskStats> safeStats = stats == null ? Collections.emptyList() : stats;
        TaskStats total = TaskStats.sum(safeStats);

        StringBuilder summary = new StringBuilder();
        summary.append(getString(R.string.stats_mastered,
                total.masteredCount, total.totalCount));
        if (total.hasAnswers()) {
            summary.append(" • ")
                    .append(getString(R.string.stats_accuracy, total.getAccuracyPercent()));
        }
        summary.append('\n')
                .append(getString(R.string.stats_mistakes_count, total.mistakesCount));
        if (total.hasAnswers()) {
            summary.append(" • ")
                    .append(getString(R.string.stats_answers_count, total.getAnsweredCount()));
        }
        statsSheetBinding.tvStatsOverall.setText(summary);

        LinearLayout container = statsSheetBinding.statsContainer;
        container.removeAllViews();

        if (safeStats.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.stats_empty);
            empty.setTextColor(getColor(R.color.unActive_text));
            empty.setTextSize(14f);
            container.addView(empty);
            return;
        }

        for (TaskStats item : safeStats) {
            ItemTaskStatsBinding row = ItemTaskStatsBinding.inflate(
                    getLayoutInflater(), container, false);
            row.tvStatsTaskTitle.setText(getString(R.string.stats_task_title, item.taskId));
            row.tvStatsMastered.setText(getString(R.string.stats_mastered,
                    item.masteredCount, item.totalCount));
            row.pbStatsMastered.setProgress(item.getMasteredPercent());
            row.tvStatsAccuracy.setText(item.hasAnswers()
                    ? getString(R.string.stats_accuracy, item.getAccuracyPercent())
                    : getString(R.string.stats_accuracy_none));
            row.tvStatsMistakes.setText(getString(R.string.stats_mistakes_count,
                    item.mistakesCount));
            row.getRoot().setOnClickListener(v -> {
                BottomSheetDialog sheet = statsSheet;
                if (sheet != null) {
                    sheet.dismiss();
                }
                navigateTo(item.taskId);
            });
            container.addView(row.getRoot());
        }
    }

    private void confirmResetStatistics() {
        if (resetDialog != null) {
            resetDialog.dismiss();
        }
        resetDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.reset_dialog_title)
                .setMessage(R.string.reset_dialog_message)
                .setNegativeButton(R.string.reset_dialog_cancel, null)
                .setPositiveButton(R.string.reset_dialog_confirm, (dialog, which) -> {
                    mainHandler.removeCallbacksAndMessages(null);
                    viewModel.resetStatistics();
                    Toast.makeText(this, R.string.toast_stats_reset, Toast.LENGTH_SHORT).show();
                })
                .create();
        resetDialog.setOnDismissListener(dialog -> resetDialog = null);
        resetDialog.show();
    }

    private void showSprintFinishedDialog(TaskViewModel.SprintResult result) {
        if (statsSheet != null && statsSheet.isShowing()) {
            statsSheet.dismiss();
        }
        if (sprintDialog != null) {
            sprintDialog.dismiss();
        }
        int percent = result.total <= 0
                ? 0
                : Math.round(result.correct * 100f / result.total);
        sprintDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.sprint_finished_title)
                .setMessage(getString(R.string.sprint_finished_message,
                        result.correct, result.total, percent))
                .setCancelable(false)
                .setPositiveButton(R.string.sprint_again,
                        (dialog, which) -> viewModel.startSprint())
                .setNegativeButton(R.string.sprint_back,
                        (dialog, which) -> viewModel.selectTask(TaskViewModel.TASK_ID_MIX))
                .create();
        sprintDialog.setOnDismissListener(dialog -> sprintDialog = null);
        sprintDialog.show();
    }

    private void showRule() {
        QuestionEntity question = viewModel.getCurrentQuestion();
        if (question == null) {
            return;
        }
        if (ruleDialog != null) {
            ruleDialog.dismiss();
        }
        ruleDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.rule_dialog_title)
                .setMessage(question.rule)
                .setPositiveButton(R.string.rule_dialog_ok, null)
                .create();
        ruleDialog.setOnDismissListener(dialog -> ruleDialog = null);
        ruleDialog.show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            binding.taskButtonsScroll.getLocationOnScreen(taskButtonsLocation);
            float rawX = ev.getRawX();
            float rawY = ev.getRawY();
            ignoreSwipe = rawX >= taskButtonsLocation[0]
                    && rawX <= taskButtonsLocation[0] + binding.taskButtonsScroll.getWidth()
                    && rawY >= taskButtonsLocation[1]
                    && rawY <= taskButtonsLocation[1] + binding.taskButtonsScroll.getHeight();
        }
        if (!ignoreSwipe) {
            gestureDetector.onTouchEvent(ev);
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        if (ruleDialog != null) {
            ruleDialog.dismiss();
            ruleDialog = null;
        }
        if (resetDialog != null) {
            resetDialog.dismiss();
            resetDialog = null;
        }
        if (sprintDialog != null) {
            sprintDialog.dismiss();
            sprintDialog = null;
        }
        if (statsSheet != null) {
            statsSheet.dismiss();
            statsSheet = null;
        }
        statsSheetBinding = null;
        super.onDestroy();
    }
}
