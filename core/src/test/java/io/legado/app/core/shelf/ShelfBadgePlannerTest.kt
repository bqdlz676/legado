package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架卡片右上徽标显示规则裁决器单测：锁定零进度未读 / 进度中在读 / 满进度已读完、
 * 一致优先与优先级取前列、隐藏计数、进度越界 / 类型重复 / 空白 id / 空集 / 负容量拒收、
 * 幂等、单徽标、类型序稳定、边界进度 1、大样本抽样、确定序回放。纯 JVM，无 android / ui 依赖。
 */
class ShelfBadgePlannerTest {

    @Test
    fun `零进度-派生并展示未读`() {
        // 断言①：进度 0 派生未读，候选未读一致展示，无隐藏。
        val state = ShelfBadgePlanner.plan("b1", 0, listOf(ShelfBadgeType.UNREAD))
        val shown = displayed(state)
        assertEquals(ShelfBadgeType.UNREAD, shown.derived)
        assertEquals(listOf(ShelfBadgeType.UNREAD), shown.displayed.map { it.type })
        assertTrue(shown.displayed.first().agreesWithProgress)
        assertEquals(0, shown.hidden.size)
    }

    @Test
    fun `进度中-派生并展示在读`() {
        // 断言②：进度 50% 派生在读，候选在读一致展示。
        val state = ShelfBadgePlanner.plan("b2", 50, listOf(ShelfBadgeType.READING))
        val shown = displayed(state)
        assertEquals(ShelfBadgeType.READING, shown.derived)
        assertEquals(listOf(ShelfBadgeType.READING), shown.displayed.map { it.type })
    }

    @Test
    fun `满进度-派生并展示已读完`() {
        // 断言③：进度 100% 派生已读完，候选已读完一致展示。
        val state = ShelfBadgePlanner.plan("b3", 100, listOf(ShelfBadgeType.FINISHED))
        val shown = displayed(state)
        assertEquals(ShelfBadgeType.FINISHED, shown.derived)
        assertEquals(listOf(ShelfBadgeType.FINISHED), shown.displayed.map { it.type })
    }

    @Test
    fun `阈值边界-进度1为在读`() {
        // 断言④：进度 1 既非 0 也非 100，按在读处理；0 与 100 两端分别落未读 / 已读完。
        assertEquals(ShelfBadgeType.READING, ShelfBadgePlanner.deriveBadge(1))
        assertEquals(ShelfBadgeType.UNREAD, ShelfBadgePlanner.deriveBadge(0))
        assertEquals(ShelfBadgeType.FINISHED, ShelfBadgePlanner.deriveBadge(100))
    }

    @Test
    fun `多徽标-一致优先再按优先级取前二`() {
        // 断言⑤：满进度下已读完一致居首；剩余槽位按优先级补位，未读(70) 先于在读(40)。
        val state = ShelfBadgePlanner.plan(
            bookId = "b4",
            progressPercent = 100,
            badges = listOf(ShelfBadgeType.UNREAD, ShelfBadgeType.READING, ShelfBadgeType.FINISHED),
            maxDisplay = 2,
        )
        val shown = displayed(state)
        assertEquals(
            listOf(ShelfBadgeType.FINISHED, ShelfBadgeType.UNREAD),
            shown.displayed.map { it.type },
        )
        assertTrue(shown.displayed.first().agreesWithProgress)
        assertTrue(!shown.displayed[1].agreesWithProgress)
    }

    @Test
    fun `隐藏计数-单槽只留最高优先其余逐项留痕`() {
        // 断言⑥：容量 1 时一致徽标占槽，两枚不一致徽标全部隐藏并计数，禁静默丢弃。
        val state = ShelfBadgePlanner.plan(
            bookId = "b5",
            progressPercent = 100,
            badges = listOf(ShelfBadgeType.FINISHED, ShelfBadgeType.UNREAD, ShelfBadgeType.READING),
            maxDisplay = 1,
        )
        val shown = displayed(state)
        assertEquals(1, shown.displayed.size)
        assertEquals(2, shown.hidden.size)
        assertTrue(shown.hidden.all { it.reason == ShelfBadgeHideReason.INCOMPATIBLE_PROGRESS })
    }

