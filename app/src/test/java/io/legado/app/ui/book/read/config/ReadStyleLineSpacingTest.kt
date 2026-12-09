package io.legado.app.ui.book.read.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadStyleLineSpacingTest {

    @Test
    fun `seek bar exposes the requested range`() {
        // 旧横排通道 dialog_read_book_style.xml 已随 08fd6668b 删除；正文样式滑杆迁到新壳
        // Compose 面板 ReadStyleConfigPanel.kt。原断言意图：正文行距滑杆进度上限为 50。
        // 新壳首条 InkStyleSlider 即正文行距，进度 [0,50]，此处回证其 max 为 50。
        val panel = projectFile("src/main/java/io/legado/app/ui/book/read/config/ReadStyleConfigPanel.kt")
            .readText()
        val lineSpacingBlock = panel.substringAfter("lineSpacingProgress.toFloat()")
            .substringBefore("titleLineSpacingProgress.toFloat()")
        assertTrue(lineSpacingBlock.contains("max = 50f"))
    }

    @Test
    fun `legacy values keep their effective line spacing`() {
        assertEquals(10, lineSpacingToProgress(0))
        assertEquals(22, lineSpacingToProgress(12))
        assertEquals(30, lineSpacingToProgress(20))
        assertEquals(12, lineSpacingFromProgress(lineSpacingToProgress(12)))
        assertEquals("0.2", lineSpacingDisplayValue(lineSpacingToProgress(12)))
    }

    @Test
    fun `new endpoints map to minus two through plus three`() {
        assertEquals(-10, lineSpacingFromProgress(0))
        assertEquals(40, lineSpacingFromProgress(50))
        assertEquals("-2.0", lineSpacingDisplayValue(0))
        assertEquals("3.0", lineSpacingDisplayValue(50))
    }

    @Test
    fun `progress and config values are clamped`() {
        assertEquals(0, lineSpacingToProgress(-100))
        assertEquals(50, lineSpacingToProgress(100))
        assertEquals(-10, lineSpacingFromProgress(-1))
        assertEquals(40, lineSpacingFromProgress(51))
    }

    @Test
    fun `pagination still consumes the stored multiplier`() {
        val provider = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val layout = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/TextChapterLayout.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(provider.contains("lineSpacingExtra = ReadBookConfig.lineSpacingExtra / 10f"))
        assertTrue(layout.contains("durY += lineHeight * lineSpacingExtra"))
        assertTrue(layout.contains("val lineHeight = lineHeights[lineIndex]"))
        assertTrue(layout.contains("durY += lineHeight * lineSpacing"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .first { it.isFile }
    }
}
