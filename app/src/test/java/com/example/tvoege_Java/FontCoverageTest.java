package com.example.tvoege_Java;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;

import static org.junit.Assert.assertTrue;

/** Проверяет, что встроенные шрифты содержат кириллицу, цифры и базовую пунктуацию. */
public class FontCoverageTest {

    private static final String REQUIRED =
            "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"
                    + "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
                    + "0123456789A…—•";

    @Test
    public void bundledNunitoFontsCoverRequiredGlyphs() throws Exception {
        assertFontCovers("nunito_bold.ttf");
        assertFontCovers("nunito_semibold.ttf");
    }

    private void assertFontCovers(String fileName) throws Exception {
        File file = new File("src/main/res/font", fileName);
        if (!file.exists()) {
            file = new File("app/src/main/res/font", fileName);
        }
        assertTrue("Не найден шрифт: " + file.getAbsolutePath(), file.exists());

        // Android unit-test compile classpath не содержит java.desktop,
        // поэтому AWT-шрифт загружается через reflection уже на JVM теста.
        Class<?> fontClass = Class.forName("java.awt.Font");
        Object font = fontClass.getMethod("createFont", int.class, File.class)
                .invoke(null, 0, file);
        Method canDisplay = fontClass.getMethod("canDisplay", char.class);
        for (int i = 0; i < REQUIRED.length(); i++) {
            char glyph = REQUIRED.charAt(i);
            boolean displays = Boolean.TRUE.equals(canDisplay.invoke(font, glyph));
            assertTrue(fileName + ": нет глифа для символа '" + glyph + "'", displays);
        }
    }
}
