package io.legado.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 章节停止计时与睡眠定时器增量契约守卫。
 *
 * 守的边界：停止计数有界、到 0 才停，非正计数禁用定时器；通知增量按偏好选章节 / 时间，按钮与对话框共用偏好；
 * 仅自然朗读翻页消耗章节计数，自动跳转不计入。
 */
class ChapterStopTimerTest {

    @Test
    fun countIsBoundedAndCompletesAtZero() {
        val timer = ChapterStopTimer(Int.MAX_VALUE)
        assertEquals(MAX_CHAPTER_STOP_COUNT, timer.remaining)

        repeat(MAX_CHAPTER_STOP_COUNT - 1) {
            val result = timer.onChapterCompleted()
            assertFalse(result?.shouldStop ?: true)
        }

        val finalResult = timer.onChapterCompleted()
        assertTrue(finalResult?.shouldStop == true)
        assertEquals(0, finalResult?.remaining)
        assertNull(timer.onChapterCompleted())
    }

    @Test
    fun nonPositiveCountDisablesTimer() {
        val timer = ChapterStopTimer(-1)
        assertEquals(0, timer.remaining)
        assertNull(timer.onChapterCompleted())
    }

    @Test
    fun notificationTimerIncrementKeepsActiveModeAndUsesIdlePreference() {
        assertEquals(
            SleepTimerIncrement(minute = 30),
            nextSleepTimerIncrement(timeMinute = 20, chapterToStop = 0, preferChapter = true)
        )
        assertEquals(
            SleepTimerIncrement(chapter = 3),
            nextSleepTimerIncrement(timeMinute = 0, chapterToStop = 2, preferChapter = false)
        )
        assertEquals(
            SleepTimerIncrement(chapter = 1),
            nextSleepTimerIncrement(timeMinute = 0, chapterToStop = 0, preferChapter = true)
        )
        assertEquals(
            SleepTimerIncrement(minute = 10),
            nextSleepTimerIncrement(timeMinute = 0, chapterToStop = 0, preferChapter = false)
        )
        assertEquals(
            SleepTimerIncrement(),
            nextSleepTimerIncrement(timeMinute = 180, chapterToStop = 0, preferChapter = false)
        )
        assertEquals(
            SleepTimerIncrement(chapter = MAX_CHAPTER_STOP_COUNT),
            nextSleepTimerIncrement(
                timeMinute = 0,
                chapterToStop = MAX_CHAPTER_STOP_COUNT,
                preferChapter = false,
            )
        )
    }

    @Test
    fun notificationTimerButtonsAndDialogUseSharedPreference() {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
        val audio = File(root, "io/legado/app/service/AudioPlayService.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val readAloud = File(root, "io/legado/app/service/BaseReadAloudService.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val dialog = File(root, "io/legado/app/ui/widget/dialog/SleepTimerDialog.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val incrementCall = "timeMinute, chapterToStop, AppConfig.sleepTimerPreferChapter"

        assertTrue(audio.contains(incrementCall))
        assertTrue(readAloud.contains(incrementCall))
        assertTrue(dialog.contains("if (chapter > 0) AppConfig.sleepTimerPreferChapter = true"))
        assertTrue(dialog.contains("if (minute > 0) AppConfig.sleepTimerPreferChapter = false"))
    }

    @Test
    fun onlyNaturalReadAloudTransitionsConsumeChapterCount() {
        val root = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
        val base = File(root, "io/legado/app/service/BaseReadAloudService.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val http = File(root, "io/legado/app/service/HttpReadAloudService.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val tts = File(root, "io/legado/app/service/TTSReadAloudService.kt").readText()

        assertTrue(base.contains("IntentAction.next -> nextChapter()"))
        assertTrue(base.contains("open fun nextChapter(auto: Boolean = false)"))
        assertTrue(http.contains("nextChapter(auto = true)"))
        assertEquals(2, Regex("nextChapter\\(auto = true\\)").findAll(tts).count())
    }
}
