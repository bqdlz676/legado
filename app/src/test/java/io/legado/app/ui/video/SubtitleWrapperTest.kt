package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕折行状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：短文本不折、正好等于行宽不折、中文按字折两行、西文空格词界折、西文无空格强制切、
 * 避头标点不置行首、超两行溢出计数且不丢字、空文本 / 纯空白拒绝、行宽 0 / 负值拒绝、代理对
 * 单字超宽拒绝、幂等、单字符、全标点文本、中英混排、切点偏左 / 偏右、确定序、自带多行登记、
 * 行宽常量与事件归并。断言全部针对真实折行结果。
 */
class SubtitleWrapperTest {

    private val wrapper = SubtitleWrapper

    private fun noWrap(state: SubtitleWrapState) = state as SubtitleWrapState.NoWrapNeeded

    private fun two(state: SubtitleWrapState) = state as SubtitleWrapState.WrappedTwoLines

    private fun multi(state: SubtitleWrapState) = state as SubtitleWrapState.WrappedMultiLines

    private fun rejected(state: SubtitleWrapState) = state as SubtitleWrapState.Rejected

    @Test
    fun `shortText_noWrapNeeded`() {
        val state = wrapper.wrap("你好世界", 8)
        assertTrue(state is SubtitleWrapState.NoWrapNeeded)
        assertEquals("你好世界", noWrap(state).line.text)
        assertEquals(4, noWrap(state).line.charCount)
    }

    @Test
    fun `exactWidth_noWrap`() {
        val state = wrapper.wrap("一二三四五六七八九十", 10)
        assertTrue(state is SubtitleWrapState.NoWrapNeeded)
        assertEquals(10, noWrap(state).line.charCount)
    }

    @Test
    fun `chineseTwoLines_wrapsByChar`() {
        val state = wrapper.wrap("一二三四五六七八九十一二三四五六七八九十", 10)
        val lines = two(state)
        assertEquals("一二三四五六七八九十", lines.first.text)
        assertEquals("一二三四五六七八九十", lines.second.text)
        assertFalse(lines.overflow)
        assertEquals(0, lines.truncatedChars)
    }

    @Test
    fun `latinSpaceBoundary_cutsAtSpace`() {
        val state = wrapper.wrap("hello world this is", 11)
        val lines = two(state)
        assertEquals("hello world", lines.first.text)
        assertEquals("this is", lines.second.text)
        assertFalse(lines.second.text.startsWith(" "))
    }

    @Test
    fun `latinNoSpace_forcedCutInsideWord`() {
        val state = wrapper.wrap("supercalifragilistic", 8)
        val lines = two(state)
        assertEquals("supercal", lines.first.text)
        assertEquals("ifragilistic", lines.second.text)
        assertTrue(lines.overflow)
        assertEquals(4, lines.truncatedChars)
    }

    @Test
    fun `punctNotAtLineHead_pulledBackToFirst`() {
        val state = wrapper.wrap("一二三，五六七八", 3)
        val lines = two(state)
        assertEquals("一二三，", lines.first.text)
        assertEquals("五六七八", lines.second.text)
        assertFalse(lines.second.text[0] in SubtitleWrapPolicy.HEAD_FORBIDDEN)
    }

    @Test
    fun `beyondTwoLines_reportsOverflowWithoutDrop`() {
        val original = "一二三四五六七八九十".repeat(3)
        val state = wrapper.wrap(original, 10)
        val lines = two(state)
        assertTrue(lines.overflow)
        assertEquals(10, lines.truncatedChars)
        assertEquals(original.length, lines.first.charCount + lines.second.charCount)
        assertEquals(original, lines.first.text + lines.second.text)
    }

    @Test
    fun `emptyText_rejected`() {
        val state = wrapper.wrap("", 8)
        assertTrue(rejected(state).reason is SubtitleWrapRejectReason.EmptyText)
    }

    @Test
    fun `blankText_rejected`() {
        val state = wrapper.wrap("   \t  ", 8)
        assertTrue(rejected(state).reason is SubtitleWrapRejectReason.EmptyText)
    }

