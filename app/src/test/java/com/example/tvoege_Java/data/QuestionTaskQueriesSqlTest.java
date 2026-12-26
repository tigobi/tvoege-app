package com.example.tvoege_Java.data;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Проверяет SQL ошибок одного задания из {@link QuestionQueries} на настоящем SQLite:
 * схема версии 3 создаётся вручную, затем выполняется тот же запрос,
 * что и в {@link QuestionDao#getMistakesForTask(int)}.
 */
public class QuestionTaskQueriesSqlTest {

    private File dbFile;
    private Connection connection;

    @Before
    public void setUp() throws Exception {
        dbFile = File.createTempFile("tvoege_task_mistakes", ".db");
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE `questions` ("
                    + "`id` INTEGER NOT NULL, "
                    + "`taskId` INTEGER NOT NULL, "
                    + "`text` TEXT, "
                    + "`rule` TEXT, "
                    + "`correctAnswer` TEXT, "
                    + "`wrongAnswers` TEXT, "
                    + "`correctCount` INTEGER NOT NULL, "
                    + "`wrongCount` INTEGER NOT NULL, "
                    + "`mistakeDebt` INTEGER NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY(`id`))");
            st.execute("CREATE INDEX `index_questions_taskId` ON `questions` (`taskId`)");

            // Задание 7: две ошибки с равным долгом и разной частотой, одна с меньшим долгом.
            insert(1, 7, 0, 1, 2);
            insert(2, 7, 0, 4, 2);
            insert(3, 7, 0, 9, 1);
            insert(4, 7, 5, 0, 0);
            // Задание 12: ошибка, которая не должна попадать в выборку задания 7.
            insert(5, 12, 0, 3, 2);
            // Задание 13: вопросов с долгом нет.
            insert(6, 13, 2, 0, 0);
        }
    }

    @After
    public void tearDown() throws Exception {
        if (connection != null) {
            connection.close();
        }
        if (dbFile != null) {
            dbFile.delete();
        }
    }

    @Test
    public void taskMistakesOrdersByDebtThenWrongCount() throws Exception {
        List<Integer> ids = queryIds(QuestionQueries.TASK_MISTAKES, 7);

        assertEquals(3, ids.size());
        assertEquals("При равном долге первым идёт вопрос с большим wrongCount",
                Integer.valueOf(2), ids.get(0));
        assertEquals(Integer.valueOf(1), ids.get(1));
        assertEquals("Меньший долг идёт последним даже при большем wrongCount",
                Integer.valueOf(3), ids.get(2));
    }

    @Test
    public void taskMistakesContainsOnlyRequestedTaskWithDebt() throws Exception {
        List<Integer> ids = queryIds(QuestionQueries.TASK_MISTAKES, 7);

        assertFalse("Вопрос другого задания не должен попадать в выборку", ids.contains(5));
        assertFalse("Вопрос с нулевым долгом не должен попадать в выборку", ids.contains(4));
    }

    @Test
    public void taskMistakesIsEmptyWhenTaskHasNoDebt() throws Exception {
        assertTrue(queryIds(QuestionQueries.TASK_MISTAKES, 13).isEmpty());
        assertTrue(queryIds(QuestionQueries.TASK_MISTAKES, 99).isEmpty());
    }

    private List<Integer> queryIds(String template, int taskId) throws Exception {
        String sql = template.replace(":taskId", String.valueOf(taskId));
        List<Integer> ids = new ArrayList<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                ids.add(rs.getInt("id"));
            }
        }
        return ids;
    }

    private void insert(int id, int taskId, int correctCount, int wrongCount, int mistakeDebt)
            throws Exception {
        try (Statement st = connection.createStatement()) {
            st.execute("INSERT INTO questions "
                    + "(id, taskId, text, rule, correctAnswer, wrongAnswers, "
                    + "correctCount, wrongCount, mistakeDebt) VALUES ("
                    + id + ", " + taskId + ", 'вопрос', 'правило', 'верно', '[]', "
                    + correctCount + ", " + wrongCount + ", " + mistakeDebt + ")");
        }
    }
}
