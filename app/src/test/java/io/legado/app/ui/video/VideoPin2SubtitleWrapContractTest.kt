package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB222 · 字幕折行（SubtitleWrapState / SubtitleWrapper）决策表回归 pin 测试。
 *
 * 本件只钉既有行为，不引入新语义：每条断言注释标注被 pin 的源码文件与行号；只用公开签名
 * （[SubtitleWrapper.wrap] / [SubtitleWrapper.reduce] 与公开状态、原因码、策略常量），
 * 不反射私有成员、不新增 API。纯 JVM，不引平台 / androidx / 阅读页包类型。
 * 行宽 / 行数阈值沿用既有实现，不新增口径。
 *
 * 覆盖口径：策略常量现值、短文本不折、行宽临界端点、行宽 0 / 负值拒绝、空 / 纯空白拒绝、
 * 代理对单字超宽拒绝、中文逐字折两行、超两行保留前两行并显式计数、避头标点回上行、
 * 次行溢出计数不丢字、同输入幂等与确定序、事件归并与直调一致。
 */
class VideoPin2SubtitleWrapContractTest {

    private val wrapper = SubtitleWrapper

    private fun noWrap(state: SubtitleWrapState) = state as SubtitleWrapState.NoWrapNeeded

    private fun two(state: SubtitleWrapState) = state as SubtitleWrapState.WrappedTwoLines

    private fun multi(state: SubtitleWrapState) = state as SubtitleWrapState.WrappedMultiLines

    private fun rejected(state: SubtitleWrapState) = state as SubtitleWrapState.Rejected

    @Test
    fun `policyConstants_pinnedToExistingSourceValues`() {
        // pin: SubtitleWrapState.kt:29 默认最大行宽 = 16 代码单元；沿用既有实现，不新增口径。
        assertEquals(16, SubtitleWrapPolicy.DEFAULT_MAX_LINE_WIDTH)
        // pin: SubtitleWrapState.kt:37 产品约束上屏最多行数 = 2；沿用既有实现，不新增口径。
        assertEquals(2, SubtitleWrapPolicy.MAX_LINES)
    }

    @Test
    fun `mainPath_shortText_noWrapNeeded`() {
        // pin: SubtitleWrapper.kt:87-88 单物理行且长度 <= 行宽 → NoWrapNeeded。
        val state = wrapper.wrap("你好世界", 8)

        assertTrue(state is SubtitleWrapState.NoWrapNeeded)
        assertEquals("你好世界", noWrap(state).line.text)
        assertEquals(4, noWrap(state).line.charCount)
    }

    @Test
    fun `boundary_exactWidth_noWrap`() {
        // pin: SubtitleWrapper.kt:87 行宽判断含端点：长度恰等于行宽不折。
        val state = wrapper.wrap("一二三四五六七八九十", 10)

        assertTrue(state is SubtitleWrapState.NoWrapNeeded)
        assertEquals(10, noWrap(state).line.charCount)
    }

    @Test
    fun `reject_zeroAndNegativeLineWidth`() {
        // pin: SubtitleWrapper.kt:39-48 行宽 <= 0 → IllegalLineWidth；:40-41 负行宽分支；:42-43 零行宽分支。
        val zero = wrapper.wrap("你好", 0)
        val zeroReason = rejected(zero).reason as SubtitleWrapRejectReason.IllegalLineWidth
        assertEquals(0, zeroReason.attempted)

        val negative = wrapper.wrap("你好", -2)
        val negativeReason = rejected(negative).reason as SubtitleWrapRejectReason.IllegalLineWidth
        assertEquals(-2, negativeReason.attempted)
    }

    @Test
    fun `reject_emptyAndBlankText`() {
        // pin: SubtitleWrapper.kt:53-59 折叠后无有效字符 → EmptyText。
        assertTrue(rejected(wrapper.wrap("", 8)).reason is SubtitleWrapRejectReason.EmptyText)
        assertTrue(
            rejected(wrapper.wrap("   \t  ", 8)).reason is SubtitleWrapRejectReason.EmptyText,
        )
    }

