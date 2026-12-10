package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕断行状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：短文本单行、恰好放满、需两行、空白处断、标点处断、无空白无标点硬断、两行仍放不下省略、
 * 单字超行宽拒绝、空文本 / 纯空白拒绝、行宽非正拒绝、行数上限非法拒绝、文本超硬上限拒绝、幂等、
 * 宽窄字符混排、代理对不被拆断、确定序、事件归并、半角权重、常量锚点、关闭省略时保留溢出。
 * 断言全部针对真实断行结果，权重口径全角 2 / 半角 1。
 */
class SubtitleLineWrapperTest {

    private val wrapper = SubtitleLineWrapper

    private fun wrapped(state: SubtitleLineWrapState) = state as SubtitleLineWrapState.Wrapped

    private fun rejected(state: SubtitleLineWrapState) = state as SubtitleLineWrapState.Rejected

    @Test
    fun `shortText_fitsSingleLine`() {
        val state = wrapper.wrap("你好世界", maxLineWeight = 10)
        assertTrue(state is SubtitleLineWrapState.Wrapped)
        val result = wrapped(state)
        assertEquals(1, result.lines.size)
        assertEquals("你好世界", result.lines.first().text)
        assertEquals(8, result.lines.first().weight)
        assertFalse(result.ellipsized)
        assertEquals(0, result.overflowWeight)
    }

    @Test
    fun `exactWeight_fitsWithoutWrap`() {
        val state = wrapper.wrap("abcd", maxLineWeight = 4)
        val result = wrapped(state)
        assertEquals(1, result.lines.size)
        assertEquals("abcd", result.lines.first().text)
        assertEquals(4, result.lines.first().weight)
    }

    @Test
    fun `longText_needsTwoLines`() {
        val state = wrapper.wrap("一二三四五六七八", maxLineWeight = 8)
        val result = wrapped(state)
        assertEquals(2, result.lines.size)
        assertEquals("一二三四", result.lines[0].text)
        assertEquals("五六七八", result.lines[1].text)
        assertEquals(8, result.lines[0].weight)
        assertEquals(8, result.lines[1].weight)
    }

    @Test
    fun `breakAtNearestWhitespace`() {
        val state = wrapper.wrap("hello world", maxLineWeight = 6)
        val result = wrapped(state)
        assertEquals(2, result.lines.size)
        assertEquals("hello", result.lines[0].text)
        assertEquals("world", result.lines[1].text)
        assertFalse(result.lines[1].text.startsWith(" "))
    }

    @Test
    fun `breakAfterPunctuationWhenNoWhitespace`() {
        val state = wrapper.wrap("你好，世界", maxLineWeight = 6)
        val result = wrapped(state)
        assertEquals(2, result.lines.size)
        assertEquals("你好，", result.lines[0].text)
        assertEquals("世界", result.lines[1].text)
    }

    @Test
    fun `hardBreakWhenNoWhitespaceNoPunctuation`() {
        val state = wrapper.wrap("一二三四五六", maxLineWeight = 4)
        val result = wrapped(state)
        assertEquals(2, result.lines.size)
        assertEquals("一二", result.lines[0].text)
        assertTrue(result.lines[0].text.all { it != ' ' && it !in "，。、；：？！" })
    }

    @Test
    fun `overflowAfterLineLimit_ellipsizedAndMarked`() {
        val state = wrapper.wrap("一二三四五六七八九十十一", maxLineWeight = 4)
        val result = wrapped(state)
        assertTrue(result.ellipsized)
        assertTrue(result.lines.last().text.endsWith(SubtitleLineWrapPolicy.ELLIPSIS))
        assertTrue(result.overflowWeight > 0)
        assertEquals(2, result.lines.size)
    }

    @Test
    fun `singleCharWeightOverLineWidth_rejected`() {
        val state = wrapper.wrap("你", maxLineWeight = 1)
        assertTrue(state is SubtitleLineWrapState.Rejected)
        val reason = rejected(state).reason
        assertTrue(reason is SubtitleLineWrapRejectReason.SingleCharTooWide)
        assertEquals(1, (reason as SubtitleLineWrapRejectReason.SingleCharTooWide).attemptedWidth)
    }

    @Test
    fun `emptyText_rejected`() {
        val state = wrapper.wrap("", maxLineWeight = 8)
        val reason = rejected(state).reason
        val emptyReason = reason as SubtitleLineWrapRejectReason.EmptyText
        assertTrue(emptyReason.detail.isNotBlank())
    }

    @Test
    fun `blankText_rejected`() {
        val state = wrapper.wrap("   \t  ", maxLineWeight = 8)
        assertTrue(rejected(state).reason is SubtitleLineWrapRejectReason.EmptyText)
    }

