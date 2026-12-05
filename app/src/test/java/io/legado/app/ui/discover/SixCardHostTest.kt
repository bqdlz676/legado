package io.legado.app.ui.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-250 [SixCardStore] 单测：六类空态卡占位、三态兜底、FU-202 依赖缺失壳回读。
 */
class SixCardHostTest {

    @Test
    fun `六类槽位初始全部在位`() {
        val store = SixCardStore()
        assertEquals(6, CardKind.entries.size)
        assertTrue(store.allEmptySlotsPresent())
    }

    @Test
    fun `初始每一类均为空态卡 占位不摘除`() {
        val store = SixCardStore()
        CardKind.entries.forEach { kind ->
            val slot = store.cardOf(kind)
            assertEquals(kind, slot.kind)
            assertEquals(CardSlotInteraction.EMPTY, slot.interaction)
        }
    }

    @Test
    fun `空态卡标题给具体占位文案`() {
        val store = SixCardStore()
        assertEquals("今日暂无内容", store.cardOf(CardKind.TODAY).title)
        assertEquals("暂无人物推荐", store.cardOf(CardKind.PERSON).title)
        assertEquals("暂无地点推荐", store.cardOf(CardKind.PLACE).title)
        assertEquals("暂无典故推荐", store.cardOf(CardKind.ALLUSION).title)
        assertEquals("暂无书籍推荐", store.cardOf(CardKind.BOOK).title)
        assertEquals("暂无专题推荐", store.cardOf(CardKind.TOPIC).title)
    }

    @Test
    fun `Loaded 回填某类后该卡转常态`() {
        val store = SixCardStore()
        store.dispatch(
            SixCardAction.Loaded(
                listOf(SixCardSlot(CardKind.BOOK, "史记", "史部", CardSlotInteraction.IDLE))
            )
        )
        assertEquals(CardSlotInteraction.IDLE, store.cardOf(CardKind.BOOK).interaction)
        assertEquals("史记", store.cardOf(CardKind.BOOK).title)
    }

    @Test
    fun `未覆盖类别保留空态卡`() {
        val store = SixCardStore()
        store.dispatch(
            SixCardAction.Loaded(
                listOf(SixCardSlot(CardKind.TOPIC, "专题一", "", CardSlotInteraction.IDLE))
            )
        )
        assertEquals(CardSlotInteraction.EMPTY, store.cardOf(CardKind.PERSON).interaction)
        assertTrue(store.allEmptySlotsPresent())
    }

    @Test
    fun `Reload 进入加载态`() {
        val store = SixCardStore()
        store.dispatch(SixCardAction.Reload)
        assertTrue(store.isLoading())
    }

    @Test
    fun `Failed 落失败态并登记原因`() {
        val store = SixCardStore()
        store.dispatch(SixCardAction.Failed("卡片容器数据缺失"))
        assertTrue(store.isFailed())
        assertEquals("卡片容器数据缺失", store.currentError())
    }

    @Test
    fun `初始为无数据态`() {
        val store = SixCardStore()
        assertTrue(store.isEmpty())
        assertFalse(store.isLoading())
        assertFalse(store.isFailed())
    }

    @Test
    fun `Select 不抛异常且不改写槽位`() {
        val store = SixCardStore()
        store.dispatch(SixCardAction.Select(CardKind.PLACE))
        assertEquals(CardSlotInteraction.EMPTY, store.cardOf(CardKind.PLACE).interaction)
    }

    @Test
    fun `空态卡计数初始为六`() {
        assertEquals(6, SixCardStore().emptySlotCount())
    }

    @Test
    fun `Loaded 后落就绪态`() {
        val store = SixCardStore()
        store.dispatch(
            SixCardAction.Loaded(
                listOf(SixCardSlot(CardKind.ALLUSION, "典故", "", CardSlotInteraction.IDLE))
            )
        )
        assertFalse(store.isEmpty())
        assertFalse(store.isFailed())
    }

    @Test
    fun `FU-202 适配壳默认不可用 标记依赖缺失`() {
        val store = SixCardStore()
        assertFalse(store.containerAvailable())
        assertTrue(store.containerDescription().contains("依赖缺失"))
    }

    @Test
    fun `依赖缺失壳不提供容器行为`() {
        val adapter: CardContainerBehaviorAdapter = MissingCardContainerAdapter
        assertFalse(adapter.available)
        assertTrue(adapter.describe().contains("FU-202"))
    }

    @Test
    fun `失败后六类槽位仍齐全`() {
        val store = SixCardStore()
        store.dispatch(SixCardAction.Failed("整批装载失败"))
        assertEquals(6, store.state.cards.size)
        assertTrue(store.allEmptySlotsPresent())
    }

    @Test
    fun `快照卡面映射键集恒等于六类枚举`() {
        val store = SixCardStore()
        assertEquals(CardKind.entries.toSet(), store.state.cards.keys)
    }

    @Test
    fun `回填多类互不串位`() {
        val store = SixCardStore()
        store.dispatch(
            SixCardAction.Loaded(
                listOf(
                    SixCardSlot(CardKind.TODAY, "今日一", "", CardSlotInteraction.IDLE),
                    SixCardSlot(CardKind.PERSON, "人物一", "", CardSlotInteraction.IDLE),
                )
            )
        )
        assertEquals("今日一", store.cardOf(CardKind.TODAY).title)
        assertEquals("人物一", store.cardOf(CardKind.PERSON).title)
        assertEquals(CardSlotInteraction.EMPTY, store.cardOf(CardKind.PLACE).interaction)
    }
}
