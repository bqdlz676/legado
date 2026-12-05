package io.legado.app.core.text.layout.justify

import io.legado.app.core.text.layout.justify.CharKind.HANZI
import io.legado.app.core.text.layout.justify.CharKind.HANZI_PUNCT
import io.legado.app.core.text.layout.justify.CharKind.DIGIT
import io.legado.app.core.text.layout.justify.CharKind.LATIN
import io.legado.app.core.text.layout.justify.CharKind.WHITESPACE
import io.legado.app.core.text.layout.justify.Indent.Policy as IndentPolicy
import io.legado.app.core.text.layout.justify.MixedSpacing.Policy as SpacingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行内对齐内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：Left 不拉伸、Justify 满宽、段尾 / 单字不拉伸、超限回退 Left、
 * 首行 / 悬挂缩进、中西 1/4 间隙可关、数字单位免隙、统计一致。每条用例标注「改坏哪条生产
 * 规则会让它红」。
 */
class JustifierTest {

    /** 夹具参考字宽：混排间隙与半字宽上限都按它折算。 */
    private val charWidth = 10f

    /** 夹具：单字符槽。 */
    private fun slot(ch: Char, kind: CharKind): CharSlot = CharSlot(ch, kind)

    /** 夹具：一串汉字槽。 */
    private fun hanzi(vararg chars: Char): List<CharSlot> =
        chars.map { slot(it, HANZI) }

    /** 夹具：行输入；字宽统一取 [charWidth]，段首默认 true、段尾默认 false。 */
    private fun input(
        line: List<CharSlot>,
        availableWidth: Float,
        isStart: Boolean = true,
        isEnd: Boolean = false,
    ): JustifyInput = JustifyInput(
        line = line,
        isParagraphStart = isStart,
        isParagraphEnd = isEnd,
        availableWidth = availableWidth,
        widthOf = { charWidth },
    )

    @Test
    fun `left 对齐余量留行末字间不拉伸`() {
        val line = hanzi('山', '行', '见', '远')
        val result = Justifier.align(input(line, availableWidth = 60f), mode = Justifier.AlignMode.LEFT, charWidth = charWidth)

        assertFalse(result.stretched)
        assertFalse(result.overflow)
        assertEquals(0f, result.slots[0].trailingGap, 0.001f)
        assertEquals(0f, result.slots[1].trailingGap, 0.001f)
        assertEquals(0f, result.slots[2].trailingGap, 0.001f)
        val last = result.slots.last()
        assertEquals(40f, last.x + last.width, 0.001f)
        assertEquals(20f, result.trailingSlack, 0.001f)
    }

    @Test
    fun `justify 满宽铺满容差一分以内`() {
        val line = hanzi('山', '行', '见', '远')
        val result = Justifier.align(input(line, availableWidth = 50f), charWidth = charWidth)

        assertTrue(result.stretched)
        val last = result.slots.last()
        assertEquals(50f, last.x + last.width, 0.01f)
        // 单处拉伸不得超过半字宽（5f），超限即判 overflow。
        result.slots.forEach { assertTrue(it.trailingGap <= charWidth * Justifier.MAX_STRETCH_RATIO + 0.001f) }
    }

    @Test
    fun `段尾行两端对齐也不拉伸`() {
        val line = hanzi('山', '行', '见', '远')
        val result = Justifier.align(input(line, availableWidth = 50f, isEnd = true), charWidth = charWidth)

        assertFalse(result.stretched)
        val last = result.slots.last()
        assertEquals(40f, last.x + last.width, 0.001f)
    }

    @Test
    fun `单字成行不拉伸`() {
        val line = hanzi('山')
        val result = Justifier.align(input(line, availableWidth = 60f), charWidth = charWidth)

        assertFalse(result.stretched)
        val last = result.slots.last()
        assertEquals(10f, last.x + last.width, 0.001f)
    }

    @Test
    fun `候选位不足超限回退左对齐并标 overflow`() {
        // 两字仅一个候选位，单处上限半字宽 5f；余量 40f 远超容量。
        val line = hanzi('山', '行')
        val result = Justifier.align(input(line, availableWidth = 60f), charWidth = charWidth)

        assertTrue(result.overflow)
        assertFalse(result.stretched)
        assertEquals(10f, result.slots[1].x, 0.001f)
    }

