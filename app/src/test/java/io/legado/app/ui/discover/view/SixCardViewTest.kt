package io.legado.app.ui.discover.view

import io.legado.app.ui.discover.CardKind
import io.legado.app.ui.discover.CardSlotInteraction
import io.legado.app.ui.discover.ScrollPhase
import io.legado.app.ui.discover.SixCardSlot
import io.legado.app.ui.discover.SixCardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-250 [SixCardVisualPlan] 单测：六类空态卡占位（槽位不摘除）、三态骨架、
 * 回填透传与确定性。断言均给具体期望值。
 */
class SixCardViewTest {

    private fun emptyCards(): Map<CardKind, SixCardSlot> =
        CardKind.entries.associateWith { kind ->
            SixCardSlot(kind, SixCardVisualPlan.emptyTitle(kind), "", CardSlotInteraction.EMPTY)
        }

    private fun state(
        cards: Map<CardKind, SixCardSlot> = emptyCards(),
        phase: ScrollPhase = ScrollPhase.EMPTY,
        error: String? = null,
    ): SixCardState = SixCardState(cards = cards, phase = phase, error = error)

    @Test
    fun `任何阶段六类行齐全 槽位不摘除`() {
        listOf(ScrollPhase.EMPTY, ScrollPhase.LOADING, ScrollPhase.READY, ScrollPhase.ERROR)
            .forEach { phase ->
                val plan = SixCardVisualPlan.plan(state(phase = phase))
                assertEquals(CardKind.entries.size, plan.rows.size)
                assertTrue(plan.allSlotsPresent)
            }
    }

    @Test
    fun `初始六类均为空态卡`() {
        val plan = SixCardVisualPlan.plan(state())
        assertEquals(6, plan.emptyCardCount)
        assertTrue(plan.rows.all { it.empty })
    }

    @Test
    fun `行顺序恒等于六类枚举顺序`() {
        val plan = SixCardVisualPlan.plan(state())
        assertEquals(CardKind.entries.toList(), plan.rows.map { it.kind })
    }

    @Test
    fun `空态标题六类文案具体`() {
        assertEquals("今日暂无内容", SixCardVisualPlan.emptyTitle(CardKind.TODAY))
        assertEquals("暂无人物推荐", SixCardVisualPlan.emptyTitle(CardKind.PERSON))
        assertEquals("暂无地点推荐", SixCardVisualPlan.emptyTitle(CardKind.PLACE))
        assertEquals("暂无典故推荐", SixCardVisualPlan.emptyTitle(CardKind.ALLUSION))
        assertEquals("暂无书籍推荐", SixCardVisualPlan.emptyTitle(CardKind.BOOK))
        assertEquals("暂无专题推荐", SixCardVisualPlan.emptyTitle(CardKind.TOPIC))
    }

    @Test
    fun `回填常态卡标题副标题透传`() {
        val cards = emptyCards() + mapOf(
            CardKind.BOOK to SixCardSlot(CardKind.BOOK, "史记", "史部", CardSlotInteraction.IDLE),
        )
        val plan = SixCardVisualPlan.plan(state(cards, ScrollPhase.READY))
        val book = plan.rows.first { it.kind == CardKind.BOOK }
        assertEquals("史记", book.title)
        assertEquals("史部", book.subtitle)
        assertEquals(CardSlotInteraction.IDLE, book.interaction)
        assertFalse(book.empty)
    }

    @Test
    fun `未覆盖类别保留空态卡`() {
        val cards = emptyCards() + mapOf(
            CardKind.TOPIC to SixCardSlot(CardKind.TOPIC, "专题一", "", CardSlotInteraction.IDLE),
        )
        val plan = SixCardVisualPlan.plan(state(cards, ScrollPhase.READY))
        assertTrue(plan.rows.first { it.kind == CardKind.PERSON }.empty)
        assertEquals(5, plan.emptyCardCount)
    }

    @Test
    fun `加载态行标骨架`() {
        val plan = SixCardVisualPlan.plan(state(phase = ScrollPhase.LOADING))
        assertTrue(plan.rows.all { it.skeleton })
    }

    @Test
    fun `失败态行骨架且错误文案带入`() {
        val plan = SixCardVisualPlan.plan(state(phase = ScrollPhase.ERROR, error = "容器数据缺失"))
        assertTrue(plan.rows.all { it.skeleton })
        assertEquals("容器数据缺失", plan.errorMessage)
    }

    @Test
    fun `空态卡计数统计 EMPTY 交互`() {
        val cards = emptyCards() + mapOf(
            CardKind.PERSON to SixCardSlot(CardKind.PERSON, "人物一", "", CardSlotInteraction.IDLE),
            CardKind.PLACE to SixCardSlot(CardKind.PLACE, "地点一", "", CardSlotInteraction.LOADING),
        )
        assertEquals(4, SixCardVisualPlan.emptyCardCount(state(cards)))
    }

    @Test
    fun `六类槽位全部在位判定为真`() {
        assertTrue(SixCardVisualPlan.allSlotsPresent(state()))
    }

    @Test
    fun `类别中文标签六类闭合`() {
        assertEquals("今日", SixCardVisualPlan.kindLabel(CardKind.TODAY))
        assertEquals("人物", SixCardVisualPlan.kindLabel(CardKind.PERSON))
        assertEquals("地点", SixCardVisualPlan.kindLabel(CardKind.PLACE))
        assertEquals("典故", SixCardVisualPlan.kindLabel(CardKind.ALLUSION))
        assertEquals("书籍", SixCardVisualPlan.kindLabel(CardKind.BOOK))
        assertEquals("专题", SixCardVisualPlan.kindLabel(CardKind.TOPIC))
    }

    @Test
    fun `rowFor 按类别回读`() {
        val plan = SixCardVisualPlan.plan(state())
        val row = SixCardVisualPlan.rowFor(state(), CardKind.ALLUSION)
        assertEquals(CardKind.ALLUSION, row.kind)
        assertEquals(plan.rows.first { it.kind == CardKind.ALLUSION }, row)
    }

    @Test
    fun `就绪态常态行非骨架`() {
        val cards = emptyCards() + mapOf(
            CardKind.BOOK to SixCardSlot(CardKind.BOOK, "书", "", CardSlotInteraction.IDLE),
        )
        val plan = SixCardVisualPlan.plan(state(cards, ScrollPhase.READY))
        assertFalse(plan.rows.first { it.kind == CardKind.BOOK }.skeleton)
    }

    @Test
    fun `同状态两次方案相等 纯函数确定性`() {
        val host = state(phase = ScrollPhase.READY)
        assertEquals(SixCardVisualPlan.plan(host), SixCardVisualPlan.plan(host))
    }

    @Test
    fun `缺类兜底补空态卡 不整卡摘除`() {
        val plan = SixCardVisualPlan.plan(state(cards = emptyMap(), phase = ScrollPhase.READY))
        assertEquals(6, plan.rows.size)
        assertTrue(plan.rows.all { it.interaction == CardSlotInteraction.EMPTY })
        assertNull(plan.errorMessage)
    }
}
