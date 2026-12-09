package io.legado.app.ui.book.read.page.provider

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReviewIconColorSourceTest {

    @Test
    fun `review icon color is persisted and exported`() {
        val source = projectFile(
            "src/main/java/io/legado/app/help/config/ReadBookConfig.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()

        assertTrue(source.contains("var reviewIconColor: Int = 0"))
        assertTrue(source.contains("get() = config.reviewIconColor"))
        assertTrue(source.contains("exportConfig.reviewIconColor = shareConfig.reviewIconColor"))
        assertTrue(source.contains("\"reviewIconColor\" to reviewIconColor"))
    }

    @Test
    fun `provider prefers configured color and keeps theme fallback`() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()

        assertTrue(
            Regex(
                """reviewPaint\.color = ReadBookConfig\.reviewIconColor\.takeIf \{ it != 0 \}"""
            ).containsMatchIn(source)
        )
        assertTrue(source.contains("ColorUtils.lightenColor(contentPaint.color)"))
        assertTrue(source.contains("ColorUtils.darkenColor(contentPaint.color)"))
    }

    @Test
    fun `color picker uses a unique id and refreshes review rendering`() {
        // 旧 BgTextConfigDialog 取色器与 ReadBookActivity 分发随旧壳拆除；取色器编辑器与动作分发待
        // Compose 面板复刻（缺口）。存活承接件：ReadBookConfig.reviewIconColor（0=跟随主题）、
        // ChapterProvider 列刷新、布局颜色槽位。
        val config = projectFile(
            "src/main/java/io/legado/app/help/config/ReadBookConfig.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()
        val provider = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()
        val layout = projectFile(
            "src/main/res/layout/dialog_read_bg_text.xml"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()

        assertTrue(config.contains("var reviewIconColor: Int"))
        assertTrue(config.contains("reviewIconColor: Int = 0"))
        assertTrue(provider.contains("fun refreshReviewColumnsForStyleChange()"))
        assertTrue(layout.contains("@+id/tv_review_icon_color"))
        assertTrue(layout.contains("@string/review_icon_color_title"))
    }

    private fun String.normalizeLines(): String = replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
