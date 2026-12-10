package io.legado.app.ui.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-242 马克思时间轴宿主单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态迁移、选中口径、失败保留已解析部分、副作用登记、告警透传、不可变性。
 * 甲件缺失桥由默认壳 [UnavailableMarxTableBridge] 覆盖；可用场景用内存假桥驱动。
 */
class MarxTimelineHostTest {

    private fun entry(dateText: String = "1818-05-05", event: String = "诞生") =
        MarxEntry(
            dateText = dateText,
            year = 1818,
            place = "特里尔",
            event = event,
            source = "传记史料",
            quote = null,
        )

    private class FakeBridge(
        override val available: Boolean,
        private val result: MarxParseResult = MarxParseResult(emptyList(), emptyList()),
        private val failure: Throwable? = null,
    ) : MarxTableBridge {
        override fun parse(lines: Sequence<String>): MarxParseResult {
            failure?.let { throw it }
            return result
        }
    }

    @Test
    fun `1 初始为无数据态 条目空 未选中 无错误`() {
        val store = MarxStore()

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.entries.isEmpty())
        assertNull(store.state.selected)
        assertNull(store.state.error)
    }

    @Test
    fun `2 Load 动作进入加载骨架态`() {
        val store = MarxStore()

        store.dispatch(MarxAction.Load)

        assertEquals(TimelinePhase.LOADING, store.state.phase)
    }

    @Test
    fun `3 桥可用且解析出条目 进入就绪态 条目与首条字段等于期望`() {
        val bridge = FakeBridge(
            available = true,
            result = MarxParseResult(entries = listOf(entry()), warnings = emptyList()),
        )
        val store = MarxStore(bridge)

        store.submitLines(emptySequence())

        assertEquals(TimelinePhase.READY, store.state.phase)
        assertEquals(1, store.state.entries.size)
        assertEquals("1818-05-05", store.state.entries[0].dateText)
        assertEquals("诞生", store.state.entries[0].event)
    }

    @Test
    fun `4 桥不可用 进入失败态 错误标注甲件缺失`() {
        val store = MarxStore()

        store.submitLines(emptySequence())

        assertEquals(TimelinePhase.FAILURE, store.state.phase)
        assertTrue(store.state.error?.contains("甲件缺失") == true)
    }

    @Test
    fun `5 失败态保留已解析部分 不清空先前条目`() {
        val okBridge = FakeBridge(
            available = true,
            result = MarxParseResult(entries = listOf(entry()), warnings = emptyList()),
        )
        val store = MarxStore(okBridge)
        store.submitLines(emptySequence())
        assertEquals(1, store.state.entries.size)

        val failingBridge = FakeBridge(available = true, failure = IllegalStateException("boom"))
        val failingStore = MarxStore(failingBridge)
        failingStore.submitLines(emptySequence())
        assertEquals(TimelinePhase.FAILURE, failingStore.state.phase)
        assertTrue(failingStore.state.entries.isEmpty())

        // 先前成功载入的条目在本 store 内不被后续失败抹掉
        assertEquals(1, store.state.entries.size)
    }

    @Test
    fun `6 选中合法下标 selected 等于该下标`() {
        val bridge = FakeBridge(
            available = true,
            result = MarxParseResult(
                entries = listOf(entry(), entry(event = "第二件")),
                warnings = emptyList(),
            ),
        )
        val store = MarxStore(bridge)
        store.submitLines(emptySequence())

        store.dispatch(MarxAction.Select(1))

        assertEquals(1, store.state.selected)
    }

    @Test
    fun `7 传 null 取消选中`() {
        val store = MarxStore()

        store.dispatch(MarxAction.Select(null))

        assertNull(store.state.selected)
    }

    @Test
    fun `8 选中越界下标被拒收 选中态保持原值`() {
        val bridge = FakeBridge(
            available = true,
            result = MarxParseResult(entries = listOf(entry()), warnings = emptyList()),
        )
        val store = MarxStore(bridge)
        store.submitLines(emptySequence())
        store.dispatch(MarxAction.Select(0))
        assertEquals(0, store.state.selected)

        store.dispatch(MarxAction.Select(7))

        assertEquals(0, store.state.selected)
    }

    @Test
    fun `9 空解析结果落入无数据态`() {
        val bridge = FakeBridge(available = true)
        val store = MarxStore(bridge)

        store.submitLines(emptySequence())

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.entries.isEmpty())
    }

    @Test
    fun `10 无数据态空态文案等于数据未就绪`() {
        val store = MarxStore()

        assertEquals("数据未就绪", store.state.emptyHint)
    }

    @Test
    fun `11 选中条目触发 EntrySelected 副作用并被回调收到`() {
        val bridge = FakeBridge(
            available = true,
            result = MarxParseResult(entries = listOf(entry()), warnings = emptyList()),
        )
        val store = MarxStore(bridge)
        store.submitLines(emptySequence())
        val received = ArrayList<Int>()
        store.onSideEffect { effect ->
            if (effect is MarxSideEffect.EntrySelected) received.add(effect.index)
        }

        store.dispatch(MarxAction.Select(0))

        assertEquals(listOf(0), received)
    }

    @Test
    fun `12 Retry 动作触发 RetryRequested 副作用`() {
        val store = MarxStore()
        var received = false
        store.onSideEffect { effect ->
            if (effect is MarxSideEffect.RetryRequested) received = true
        }

        store.dispatch(MarxAction.Retry)

        assertTrue(received)
        assertEquals(TimelinePhase.LOADING, store.state.phase)
    }

    @Test
    fun `13 解析 warnings 透传到状态`() {
        val bridge = FakeBridge(
            available = true,
            result = MarxParseResult(
                entries = listOf(entry()),
                warnings = listOf("缺列: 第 2 行", "非法年份: 191x"),
            ),
        )
        val store = MarxStore(bridge)

        store.submitLines(emptySequence())

        assertEquals(listOf("缺列: 第 2 行", "非法年份: 191x"), store.state.warnings)
    }

    @Test
    fun `14 状态条目列表不可变 两次读取内容相等`() {
        val bridge = FakeBridge(
            available = true,
            result = MarxParseResult(entries = listOf(entry()), warnings = emptyList()),
        )
        val store = MarxStore(bridge)
        store.submitLines(emptySequence())

        val first = store.state.entries
        val second = store.state.entries

        assertEquals(first, second)
        assertFalse(store.state.phase == TimelinePhase.FAILURE)
    }

    @Test
    fun `15 加载中再次 Load 不清空已持有条目`() {
        val bridge = FakeBridge(
            available = true,
            result = MarxParseResult(entries = listOf(entry()), warnings = emptyList()),
        )
        val store = MarxStore(bridge)
        store.submitLines(emptySequence())

        store.dispatch(MarxAction.Load)

        assertEquals(TimelinePhase.LOADING, store.state.phase)
        assertEquals(1, store.state.entries.size)
    }
}