    @Test
    fun `reject_surrogatePairTooWide_atWidthOne`() {
        // pin: SubtitleWrapper.kt:62-71 不可拆单元超宽 → SingleCharTooWide；
        // :160-169 代理对占 2 代码单元，行宽 1 容不下。
        val state = wrapper.wrap("\uD83D\uDE00", 1)
        val reason = rejected(state).reason as SubtitleWrapRejectReason.SingleCharTooWide
        assertEquals(1, reason.attemptedWidth)
        assertTrue(reason.atomDesc.isNotEmpty())
    }

    @Test
    fun `mainPath_chineseTwoLines_wrapsByChar`() {
        // pin: SubtitleWrapper.kt:90 单物理行超宽进入两行折；:109-113 按字符边界切分。
        val state = wrapper.wrap("一二三四五六七八九十一二三四五六七八九十", 10)

        val lines = two(state)
        assertEquals("一二三四五六七八九十", lines.first.text)
        assertEquals("一二三四五六七八九十", lines.second.text)
        assertFalse(lines.overflow)
        assertEquals(0, lines.truncatedChars)
    }

    @Test
    fun `upperLimit_multiLines_keepsFirstTwoCountsDropped`() {
        // pin: SubtitleWrapper.kt:74-82 物理行数 > MAX_LINES：保留前两行，余下字符显式计数不静默丢字。
        val state = wrapper.wrap("第一行\n第二行\n第三行", 16)

        val lines = multi(state)
        assertEquals(3, lines.lineCount)
        assertEquals(2, lines.lines.size)
        assertEquals(3, lines.truncatedChars)
        assertEquals("第一行", lines.lines[0].text)
        assertEquals("第二行", lines.lines[1].text)
    }

    @Test
    fun `headForbidden_punctPulledBackToFirstLine`() {
        // pin: SubtitleWrapper.kt:115-118 次行首字属避头集时并回上行；SubtitleWrapState.kt:45-49 避头集登记。
        val state = wrapper.wrap("一二三，五六七八", 3)

        val lines = two(state)
        assertEquals("一二三，", lines.first.text)
        assertEquals("五六七八", lines.second.text)
        assertFalse(lines.second.text[0] in SubtitleWrapPolicy.HEAD_FORBIDDEN)
    }

    @Test
    fun `overflowTwoLines_countedWithoutDrop`() {
        // pin: SubtitleWrapper.kt:122-123 次行超宽显式计数溢出；字符全部保留不丢弃。
        val state = wrapper.wrap("supercalifragilistic", 8)

        val lines = two(state)
        assertTrue(lines.overflow)
        assertEquals(4, lines.truncatedChars)
        assertEquals("supercal", lines.first.text)
        assertEquals("ifragilistic", lines.second.text)
        assertEquals("supercalifragilistic", lines.first.text + lines.second.text)
    }

    @Test
    fun `idempotent_sameInputTwiceAndRepeatedCallsEqual`() {
        // pin: SubtitleWrapper.kt:9 纯函数：同一输入多次裁决必得同一结果，序只依赖原文顺序。
        val first = wrapper.wrap("你好hello世界，今天天气不错", 8)
        val second = wrapper.wrap("你好hello世界，今天天气不错", 8)
        assertEquals(first, second)

        val repeated = List(5) { wrapper.wrap("字幕折行顺序确定性测试文本", 7) }
        repeated.forEach { assertEquals(repeated.first(), it) }
    }

    @Test
    fun `reduceDispatch_matchesDirectWrap`() {
        // pin: SubtitleWrapper.kt:21-24 WrapRequest 事件分发到 wrap；直调与归并结果一致。
        val direct = wrapper.wrap("事件归并折行测试", 6)
        val viaEvent = wrapper.reduce(
            SubtitleWrapState.NoWrapNeeded(SubtitleWrapLine("")),
            SubtitleWrapEvent.WrapRequest("事件归并折行测试", 6),
        )
        assertEquals(direct, viaEvent)
    }
}