    @Test
    fun `首行缩进两字宽且缩进不占拉伸预算`() {
        val policy = IndentPolicy(firstLineChars = 2, hanging = false)
        val line = hanzi('山', '行', '见', '远')
        val result = Justifier.align(
            input(line, availableWidth = 70f, isStart = true),
            indent = policy,
            charWidth = charWidth,
        )

        assertEquals(20f, result.slots[0].x, 0.001f)
        assertTrue(result.stretched)
        // 拉伸目标宽 = 可用宽 − 首行缩进 = 50f；末字贴版心右沿 70f。
        val last = result.slots.last()
        assertEquals(70f, last.x + last.width, 0.01f)
    }

    @Test
    fun `悬挂缩进首行顶格其余行整体右移`() {
        val policy = IndentPolicy(firstLineChars = 2, hanging = true)
        val line = hanzi('山', '行', '见', '远')
        val first = Justifier.align(input(line, availableWidth = 60f, isStart = true), indent = policy, charWidth = charWidth)
        val rest = Justifier.align(input(line, availableWidth = 60f, isStart = false), indent = policy, charWidth = charWidth)

        assertEquals(0f, first.slots[0].x, 0.001f)
        assertEquals(20f, rest.slots[0].x, 0.001f)
    }

    @Test
    fun `汉字与半角间补四分之一字宽且可整体关闭`() {
        val line = listOf(slot('山', HANZI), slot('a', LATIN))

        val on = Justifier.align(input(line, availableWidth = 40f), spacing = SpacingPolicy.ENABLED, charWidth = charWidth)
        assertEquals(charWidth * MixedSpacing.CJK_LATIN_GAP_RATIO, on.slots[0].trailingGap, 0.001f)

        val off = Justifier.align(input(line, availableWidth = 40f), spacing = SpacingPolicy.DISABLED, charWidth = charWidth)
        assertEquals(0f, off.slots[0].trailingGap, 0.001f)
    }

    @Test
    fun `数字与其单位之间不加间隙`() {
        val line = listOf(slot('1', DIGIT), slot('k', LATIN))
        val result = Justifier.align(input(line, availableWidth = 40f), charWidth = charWidth)

        assertEquals(0f, result.slots[0].trailingGap, 0.001f)
    }

    @Test
    fun `统计拉伸行数 overflow 行数与平均拉伸量一致`() {
        val stretchedA = JustifyResult(emptyList(), trailingSlack = 0f, stretched = true, overflow = false, stretchAmount = 10f)
        val stretchedB = JustifyResult(emptyList(), trailingSlack = 0f, stretched = true, overflow = false, stretchAmount = 20f)
        val overflowLine = JustifyResult(emptyList(), trailingSlack = 0f, stretched = false, overflow = true, stretchAmount = 0f)

        val stats = JustifyStatsFactory.summarize(listOf(stretchedA, stretchedB, overflowLine))

        assertEquals(3, stats.lineCount)
        assertEquals(2, stats.stretchedLineCount)
        assertEquals(1, stats.overflowLineCount)
        assertEquals(15f, stats.averageStretch, 0.001f)
    }

    @Test
    fun `center 居中与 right 右对齐余量落位`() {
        val line = hanzi('山', '行', '见', '远')

        val center = Justifier.align(input(line, availableWidth = 60f), mode = Justifier.AlignMode.CENTER, charWidth = charWidth)
        assertEquals(10f, center.slots[0].x, 0.001f)

        val right = Justifier.align(input(line, availableWidth = 60f), mode = Justifier.AlignMode.RIGHT, charWidth = charWidth)
        assertEquals(20f, right.slots[0].x, 0.001f)
    }

    @Test
    fun `标点后空白计入拉伸位`() {
        val line = listOf(
            slot('山', HANZI),
            slot('，', HANZI_PUNCT),
            slot(' ', WHITESPACE),
            slot('远', HANZI),
        )
        val result = Justifier.align(input(line, availableWidth = 50f), charWidth = charWidth)

        assertTrue(result.stretched)
        val last = result.slots.last()
        assertEquals(50f, last.x + last.width, 0.01f)
    }
}