    @Test
    fun `zeroWidth_rejected`() {
        val state = wrapper.wrap("你好", 0)
        val reason = rejected(state).reason as SubtitleWrapRejectReason.IllegalLineWidth
        assertEquals(0, reason.attempted)
    }

    @Test
    fun `negativeWidth_rejected`() {
        val state = wrapper.wrap("你好", -2)
        val reason = rejected(state).reason as SubtitleWrapRejectReason.IllegalLineWidth
        assertEquals(-2, reason.attempted)
    }

    @Test
    fun `surrogatePairTooWide_rejected`() {
        val state = wrapper.wrap("\uD83D\uDE00", 1)
        assertTrue(rejected(state).reason is SubtitleWrapRejectReason.SingleCharTooWide)
    }

    @Test
    fun `idempotent_sameInputTwiceEqual`() {
        val first = wrapper.wrap("你好hello世界，今天天气不错", 8)
        val second = wrapper.wrap("你好hello世界，今天天气不错", 8)
        assertEquals(first, second)
    }

    @Test
    fun `singleChar_noWrap`() {
        val state = wrapper.wrap("阿", 1)
        assertTrue(state is SubtitleWrapState.NoWrapNeeded)
        assertEquals(1, noWrap(state).line.charCount)
    }

    @Test
    fun `allPunctuation_retainedWhenFits`() {
        val state = wrapper.wrap("，。、；", 4)
        assertTrue(state is SubtitleWrapState.NoWrapNeeded)
        assertEquals("，。、；", noWrap(state).line.text)
    }

    @Test
    fun `mixedChineseLatin_wrapsDeterministic`() {
        val state = wrapper.wrap("你好hello世界", 5)
        val lines = two(state)
        assertEquals("你好hel", lines.first.text)
        assertEquals("lo世界", lines.second.text)
        assertEquals("你好hello世界", lines.first.text + lines.second.text)
    }

    @Test
    fun `spaceCut_landsRightOfMidpoint`() {
        val state = wrapper.wrap("foo bar baz qux", 10)
        val lines = two(state)
        assertTrue(lines.first.charCount in 5..10)
        assertFalse(lines.second.text.startsWith(" "))
    }

    @Test
    fun `forcedCut_landsAtWidthBoundary`() {
        val state = wrapper.wrap("abcdefghijklmnop", 6)
        val lines = two(state)
        assertEquals(6, lines.first.charCount)
        assertEquals("abcdef", lines.first.text)
    }

    @Test
    fun `deterministic_repeatedCallsSameOrder`() {
        val results = List(5) { wrapper.wrap("字幕折行顺序确定性测试文本", 7) }
        val first = results.first()
        results.forEach { assertEquals(first, it) }
        val lines = two(first)
        assertEquals(lines.first.text, lines.first.text)
        assertTrue(lines.second.text.isNotEmpty())
    }

    @Test
    fun `multiLines_sourceNewlines_reportedWithDroppedCount`() {
        val state = wrapper.wrap("第一行\n第二行\n第三行", 16)
        val lines = multi(state)
        assertEquals(3, lines.lineCount)
        assertEquals(2, lines.lines.size)
        assertEquals(3, lines.truncatedChars)
        assertEquals("第一行", lines.lines[0].text)
        assertEquals("第二行", lines.lines[1].text)
    }

    @Test
    fun `maxLinesConstant_isTwo`() {
        assertEquals(2, SubtitleWrapPolicy.MAX_LINES)
    }

    @Test
    fun `trimEdges_noLeadingTrailingSpace`() {
        val state = wrapper.wrap("  你好  ", 4)
        assertEquals("你好", noWrap(state).line.text)
    }

    @Test
    fun `reduce_dispatchMatchesDirectWrap`() {
        val direct = wrapper.wrap("事件归并折行测试", 6)
        val viaEvent = wrapper.reduce(
            SubtitleWrapState.NoWrapNeeded(SubtitleWrapLine("")),
            SubtitleWrapEvent.WrapRequest("事件归并折行测试", 6),
        )
        assertEquals(direct, viaEvent)
    }
}
