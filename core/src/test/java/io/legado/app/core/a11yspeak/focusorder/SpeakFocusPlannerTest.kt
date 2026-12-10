package io.legado.app.core.a11yspeak.focusorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读焦点链规划单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：不可聚焦跳过、同 id 去重、跨栏阅读序、显式阅读序优先、
 * 确定性并列兜底、锚点一次性回跳；每条用例标注「改坏哪条规则会让它红」。
 */
class SpeakFocusPlannerTest {

    /** 夹具快捷构造焦点项。 */
    private fun item(
        id: String,
        column: Int = 0,
        row: Int = 0,
        readingSeq: Int = -1,
        focusable: Boolean = true,
        role: FocusRole = FocusRole.BODY,
        label: String = "",
    ) = FocusItem(id = id, role = role, column = column, row = row, readingSeq = readingSeq, focusable = focusable, label = label)

    /** 取就绪链；非 Ready 直接失败，避免后续断言空指针。 */
    private fun ready(result: SpeakFocusPlanner.PlanResult): SpeakFocusPlanner.PlanResult.Ready =
        when (result) {
            is SpeakFocusPlanner.PlanResult.Ready -> result
            is SpeakFocusPlanner.PlanResult.EmptyChain -> error("期望 Ready，实际 EmptyChain")
        }

    @Test
    fun `空列表返回空链态`() {
        // 红点：空输入抛异常或落 Ready，本用例红。
        val result = SpeakFocusPlanner.plan(emptyList(), nowMs = 1L)
        assertTrue(result is SpeakFocusPlanner.PlanResult.EmptyChain)
    }

    @Test
    fun `全不可聚焦返回空链态`() {
        // 红点：禁用 / 不可见节点仍进链，本用例红。
        val result = SpeakFocusPlanner.plan(
            listOf(item("a", focusable = false), item("b", focusable = false)),
            nowMs = 2L,
        )
        assertTrue(result is SpeakFocusPlanner.PlanResult.EmptyChain)
    }

    @Test
    fun `不可聚焦项跳过并计数留痕`() {
        // 红点：跳过数记错，或可聚焦项被误跳，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(
                listOf(item("a", focusable = false), item("b"), item("c", focusable = false)),
                nowMs = 3L,
            ),
        )
        assertEquals(2, result.trace.skippedUnfocusable)
        assertEquals(1, result.ordered.size)
    }

    @Test
    fun `跨栏先左栏后右栏`() {
        // 红点：双栏版面按行横向串读，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(
                listOf(item("左", column = 0, row = 1), item("右", column = 1, row = 0)),
                nowMs = 4L,
            ),
        )
        assertEquals("左", result.ordered.first().item.id)
        assertEquals("右", result.ordered.last().item.id)
    }

    @Test
    fun `同栏内按行号自上而下`() {
        // 红点：同栏内行序颠倒，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(
                listOf(item("下", column = 0, row = 1), item("上", column = 0, row = 0)),
                nowMs = 5L,
            ),
        )
        assertEquals("上", result.ordered.first().item.id)
        assertEquals("下", result.ordered.last().item.id)
    }

    @Test
    fun `显式阅读序优先于栏行几何序`() {
        // 红点：几何序压过显式阅读序，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(
                listOf(
                    item("后", column = 0, row = 0, readingSeq = 5),
                    item("先", column = 1, row = 0, readingSeq = 1),
                ),
                nowMs = 6L,
            ),
        )
        assertEquals("先", result.ordered.first().item.id)
        assertEquals("后", result.ordered.last().item.id)
    }

    @Test
    fun `同 id 重复只保留首条并计数`() {
        // 红点：重复 id 占两个链位，或去重计数漏记，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(
                listOf(item("x"), item("x"), item("y")),
                nowMs = 7L,
            ),
        )
        assertEquals(2, result.ordered.size)
        assertEquals(1, result.trace.duplicateSkipped)
    }

    @Test
    fun `就绪链首末锚点进留痕`() {
        // 红点：首末 id 留痕记错或留空串，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(listOf(item("甲"), item("乙"), item("丙")), nowMs = 8L),
        )
        // 同栏同行、无显式阅读序时按 id 字典序（compareTo 码点）：丙(4E19) < 乙(4E59) < 甲(7532)，链首为丙。
        assertEquals("丙", result.trace.firstId)
        assertEquals("丙", result.trace.lastId)
    }

    @Test
    fun `同栏同行并列按 id 字典序兜底`() {
        // 红点：并列项顺序随哈希漂移，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(
                listOf(item("b"), item("a")),
                nowMs = 9L,
            ),
        )
        assertEquals("a", result.ordered.first().item.id)
        assertEquals("b", result.ordered.last().item.id)
    }

    @Test
    fun `无重复时去重计数记零`() {
        // 红点：无重复也虚报去重数，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(listOf(item("a"), item("b")), nowMs = 10L),
        )
        assertEquals(0, result.trace.duplicateSkipped)
    }

    @Test
    fun `同输入两次链序逐字一致`() {
        // 红点：非纯函数，两次链序不一致，本用例红。
        val first = ready(SpeakFocusPlanner.plan(listOf(item("a", 0, 1), item("b", 1, 0)), nowMs = 11L))
        val second = ready(SpeakFocusPlanner.plan(listOf(item("a", 0, 1), item("b", 1, 0)), nowMs = 11L))
        assertEquals(first.ordered.map { it.item.id }, second.ordered.map { it.item.id })
    }

    @Test
    fun `焦点项标签原样保留`() {
        // 红点：标签被改写或丢弃，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(listOf(item("a", label = "章节标题")), nowMs = 12L),
        )
        assertEquals("章节标题", result.ordered.single().item.label)
    }

    @Test
    fun `链接项作为可聚焦节点进链`() {
        // 红点：链接类角色被规则性排除，本用例红。
        val result = ready(
            SpeakFocusPlanner.plan(
                listOf(item("注脚链接", role = FocusRole.LINK)),
                nowMs = 13L,
            ),
        )
        assertEquals(FocusRole.LINK, result.ordered.single().item.role)
    }

    @Test
    fun `无锚点回跳返回无锚点结论`() {
        // 红点：无记忆锚点时回跳抛异常或落恢复结论，本用例红。
        val verdict = AnchorReturn.back(AnchorReturn.AnchorHistory())
        assertTrue(verdict.first is AnchorReturn.AnchorVerdict.NoSaved)
    }

    @Test
    fun `记忆锚点后回跳落回原位`() {
        // 红点：回跳转错锚点，或锚点 id 序号记错，本用例红。
        val history = AnchorReturn.AnchorHistory().remember(AnchorReturn.AnchorPoint(anchorId = "注脚", seq = 4))
        val verdict = AnchorReturn.back(history)
        val restored = verdict.first as AnchorReturn.AnchorVerdict.Restored
        assertEquals("注脚", restored.anchor.anchorId)
        assertEquals(4, restored.anchor.seq)
    }

    @Test
    fun `回跳一次性清空锚点二次返回无锚点`() {
        // 红点：回跳后锚点残留，二次返回落回旧位置，本用例红。
        val history = AnchorReturn.AnchorHistory().remember(AnchorReturn.AnchorPoint(anchorId = "注脚", seq = 4))
        val (_, afterFirst) = AnchorReturn.back(history)
        val second = AnchorReturn.back(afterFirst)
        assertTrue(second.first is AnchorReturn.AnchorVerdict.NoSaved)
    }
}
