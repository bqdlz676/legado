package io.legado.app.ui.book.read

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 朗读悬浮条可见性单测（纯 JVM + 源码 / XML 回证）：各控件跟随自身开关、菜单覆盖或停止后隐藏、
 * 悬浮动作与宿主接线、跟随切换发布专属刷新事件。
 */
class ReadAloudFloatingBarTest {

    @Test
    fun `each control follows its own switch and all controls hide under menus or after stopping`() {
        assertEquals(true, ReadAloudBarVisibility.shouldShow(true, true, false))
        assertEquals(true, ReadAloudBarVisibility.shouldShow(true, false, false))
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
        val layout = projectFile("src/main/res/layout/view_read_aloud_float_bar.xml").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val host = projectFile("src/main/res/layout/activity_book_read.xml").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(layout.contains("@+id/ll_back_to_speech"))
        assertTrue(layout.contains("@+id/ll_read_from_here"))
        assertTrue(layout.contains("android:layout_width=\"match_parent\""))
        assertTrue(layout.contains("android:maxLines=\"2\""))
        assertTrue(host.contains("@layout/view_read_aloud_float_bar"))
        assertTrue(activity.contains("backToSpeakingPosition()"))
        assertTrue(activity.contains("ReadBook.readAloud()"))
        val controls = projectFile("src/main/java/io/legado/app/ui/book/read/ReadAloudControls.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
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
