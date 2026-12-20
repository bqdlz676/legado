package io.legado.app.ui.book.read

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadAloudFloatingBarTest {

    @Test
    fun `each control follows its own switch and all controls hide under menus or after stopping`() {
        assertTrue(ReadAloudBarVisibility.shouldShow(true, true, false))
        assertTrue(ReadAloudBarVisibility.shouldShow(true, false, false))
        for (following in listOf(false, true)) {
            for (pause in listOf(false, true)) {
                for (position in listOf(false, true)) {
                    org.junit.Assert.assertEquals(if (following) pause else position,
                        ReadAloudBarVisibility.shouldShow(true, following, false, pause, position))
                    assertFalse(ReadAloudBarVisibility.shouldShow(false, following, false, pause, position))
                    assertFalse(ReadAloudBarVisibility.shouldShow(true, following, true, pause, position))
                }
            }
        }
    }

    @Test
    fun `floating actions and host include remain wired`() {
        // 旧 `view_read_aloud_float_bar.xml` / `activity_book_read.xml` 布局已退役；浮条 Compose 承接件为
        // [ReadAloudControls]，宿主在 [ReadBookActivity] 装配。条目：回到朗读位置 / 从此处朗读。
        val controls = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadAloudControls.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val controller = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadAloudController.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val host = activity + "\n" + controller

        assertTrue(controls.contains("::onBackToSpeech"))
        assertTrue(controls.contains("::onReadFromHere"))
        // 旧：宿主布局 include 浮条；新：控制器装配 ReadAloudControls 浮条主机位，Activity 留出口委托。
        assertTrue(host.contains("ReadAloudControls(aloudFloatBarHost)"))
        assertTrue(activity.contains("onAloudBarReadFromHere"))
        assertTrue(host.contains("ReadBook.readAloud()"))
        assertTrue(controls.contains("ReadAloudBarVisibility.shouldShow"))
    }

    @Test
    fun `follow changes publish a dedicated refresh event`() {
        val eventBus = projectFile(
            "src/main/java/io/legado/app/constant/EventBus.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val service = projectFile(
            "src/main/java/io/legado/app/service/BaseReadAloudService.kt"
        ).readText()

        assertTrue(eventBus.contains("READ_ALOUD_FOLLOW"))
        assertTrue(service.section("fun detachReadAloudFollow", "fun restoreReadAloudFollow")
            .contains("postEvent(EventBus.READ_ALOUD_FOLLOW"))
        assertTrue(service.section("fun restoreReadAloudFollow", "fun shouldSyncSpeechNavigation")
            .contains("postEvent(EventBus.READ_ALOUD_FOLLOW"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }

    private fun String.section(start: String, end: String): String =
        substringAfter(start).substringBefore(end)
}
