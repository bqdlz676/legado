package io.legado.app.ui.book.read

import io.legado.app.help.HighlightStyle
import io.legado.app.help.HighlightStyles
import io.legado.app.ui.font.FontSelectDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HighlightStyleDialogTest {

    private class Host : HighlightStyleDialog.StyleHost {
        override fun currentHighlightStyle(): HighlightStyle = HighlightStyle()

        override fun onHighlightStyleChanged(style: HighlightStyle) = Unit

        override fun pickHighlightColor(dialogId: Int, initial: Int, withAlpha: Boolean) = Unit
    }

    @Test
    fun resolvesParentHostBeforeActivityHost() {
        val parentHost = Host()

        assertSame(parentHost, HighlightStyleDialog.resolveStyleHost(parentHost, Host()))
    }

    @Test
    fun fallsBackToActivityHost() {
        val activityHost = Host()

        assertSame(activityHost, HighlightStyleDialog.resolveStyleHost(null, activityHost))
    }

    @Test
    fun returnsNullWithoutAHost() {
        assertNull(HighlightStyleDialog.resolveStyleHost(Any(), Any()))
    }

    @Test
    fun emptyOrMissingStyleFallsBackToAVisiblePreset() {
        assertEquals(HighlightStyles.presets.first(), visibleHighlightStyle(null))
        assertEquals(HighlightStyles.presets.first(), visibleHighlightStyle(HighlightStyle()))
    }

    @Test
    fun configuredStyleIsKept() {
        val style = HighlightStyle(textColor = 1)

        assertSame(style, visibleHighlightStyle(style))
    }

    @Test
    fun fillPresetsHaveDistinctSwatches() {
        val colors = HighlightStyles.presets.mapNotNull { style ->
            style.fill.takeIf { it != 0 }
        }

        assertEquals(colors.size, colors.distinct().size)
    }

    @Test
    fun shadowEditorOpensOnlyForTheFirstEnableTransition() {
        val disabled = HighlightStyle()
        val enabled = HighlightStyle(shadow = HighlightStyle.Shadow())

        assertTrue(HighlightStyleDialog.shouldOpenShadowEditor(disabled, enabled))
        assertFalse(HighlightStyleDialog.shouldOpenShadowEditor(enabled, enabled))
        assertFalse(HighlightStyleDialog.shouldOpenShadowEditor(disabled, disabled))
    }

    @Test
    fun `underline tuning entry uses the shared half dp controls`() {
        val row = projectFile("src/main/res/layout/item_highlight_channel.xml").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val source = projectFile(
            "src/main/java/io/legado/app/ui/book/read/HighlightStyleDialog.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val dialog = projectFile(UNDERLINE_DIALOG_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // item_highlight_channel.xml 入口与 HighlightStyleDialog 触发接线不在本单处置范围，原断言保留。
        assertTrue(row.contains("@+id/tv_tune"))
        assertTrue(source.contains("highlight_underline_adjust"))

        // 迁移前（dialog_highlight_underline.xml）：dsb_width / dsb_distance 两个 DetailSeekBar，
        // 宽度 max=20、间距 max=60（进度单位为半 dp ×2）。
        // 迁移后（UnderlineEditDialog.kt / UnderlineEditContent）：两个 InkStyleSlider 绑定公开
        // 实体常量 Underline.MIN/MAX_WIDTH、MIN/MAX_DISTANCE；持久化边界 0..10 / 0..30，
        // 提交前走 Underline.normalized() 归一化。
        assertEquals(2, Regex("InkStyleSlider\\(").findAll(dialog).count())
        assertTrue(dialog.contains("min = Underline.MIN_WIDTH,"))
        assertTrue(dialog.contains("max = Underline.MAX_WIDTH,"))
        assertTrue(dialog.contains("min = Underline.MIN_DISTANCE,"))
        assertTrue(dialog.contains("max = Underline.MAX_DISTANCE,"))
        assertTrue(dialog.contains(".normalized()"))

        assertEquals(0f, HighlightStyle.Underline.MIN_WIDTH)
        assertEquals(10f, HighlightStyle.Underline.MAX_WIDTH)
        assertEquals(0f, HighlightStyle.Underline.MIN_DISTANCE)
        assertEquals(30f, HighlightStyle.Underline.MAX_DISTANCE)
    }

    @Test
    fun highlightDefaultFontDoesNotChangeTheGlobalSystemTypeface() {
        fun callback(selectSystemTypeface: Boolean) = object : FontSelectDialog.CallBack {
            override val curFontPath = ""
            override val selectSystemTypefaceOnDefault = selectSystemTypeface
            override fun selectFont(path: String) = Unit
        }

        assertTrue(FontSelectDialog.shouldSelectSystemTypeface(callback(true)))
        assertFalse(FontSelectDialog.shouldSelectSystemTypeface(callback(false)))
    }

    @Test
    fun fontSelectionReturnsOnTheUiThread() {
        val source = sequenceOf(
            File("src/main/java/io/legado/app/ui/font/FontSelectDialog.kt"),
            File("app/src/main/java/io/legado/app/ui/font/FontSelectDialog.kt")
        ).first(File::isFile).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val callback = source.substringAfter("override fun onFontSelect")
            .substringBefore("private fun onDefaultFontChange")
        val highlightDialog = sequenceOf(
            File("src/main/java/io/legado/app/ui/book/read/HighlightStyleDialog.kt"),
            File("app/src/main/java/io/legado/app/ui/book/read/HighlightStyleDialog.kt")
        ).first(File::isFile).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(callback.contains("callBack?.selectFont"))
        assertFalse(callback.contains("execute"))
        assertTrue(highlightDialog.contains("invalidateHighlightTypeface(path)"))
    }

    private fun projectFile(pathInApp: String): File =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Missing project file: $pathInApp")

    private companion object {
        const val UNDERLINE_DIALOG_PATH =
            "src/main/java/io/legado/app/ui/book/read/UnderlineEditDialog.kt"
    }
}
