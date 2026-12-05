package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationRubyLayout] 注音 / 夹注排版决策单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：自然落位、超宽压缩、换行到下行、行高补偿、夹注字距、
 * 密排降级后缀、多注留存备选、基准字号 0 / 注音空串 / 负抬升等边界显式分支；每条用例
 * 标注「改坏哪条规则会让它红」。
 */
class AnnotationRubyLayoutTest {

    private fun unit(charIndex: Int, text: String, ruby: List<String> = emptyList(), note: String? = null) =
        RubyUnit(charIndex = charIndex, text = text, ruby = ruby, note = note)

    @Test
    fun `单字注音落上方字号与抬升按基准字号推出`() {
        // 红点：注音比例 / 抬升被改成魔法值，或注音挂到 null，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "晋", ruby = listOf("jìn"))),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Laid)
        val laid = decision as AnnotationDecision.Laid
        assertEquals(1, laid.placements.size)
        val placement = laid.placements.first()
        assertEquals("jìn", placement.ruby)
        assertEquals(AnnotationRubyLayout.RUBY_FONT_RATIO, placement.fontRatio, 1e-6f)
        assertEquals(AnnotationRubyLayout.RUBY_LIFT_CELLS, placement.baselineLiftCells, 1e-6f)
        assertFalse(placement.compressed)
        assertFalse(placement.wrappedToNextLine)
        assertNull(placement.note)
    }