    @Test
    fun `lineWidthZeroOrNegative_rejected`() {
        val zero = wrapper.wrap("你好", maxLineWeight = 0)
        assertTrue(rejected(zero).reason is SubtitleLineWrapRejectReason.IllegalLineWidth)
        val negative = wrapper.wrap("你好", maxLineWeight = -3)
        val reason = rejected(negative).reason as SubtitleLineWrapRejectReason.IllegalLineWidth
        assertEquals(-3, reason.attempted)
    }

    @Test
    fun `lineCountLimitIllegal_rejected`() {
        val tooFew = wrapper.wrap("你好", maxLineWeight = 8, maxLines = 0)
        assertTrue(rejected(tooFew).reason is SubtitleLineWrapRejectReason.IllegalLineCountLimit)
        val tooMany = wrapper.wrap("你好", maxLineWeight = 8, maxLines = 3)
        val reason = rejected(tooMany).reason as SubtitleLineWrapRejectReason.IllegalLineCountLimit
        assertEquals(3, reason.attempted)
    }

    @Test
    fun `textOverHardLimit_rejected`() {
        val longText = "一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十"
        val state = wrapper.wrap(longText, maxLineWeight = 20)
        val reason = rejected(state).reason as SubtitleLineWrapRejectReason.TextOverHardLimit
        assertTrue(reason.weight > SubtitleLineWrapPolicy.MAX_TEXT_WEIGHT)
        assertEquals(SubtitleLineWrapPolicy.MAX_TEXT_WEIGHT, reason.limit)
    }

    @Test
    fun `wrap_isIdempotent`() {
        val first = wrapped(wrapper.wrap("ab中文cd 你好世界", maxLineWeight = 6))
        val second = wrapped(wrapper.wrap("ab中文cd 你好世界", maxLineWeight = 6))
        assertEquals(first.lines.map { it.text }, second.lines.map { it.text })
        assertEquals(first.lines.map { it.weight }, second.lines.map { it.weight })
        assertEquals(first.ellipsized, second.ellipsized)
        assertEquals(first.overflowWeight, second.overflowWeight)
    }

    @Test
    fun `mixedFullAndHalfWidth_weightedCorrectly`() {
        val state = wrapper.wrap("ab中文cd", maxLineWeight = 6)
        val result = wrapped(state)
        assertEquals(2, result.lines.size)
        assertEquals("ab中文", result.lines[0].text)
        assertEquals(6, result.lines[0].weight)
        assertEquals("cd", result.lines[1].text)
        assertEquals(2, result.lines[1].weight)
    }

    @Test
    fun `surrogatePair_isNotSplit`() {
        val state = wrapper.wrap("😀😀", maxLineWeight = 2)
        val result = wrapped(state)
        assertEquals(2, result.lines.size)
        assertEquals("😀", result.lines[0].text)
        assertEquals("😀", result.lines[1].text)
        assertEquals(2, result.lines[0].text.length)
        assertEquals(2, result.lines[1].text.length)
    }

    @Test
    fun `sameInput_sameDeterministicOrder`() {
        val a = wrapped(wrapper.wrap("hello world 你好世界", maxLineWeight = 7))
        val b = wrapped(wrapper.wrap("hello world 你好世界", maxLineWeight = 7))
        assertEquals(a.lines.map { it.text }, b.lines.map { it.text })
    }

    @Test
    fun `reduce_dispatchesWrapRequest`() {
        val event = SubtitleLineWrapEvent.WrapRequest("你好世界", maxLineWeight = 8)
        val viaReduce = wrapped(wrapper.reduce(SubtitleLineWrapState.Rejected(
            SubtitleLineWrapRejectReason.EmptyText("初始态"),
        ), event))
        val direct = wrapped(wrapper.wrap("你好世界", maxLineWeight = 8))
        assertEquals(direct.lines.map { it.text }, viaReduce.lines.map { it.text })
    }

    @Test
    fun `halfWidthLatin_weightIsOne`() {
        val result = wrapped(wrapper.wrap("abc", maxLineWeight = 3))
        assertEquals(3, result.lines.first().weight)
    }

    @Test
    fun `policyConstants_anchorValues`() {
        assertEquals(1, SubtitleLineWrapPolicy.MIN_LINES)
        assertEquals(2, SubtitleLineWrapPolicy.MAX_LINES)
        assertEquals(2, SubtitleLineWrapPolicy.WEIGHT_FULL_WIDTH)
        assertEquals(1, SubtitleLineWrapPolicy.WEIGHT_HALF_WIDTH)
        assertEquals("…", SubtitleLineWrapPolicy.ELLIPSIS)
    }

    @Test
    fun `ellipsisDisabled_keepsOverflowInLastLine`() {
        val state = wrapper.wrap("一二三四五六七八", maxLineWeight = 4, allowEllipsis = false)
        val result = wrapped(state)
        assertFalse(result.ellipsized)
        assertTrue(result.overflowWeight > 0)
        assertTrue(result.lines.last().weight > 4)
    }
}