    @Test
    fun `已读完优先于未读-单槽取已读完`() {
        // 断言⑦：同槽位竞争，已读完优先级 100 高于未读 70，未读降入隐藏。
        val state = ShelfBadgePlanner.plan(
            bookId = "b6",
            progressPercent = 100,
            badges = listOf(ShelfBadgeType.UNREAD, ShelfBadgeType.FINISHED),
            maxDisplay = 1,
        )
        val shown = displayed(state)
        assertEquals(ShelfBadgeType.FINISHED, shown.displayed.first().type)
        assertEquals(listOf(ShelfBadgeType.UNREAD), shown.hidden.map { it.type })
    }

    @Test
    fun `进度负-拒绝`() {
        // 断言⑧：进度 -1 越下界，落进度越界拒绝，不落截断零进度。
        val rejected = rejected(
            ShelfBadgePlanner.plan("b7", -1, listOf(ShelfBadgeType.UNREAD)),
        )
        assertEquals(ShelfBadgeRejectReason.PROGRESS_OUT_OF_RANGE, rejected.reason)
        assertEquals("b7", rejected.offendingBookId)
    }

    @Test
    fun `进度大于100-拒绝`() {
        // 断言⑨：进度 101 越上界，落进度越界拒绝。
        val rejected = rejected(
            ShelfBadgePlanner.plan("b8", 101, listOf(ShelfBadgeType.FINISHED)),
        )
        assertEquals(ShelfBadgeRejectReason.PROGRESS_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `徽标类型重复-拒绝并带涉案类型`() {
        // 断言⑩：同一类型出现两次，不静默去重，拒绝并回传涉案类型。
        val rejected = rejected(
            ShelfBadgePlanner.plan(
                bookId = "b9",
                progressPercent = 0,
                badges = listOf(ShelfBadgeType.UNREAD, ShelfBadgeType.UNREAD),
            ),
        )
        assertEquals(ShelfBadgeRejectReason.DUPLICATE_BADGE_TYPE, rejected.reason)
        assertEquals(ShelfBadgeType.UNREAD, rejected.offendingType)
    }

    @Test
    fun `书籍id空白-拒绝`() {
        // 断言⑪：空串与纯空格均落空白 id 拒绝，不造空白归属徽标。
        val blank = rejected(ShelfBadgePlanner.plan("", 0, listOf(ShelfBadgeType.UNREAD)))
        assertEquals(ShelfBadgeRejectReason.BLANK_BOOK_ID, blank.reason)
        val spaces = rejected(ShelfBadgePlanner.plan("   ", 0, listOf(ShelfBadgeType.UNREAD)))
        assertEquals(ShelfBadgeRejectReason.BLANK_BOOK_ID, spaces.reason)
    }

    @Test
    fun `徽标集为空-拒绝`() {
        // 断言⑫：空候选集是入参缺集，落空集拒绝，不等同无边空态。
        val rejected = rejected(ShelfBadgePlanner.plan("b10", 50, emptyList()))
        assertEquals(ShelfBadgeRejectReason.EMPTY_BADGE_SET, rejected.reason)
    }

    @Test
    fun `幂等-同一输入两次裁决逐字段相等`() {
        // 断言⑬：裁决器不持有可变状态，同输入两次结果数据类逐字段相等。
        val badges = listOf(ShelfBadgeType.READING, ShelfBadgeType.FINISHED, ShelfBadgeType.UNREAD)
        val first = ShelfBadgePlanner.plan("b11", 60, badges, maxDisplay = 2)
        val second = ShelfBadgePlanner.plan("b11", 60, badges, maxDisplay = 2)
        assertEquals(first, second)
    }

    @Test
    fun `单徽标-展示一枚无隐藏`() {
        // 断言⑭：单一候选且与进度一致，展示一枚、隐藏列表为空。
        val state = ShelfBadgePlanner.plan("b12", 30, listOf(ShelfBadgeType.READING))
        val shown = displayed(state)
        assertEquals(1, shown.displayed.size)
        assertEquals(0, shown.hidden.size)
    }

    @Test
    fun `类型序稳定-乱序输入输出序固定`() {
        // 断言⑮：候选输入乱序，输出按「一致优先、优先级降序、声明序」固定排列。
        val state = ShelfBadgePlanner.plan(
            bookId = "b13",
            progressPercent = 100,
            badges = listOf(ShelfBadgeType.READING, ShelfBadgeType.FINISHED, ShelfBadgeType.UNREAD),
            maxDisplay = 3,
        )
        val shown = displayed(state)
        assertEquals(
            listOf(ShelfBadgeType.FINISHED, ShelfBadgeType.UNREAD, ShelfBadgeType.READING),
            shown.displayed.map { it.type },
        )
    }

    @Test
    fun `确定序-反转候选输入展示类型一致`() {
        // 断言⑯：结果不依赖输入遍历序；正反两次输入，展示类型列表逐枚相等。
        val forward = ShelfBadgePlanner.plan(
            "b14", 100,
            listOf(ShelfBadgeType.FINISHED, ShelfBadgeType.UNREAD, ShelfBadgeType.READING),
        )
        val backward = ShelfBadgePlanner.plan(
            "b14", 100,
            listOf(ShelfBadgeType.READING, ShelfBadgeType.UNREAD, ShelfBadgeType.FINISHED),
        )
        assertEquals(
            displayed(forward).displayed.map { it.type },
            displayed(backward).displayed.map { it.type },
        )
    }

    @Test
    fun `大样本抽样-二百本裁决计数与派生不变量逐项成立`() {
        // 断言⑰：批量裁决不串号、不漏隐藏；展示数 + 隐藏数 = 候选数，派生与进度一致。
        val types = ShelfBadgeType.values()
        for (index in 0 until 200) {
            val progress = index % 101
            val badges = types.take(1 + (index % types.size)).let { prefix ->
                if (index % 2 == 0) prefix else prefix.reversed()
            }
            val state = ShelfBadgePlanner.plan("b-$index", progress, badges, maxDisplay = 2)
            val derived = ShelfBadgePlanner.deriveBadge(progress)
            when (state) {
                is ShelfBadgeState.Displayed -> {
                    assertEquals(derived, state.derived)
                    assertEquals(badges.size, state.displayed.size + state.hidden.size)
                    assertTrue(state.displayed.size <= ShelfBadgeLimits.MAX_DISPLAY_BADGES)
                }
                is ShelfBadgeState.None -> {
                    assertEquals(derived, state.derived)
                    assertEquals(badges.size, state.hidden.size)
                }
                is ShelfBadgeState.Rejected -> assertTrue(false)
            }
        }
    }

    @Test
    fun `无边-容量为零全部隐藏并计数`() {
        // 断言⑱：容量 0 时一致候选也不展示，落无边态，隐藏数等于候选总数。
        val state = ShelfBadgePlanner.plan(
            bookId = "b15",
            progressPercent = 50,
            badges = listOf(ShelfBadgeType.READING),
            maxDisplay = 0,
        )
        assertTrue(state is ShelfBadgeState.None)
        val none = state as ShelfBadgeState.None
        assertEquals(1, none.hidden.size)
        assertEquals(ShelfBadgeHideReason.CAPACITY_EXCEEDED, none.hidden.first().reason)
    }

    @Test
    fun `容量为负-拒绝`() {
        // 断言⑲：展示枚数上限为负，落非法容量拒绝，不猜默认容量。
        val rejected = rejected(
            ShelfBadgePlanner.plan("b16", 50, listOf(ShelfBadgeType.READING), maxDisplay = -1),
        )
        assertEquals(ShelfBadgeRejectReason.INVALID_CAPACITY, rejected.reason)
    }

    @Test
    fun `事件入口-Plan事件与直调结果等价`() {
        // 断言⑳：事件入口不另立规则，与直调裁决逐字段相等。
        val event = ShelfBadgeEvent.Plan(
            bookId = "b17",
            progressPercent = 80,
            badges = listOf(ShelfBadgeType.READING, ShelfBadgeType.UNREAD),
            maxDisplay = 2,
        )
        val viaEvent = ShelfBadgePlanner.plan(event)
        val direct = ShelfBadgePlanner.plan("b17", 80, listOf(ShelfBadgeType.READING, ShelfBadgeType.UNREAD), 2)
        assertEquals(direct, viaEvent)
    }

    /** 取已显示态；非 Displayed 直接断言失败。 */
    private fun displayed(state: ShelfBadgeState): ShelfBadgeState.Displayed {
        assertTrue(state is ShelfBadgeState.Displayed)
        return state as ShelfBadgeState.Displayed
    }

    /** 取拒绝态；非 Rejected 直接断言失败。 */
    private fun rejected(state: ShelfBadgeState): ShelfBadgeState.Rejected {
        assertTrue(state is ShelfBadgeState.Rejected)
        return state as ShelfBadgeState.Rejected
    }
}
