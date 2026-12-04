package io.legado.app.core.text.layout.style

import io.legado.app.core.text.layout.style.StyleField.ALIGN
import io.legado.app.core.text.layout.style.StyleField.FIRST_LINE_INDENT
import io.legado.app.core.text.layout.style.StyleField.LEFT_INDENT
import io.legado.app.core.text.layout.style.StyleField.LINE_GAP
import io.legado.app.core.text.layout.style.StyleField.SPACE_AFTER
import io.legado.app.core.text.layout.style.StyleScope.BOOK
import io.legado.app.core.text.layout.style.StyleScope.CHAPTER
import io.legado.app.core.text.layout.style.StyleScope.GLOBAL
import io.legado.app.core.text.layout.style.StyleScope.INLINE
import io.legado.app.core.text.layout.style.StyleScope.PARAGRAPH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 段落样式层叠与折算单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空链回落默认、章覆全局、更具体作用域优先、空字段不顶下层、
 * 同层冲突后填优先并留痕、来源作用域记账、缩进折像素、负缩进钳 0、行距 <1 钳 1、
 * 段前后间距合计、统计与输入一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class StyleKernelTest {

    /** 夹具度量：字号 20px、单字宽 12px；折算期望值按这两个数手算。 */
    private val metrics = StyleMetrics(fontSizePx = 20f, charWidthPx = 12f)

    private fun layer(scope: StyleScope, style: ParagraphStyle) = StyleLayer(scope, style)

    private fun cascadeOf(vararg layers: StyleLayer): CascadedStyle =
        StyleCascade.cascade(layers.toList())

    private fun resolve(cascaded: CascadedStyle) = StyleResolver.resolve(cascaded, metrics)

    @Test
    fun `空样式链返回默认生效值`() {
        val cascaded = cascadeOf()
        val resolved = resolve(cascaded)

        assertTrue(cascaded.sources.isEmpty())
        assertTrue(cascaded.conflicts.isEmpty())
        assertEquals(ParagraphAlign.LEFT, resolved.align)
        assertEquals(20f, resolved.fontSizePx, 0.001f)
        assertEquals(20f, resolved.lineHeightPx, 0.001f)
        assertEquals(0f, resolved.firstLineIndentPx, 0.001f)
        assertEquals(0f, resolved.leftIndentPx, 0.001f)
        assertEquals(0f, resolved.totalVerticalSpacingPx, 0.001f)
        assertTrue(resolved.clamped.isEmpty())
    }

    @Test
    fun `章节覆盖全局行距`() {
        val cascaded = cascadeOf(
            layer(GLOBAL, ParagraphStyle(lineGap = 1.6f)),
            layer(CHAPTER, ParagraphStyle(lineGap = 1.8f)),
        )
        val resolved = resolve(cascaded)

        assertEquals(1.8f, cascaded.style.lineGap)
        assertEquals(36f, resolved.lineHeightPx, 0.001f)
        assertEquals(CHAPTER, cascaded.sources[LINE_GAP])
    }

    @Test
    fun `更具体作用域逐级优先`() {
        val cascaded = cascadeOf(
            layer(GLOBAL, ParagraphStyle(lineGap = 1.6f)),
            layer(BOOK, ParagraphStyle(lineGap = 1.7f)),
            layer(CHAPTER, ParagraphStyle(lineGap = 1.8f)),
            layer(PARAGRAPH, ParagraphStyle(lineGap = 1.9f)),
            layer(INLINE, ParagraphStyle(lineGap = 2.0f)),
        )

        assertEquals(2.0f, cascaded.style.lineGap)
        assertEquals(INLINE, cascaded.sources[LINE_GAP])
    }

    @Test
    fun `空字段不覆盖下层已生效值`() {
        val cascaded = cascadeOf(
            layer(GLOBAL, ParagraphStyle(leftIndent = 2f)),
            layer(CHAPTER, ParagraphStyle(align = ParagraphAlign.CENTER)),
        )

        assertEquals(2f, cascaded.style.leftIndent)
        assertEquals(GLOBAL, cascaded.sources[LEFT_INDENT])
        assertEquals(ParagraphAlign.CENTER, cascaded.style.align)
        assertEquals(CHAPTER, cascaded.sources[ALIGN])
    }

    @Test
    fun `同层冲突后填优先并标 conflict`() {
        val cascaded = cascadeOf(
            layer(PARAGRAPH, ParagraphStyle(align = ParagraphAlign.CENTER)),
            layer(PARAGRAPH, ParagraphStyle(align = ParagraphAlign.RIGHT)),
        )

        assertEquals(ParagraphAlign.RIGHT, cascaded.style.align)
        assertTrue(cascaded.conflicts.contains(ALIGN))
        assertEquals(1, cascaded.conflictCount)
        assertEquals(PARAGRAPH, cascaded.sources[ALIGN])
    }

    @Test
    fun `每字段最终来源作用域记录正确`() {
        val cascaded = cascadeOf(
            layer(GLOBAL, ParagraphStyle(firstLineIndent = 2f)),
            layer(BOOK, ParagraphStyle(spaceAfter = 1f)),
            layer(CHAPTER, ParagraphStyle(align = ParagraphAlign.CENTER)),
            layer(PARAGRAPH, ParagraphStyle(leftIndent = 1f)),
            layer(INLINE, ParagraphStyle(letterGap = 0.1f)),
        )

        assertEquals(GLOBAL, cascaded.sources[FIRST_LINE_INDENT])
        assertEquals(BOOK, cascaded.sources[SPACE_AFTER])
        assertEquals(CHAPTER, cascaded.sources[ALIGN])
        assertEquals(PARAGRAPH, cascaded.sources[LEFT_INDENT])
        assertEquals(INLINE, cascaded.sources[StyleField.LETTER_GAP])
    }

    @Test
    fun `缩进按字数折算成像素`() {
        val cascaded = cascadeOf(
            layer(GLOBAL, ParagraphStyle(firstLineIndent = 2f, leftIndent = 1f, rightIndent = 3f)),
        )
        val resolved = resolve(cascaded)

        assertEquals(24f, resolved.firstLineIndentPx, 0.001f)
        assertEquals(12f, resolved.leftIndentPx, 0.001f)
        assertEquals(36f, resolved.rightIndentPx, 0.001f)
    }

    @Test
    fun `负缩进钳为 0 并标 clamped`() {
        val cascaded = cascadeOf(
            layer(GLOBAL, ParagraphStyle(leftIndent = -1.5f, firstLineIndent = 2f)),
        )
        val resolved = resolve(cascaded)

        assertEquals(0f, resolved.leftIndentPx, 0.001f)
        assertTrue(resolved.clamped.contains(LEFT_INDENT))
        assertFalse(resolved.clamped.contains(FIRST_LINE_INDENT))
    }

    @Test
    fun `行距小于 1 钳为 1`() {
        val cascaded = cascadeOf(layer(GLOBAL, ParagraphStyle(lineGap = 0.8f)))
        val resolved = resolve(cascaded)

        assertEquals(20f, resolved.lineHeightPx, 0.001f)
        assertTrue(resolved.clamped.contains(LINE_GAP))
    }

    @Test
    fun `段前与段后间距累加正确`() {
        val cascaded = cascadeOf(
            layer(GLOBAL, ParagraphStyle(spaceBefore = 0.5f, spaceAfter = 0.5f)),
        )
        val resolved = resolve(cascaded)

        assertEquals(10f, resolved.spaceBeforePx, 0.001f)
        assertEquals(10f, resolved.spaceAfterPx, 0.001f)
        assertEquals(20f, resolved.totalVerticalSpacingPx, 0.001f)
    }

    @Test
    fun `统计次数与冲突钳制计数和输入一致`() {
        val first = cascadeOf(
            layer(GLOBAL, ParagraphStyle(lineGap = 1.5f)),
            layer(CHAPTER, ParagraphStyle(align = ParagraphAlign.CENTER)),
        )
        val second = cascadeOf(
            layer(PARAGRAPH, ParagraphStyle(align = ParagraphAlign.CENTER)),
            layer(PARAGRAPH, ParagraphStyle(align = ParagraphAlign.RIGHT, leftIndent = -1f)),
        )

        var stats = StyleStats.Empty
        stats = StyleStats.record(stats, first, resolve(first))
        stats = StyleStats.record(stats, second, resolve(second))

        assertEquals(2, stats.parseCount)
        assertEquals(1, stats.conflictCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(4, stats.sourceFieldCounts.values.sum())
        assertEquals(1, stats.sourceFieldCounts[GLOBAL])
        assertEquals(1, stats.sourceFieldCounts[CHAPTER])
        assertEquals(2, stats.sourceFieldCounts[PARAGRAPH])
    }

    @Test
    fun `空汇总给出全零统计`() {
        val stats = StyleStats.summarize(emptyList())

        assertEquals(0, stats.parseCount)
        assertEquals(0, stats.conflictCount)
        assertEquals(0, stats.clampedCount)
        assertTrue(stats.sourceFieldCounts.isEmpty())
    }
}