    @Test
    fun `多字连续注音行高含注音行补偿`() {
        // 红点：连续注音行高只按正文一行算，注音行会压进下一行，lineHeightCells 会红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(
                unit(0, "晋", ruby = listOf("jìn")),
                unit(1, "文", ruby = listOf("wén")),
                unit(2, "之", ruby = listOf("zhī")),
            ),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Laid)
        val laid = decision as AnnotationDecision.Laid
        assertEquals(3, laid.placements.size)
        val expectedHeight = 1f +
            AnnotationRubyLayout.RUBY_LIFT_CELLS +
            AnnotationRubyLayout.RUBY_FONT_RATIO
        assertEquals(expectedHeight, laid.lineHeightCells, 1e-6f)
        assertTrue(laid.lineHeightCells > 1f)
    }

    @Test
    fun `注音超宽先压缩到本字格内`() {
        // 红点：四字拼音宽度超格后未压缩，或压到可读下限以下，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "甲", ruby = listOf("abcd"))),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Compressed)
        val compressed = decision as AnnotationDecision.Compressed
        assertEquals(1, compressed.placements.size)
        val placement = compressed.placements.first()
        assertTrue(placement.compressed)
        assertFalse(placement.wrappedToNextLine)
        assertEquals(0.5f, placement.fontRatio, 1e-6f)
        assertEquals(1f, placement.occupiedCells, 1e-6f)
        assertTrue(compressed.reason.isNotBlank())
    }

    @Test
    fun `压缩下限以下注音换行到下行`() {
        // 红点：五字拼音在压缩下限以下仍被强压，或未标换行，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "乙", ruby = listOf("abcde"))),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Laid)
        val laid = decision as AnnotationDecision.Laid
        val placement = laid.placements.first()
        assertTrue(placement.wrappedToNextLine)
        assertFalse(placement.compressed)
        assertEquals(
            (2.5 * AnnotationRubyLayout.RUBY_FONT_RATIO).toDouble(),
            placement.occupiedCells.toDouble(),
            1e-6,
        )
    }

    @Test
    fun `换行注音行高追加第二注音行补偿`() {
        // 红点：换行注音未补第二行高，两条用例行高相等，本断言红。
        val wrapped = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "乙", ruby = listOf("abcde"))),
            baseFontSizePx = 18f,
        )
        val plain = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "晋", ruby = listOf("jìn"))),
            baseFontSizePx = 18f,
        )
        assertTrue(wrapped is AnnotationDecision.Laid)
        assertTrue(plain is AnnotationDecision.Laid)
        val wrappedHeight = (wrapped as AnnotationDecision.Laid).lineHeightCells
        val plainHeight = (plain as AnnotationDecision.Laid).lineHeightCells
        assertTrue(wrappedHeight > plainHeight)
        assertEquals(
            AnnotationRubyLayout.RUBY_SECOND_ROW_CELLS,
            wrappedHeight - plainHeight,
            1e-6f,
        )
    }

    @Test
    fun `夹注括号内外字距与占格可查`() {
        // 红点：括号内外气口被压成 0，或占格漏算气口，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "甲", note = "相国")),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Laid)
        val placement = (decision as AnnotationDecision.Laid).placements.first()
        val note = placement.note
        assertNotNull(note)
        note!!
        assertEquals("相国", note.noteText)
        assertEquals(AnnotationRubyLayout.NOTE_OUTER_GAP_CELLS, note.outerGapCells, 1e-6f)
        assertEquals(AnnotationRubyLayout.NOTE_INNER_GAP_CELLS, note.innerGapCells, 1e-6f)
        val expectedOccupied = 2 * AnnotationRubyLayout.NOTE_FONT_RATIO +
            2 * AnnotationRubyLayout.NOTE_OUTER_GAP_CELLS +
            2 * AnnotationRubyLayout.NOTE_INNER_GAP_CELLS
        assertEquals(expectedOccupied, note.occupiedCells, 1e-6f)
    }

    @Test
    fun `注音过密整体转后缀标注`() {
        // 红点：超上限注音仍逐字铺上方，密排挤爆槽位；或后缀丢读音，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(
                unit(0, "晋", ruby = listOf("jìn")),
                unit(1, "文", ruby = listOf("wén")),
                unit(2, "之", ruby = listOf("zhī")),
                unit(3, "之", ruby = listOf("zhī")),
            ),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Degraded)
        val degraded = decision as AnnotationDecision.Degraded
        assertTrue(degraded.suffixForm.contains("晋（jìn）"))
        assertTrue(degraded.suffixForm.contains("之（zhī）"))
        assertTrue(degraded.reason.contains("密"))
    }

    @Test
    fun `基准字号为 0 判数据不足`() {
        // 红点：0 字号被当成默认字号继续排版，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "晋", ruby = listOf("jìn"))),
            baseFontSizePx = 0f,
        )
        assertTrue(decision is AnnotationDecision.InsufficientData)
        assertTrue((decision as AnnotationDecision.InsufficientData).reason.contains("0"))
    }

    @Test
    fun `注音空串判数据不足`() {
        // 红点：空注音被静默当成无注音落位，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "晋", ruby = listOf(""))),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.InsufficientData)
        assertTrue((decision as AnnotationDecision.InsufficientData).reason.contains("空串"))
    }

    @Test
    fun `单字多注首注落上方其余读音留存备选`() {
        // 红点：多注被自行消歧丢掉次注，或次注顶替首注，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "传", ruby = listOf("zhuàn", "chuán"))),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Laid)
        val placement = (decision as AnnotationDecision.Laid).placements.first()
        assertEquals("zhuàn", placement.ruby)
        assertEquals(listOf("chuán"), placement.alternatives)
    }

    @Test
    fun `负基线抬升判数据不足`() {
        // 红点：负抬升被截到 0 继续排版，几何非法被静默兜底，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "晋", ruby = listOf("jìn"))),
            baseFontSizePx = 18f,
            requestedLiftCells = -0.2f,
        )
        assertTrue(decision is AnnotationDecision.InsufficientData)
        assertTrue((decision as AnnotationDecision.InsufficientData).reason.contains("抬升"))
    }

    @Test
    fun `纯夹注无注音按正文排`() {
        // 红点：无注音单元被造一个空注音占格，或夹注丢失，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "甲", note = "府主簿")),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Laid)
        val placement = (decision as AnnotationDecision.Laid).placements.first()
        assertNull(placement.ruby)
        assertEquals(0f, placement.occupiedCells, 1e-6f)
        assertNotNull(placement.note)
    }

    @Test
    fun `同输入两次决策结果确定一致`() {
        // 红点：决策含随机 / 顺序漂移，两次结果不等，本断言红。
        val units = listOf(
            unit(0, "晋", ruby = listOf("jìn")),
            unit(1, "甲", note = "相国"),
        )
        val first = AnnotationRubyLayout.plan(units, baseFontSizePx = 18f)
        val second = AnnotationRubyLayout.plan(units, baseFontSizePx = 18f)
        assertEquals(first, second)
    }

    @Test
    fun `注音换行后仍超宽转后缀标注`() {
        // 红点：超长读音硬挂上方溢出槽位，或后缀丢读音，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "甲", ruby = listOf("abcdefgh"))),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.Degraded)
        val degraded = decision as AnnotationDecision.Degraded
        assertTrue(degraded.suffixForm.contains("甲（abcdefgh）"))
        assertTrue(degraded.reason.contains("超长"))
    }

    @Test
    fun `空单元列表判数据不足`() {
        // 红点：空列表被兜底成空行落位，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = emptyList(),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.InsufficientData)
        assertTrue((decision as AnnotationDecision.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `夹注空串判数据不足`() {
        // 红点：空夹注被静默当成无夹注，本断言红。
        val decision = AnnotationRubyLayout.plan(
            units = listOf(unit(0, "甲", note = "")),
            baseFontSizePx = 18f,
        )
        assertTrue(decision is AnnotationDecision.InsufficientData)
        assertTrue((decision as AnnotationDecision.InsufficientData).reason.contains("空串"))
    }
}
