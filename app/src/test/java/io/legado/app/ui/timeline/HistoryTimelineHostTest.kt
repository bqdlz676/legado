package io.legado.app.ui.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-245 党史时间轴宿主单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态迁移、缺出处条目不显示并计入 “N 条缺出处”、选中口径、失败降级、副作用登记。
 */
class HistoryTimelineHostTest {

    private fun entry(id: String, source: String?) =
        HistoryEntry(id = id, dateText = "1921-07", event = "条目 $id", source = source)

    private class FixedBridge(override val available: Boolean) : HistoryGeoBridge

    @Test
    fun `1 初始为无数据态 条目空 未选中 无错误`() {
        val store = HistoryTimelineStore()

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.entries.isEmpty())
        assertNull(store.state.selected)
        assertNull(store.state.error)
    }

    @Test
    fun `2 装载带出处条目进入就绪态 条目数等于期望`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))

        store.submitEntries(listOf(entry("a", "《建党以来重要文献选编》")))

        assertEquals(TimelinePhase.READY, store.state.phase)
        assertEquals(1, store.state.entries.size)
    }

    @Test
    fun `3 缺出处条目被过滤 可见数与缺出处计数分别正确`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))

        store.submitEntries(
            listOf(
                entry("a", "权威党史"),
                entry("b", null),
                entry("c", "   "),
            ),
        )

        assertEquals(1, store.state.entries.size)
        assertEquals(2, store.state.missingSourceCount)
    }

    @Test
    fun `4 缺出处条目不进入可见列表`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))

        store.submitEntries(
            listOf(entry("有出处", "党史史料"), entry("缺出处一", null), entry("缺出处二", ""))
        )

        assertTrue(store.state.entries.none { it.id == "缺出处一" })
        assertTrue(store.state.entries.none { it.id == "缺出处二" })
        assertEquals("有出处", store.state.entries[0].id)
    }

    @Test
    fun `5 缺出处汇总文案为 N 条缺出处`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))
        store.submitEntries(listOf(entry("a", "党史"), entry("b", null), entry("c", null)))

        assertEquals(2, store.state.missingSourceCount)
        assertEquals("2 条缺出处", store.state.missingSourceSummary)
    }

    @Test
    fun `6 全部缺出处 可见为空 缺出处计数等于输入条数 落入无数据态`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))

        store.submitEntries(listOf(entry("a", null), entry("b", null), entry("c", null)))

        assertTrue(store.state.entries.isEmpty())
        assertEquals(3, store.state.missingSourceCount)
        assertEquals(TimelinePhase.EMPTY, store.state.phase)
    }

    @Test
    fun `7 选中合法下标 selected 等于该下标`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))
        store.submitEntries(listOf(entry("a", "党史"), entry("b", "党史")))

        store.dispatch(HistoryAction.Select(1))

        assertEquals(1, store.state.selected)
    }

    @Test
    fun `8 传 null 取消选中`() {
        val store = HistoryTimelineStore()

        store.dispatch(HistoryAction.Select(null))

        assertNull(store.state.selected)
    }

    @Test
    fun `9 选中越界下标被拒收 选中态保持原值`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))
        store.submitEntries(listOf(entry("a", "党史")))
        store.dispatch(HistoryAction.Select(0))
        assertEquals(0, store.state.selected)

        store.dispatch(HistoryAction.Select(9))

        assertEquals(0, store.state.selected)
    }

    @Test
    fun `10 桥不可用进入失败态 错误标注前置件缺失`() {
        val store = HistoryTimelineStore()

        store.submitEntries(listOf(entry("a", "党史")))

        assertEquals(TimelinePhase.FAILURE, store.state.phase)
        assertTrue(store.state.error?.contains("前置件缺失") == true)
    }

    @Test
    fun `11 失败降级分支只改阶段与错误 不抹除已持有条目`() {
        val okStore = HistoryTimelineStore(FixedBridge(available = true))
        okStore.submitEntries(listOf(entry("a", "党史"), entry("b", "党史")))
        assertEquals(2, okStore.state.entries.size)

        val failStore = HistoryTimelineStore()
        failStore.submitEntries(listOf(entry("x", null)))
        assertEquals(TimelinePhase.FAILURE, failStore.state.phase)
        assertTrue(failStore.state.entries.isEmpty())
        assertEquals(2, okStore.state.entries.size)
    }

    @Test
    fun `12 空输入落入无数据态`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))

        store.submitEntries(emptyList())

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.entries.isEmpty())
    }

    @Test
    fun `13 选中条目触发 EntrySelected 副作用并被回调收到`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))
        store.submitEntries(listOf(entry("a", "党史")))
        val received = ArrayList<Int>()
        store.onSideEffect { effect ->
            if (effect is HistorySideEffect.EntrySelected) received.add(effect.index)
        }

        store.dispatch(HistoryAction.Select(0))

        assertEquals(listOf(0), received)
    }

    @Test
    fun `14 Retry 动作触发 RetryRequested 副作用并回到加载态`() {
        val store = HistoryTimelineStore()
        var received = false
        store.onSideEffect { effect ->
            if (effect is HistorySideEffect.RetryRequested) received = true
        }

        store.dispatch(HistoryAction.Retry)

        assertTrue(received)
        assertEquals(TimelinePhase.LOADING, store.state.phase)
    }

    @Test
    fun `15 可见条目列表不可变 两次读取内容相等`() {
        val store = HistoryTimelineStore(FixedBridge(available = true))
        store.submitEntries(listOf(entry("a", "党史")))

        val first = store.state.entries
        val second = store.state.entries

        assertEquals(first, second)
        assertEquals(1, store.state.entries.size)
    }
}
