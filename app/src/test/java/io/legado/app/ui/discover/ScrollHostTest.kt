package io.legado.app.ui.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-249 [ScrollHostStore] 单测：三态兜底、卡槽回填、副作用登记。
 * 断言全部针对具体状态值，不写恒真断言。
 */
class ScrollHostTest {

    private class RecordingSideEffects : ScrollHostSideEffects {
        var refreshCount: Int = 0
        var retryCount: Int = 0

        override fun onRefreshRequested() { refreshCount++ }
        override fun onRetryRequested() { retryCount++ }
    }

    @Test
    fun `初始为无数据态 无加载无失败`() {
        val store = ScrollHostStore()
        assertTrue(store.isEmpty())
        assertFalse(store.isLoading())
        assertFalse(store.isFailed())
    }

    @Test
    fun `初始卡槽位数为 0`() {
        assertEquals(0, ScrollHostStore().slotCount())
    }

    @Test
    fun `Load 进入加载态`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Load)
        assertTrue(store.isLoading())
    }

    @Test
    fun `Refresh 登记刷新副作用`() {
        val effects = RecordingSideEffects()
        val store = ScrollHostStore(effects)
        store.dispatch(ScrollHostAction.Refresh)
        assertEquals(1, effects.refreshCount)
        assertTrue(store.isLoading())
    }

    @Test
    fun `Retry 登记重试副作用`() {
        val effects = RecordingSideEffects()
        val store = ScrollHostStore(effects)
        store.dispatch(ScrollHostAction.Retry)
        assertEquals(1, effects.retryCount)
    }

    @Test
    fun `Loaded 非空清单落就绪态并回填卡槽`() {
        val store = ScrollHostStore()
        val slots = listOf(
            ScrollCardSlot("a", "今日", false),
            ScrollCardSlot("b", "人物", false),
        )
        store.dispatch(ScrollHostAction.Loaded(slots))
        assertFalse(store.isEmpty())
        assertFalse(store.isFailed())
        assertEquals(2, store.slotCount())
    }

    @Test
    fun `Loaded 空清单落无数据态`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Loaded(emptyList()))
        assertTrue(store.isEmpty())
        assertEquals(0, store.slotCount())
    }

    @Test
    fun `Failed 落失败态并登记具体原因`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Failed("网络超时：发现页装载失败"))
        assertTrue(store.isFailed())
        assertEquals("网络超时：发现页装载失败", store.currentError())
    }

    @Test
    fun `失败后 Retry 回到加载态`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Failed("数据源不可用"))
        store.dispatch(ScrollHostAction.Retry)
        assertTrue(store.isLoading())
        assertFalse(store.isFailed())
    }

    @Test
    fun `就绪态槽位顺序与回填一致`() {
        val store = ScrollHostStore()
        val slots = listOf(
            ScrollCardSlot("x", "地点", true),
            ScrollCardSlot("y", "书籍", false),
            ScrollCardSlot("z", "专题", false),
        )
        store.dispatch(ScrollHostAction.Loaded(slots))
        assertEquals(listOf("x", "y", "z"), store.state.slots.map { it.id })
    }

    @Test
    fun `失败不摘除已回填卡槽位`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Loaded(listOf(ScrollCardSlot("k", "典故", false))))
        store.dispatch(ScrollHostAction.Failed("二次刷新失败"))
        assertEquals(1, store.slotCount())
    }

    @Test
    fun `Loaded 成功后失败原因清空`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Failed("先失败一次"))
        store.dispatch(ScrollHostAction.Loaded(listOf(ScrollCardSlot("ok", "恢复", false))))
        assertEquals(null, store.currentError())
    }

    @Test
    fun `副作用桩刷新与重试分别计数不串`() {
        val effects = RecordingSideEffects()
        val store = ScrollHostStore(effects)
        store.dispatch(ScrollHostAction.Refresh)
        store.dispatch(ScrollHostAction.Retry)
        assertEquals(1, effects.refreshCount)
        assertEquals(1, effects.retryCount)
    }

    @Test
    fun `快照不可变 内部清单改写不回读`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Loaded(listOf(ScrollCardSlot("m", "卡片", false))))
        val first = store.state.slots
        store.dispatch(ScrollHostAction.Loaded(emptyList()))
        assertEquals(1, first.size)
    }

    @Test
    fun `加载态非无数据非失败`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Load)
        assertFalse(store.isEmpty())
        assertFalse(store.isFailed())
    }

    @Test
    fun `失败态错误文案可被装配层角标消费`() {
        val store = ScrollHostStore()
        store.dispatch(ScrollHostAction.Failed("骨架 + 重试"))
        assertTrue(store.currentError()!!.isNotEmpty())
    }
}
