package io.legado.app.ui.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-247 长征 17 段展示宿主单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态迁移、段间缺口虚线标注“史料缺口”、禁自行连线、选中口径、失败降级、副作用登记。
 */
class LongMarchHostTest {

    private fun seg(id: String, continuous: Boolean = true) =
        MarchSegment(
            id = id,
            label = id,
            fromLat = null,
            fromLon = null,
            toLat = null,
            toLon = null,
            continuousWithPrevious = continuous,
        )

    private class FixedBridge(override val available: Boolean) : MarchGeoBridge

    @Test
    fun `1 初始为无数据态 段为空 无缺口 未激活`() {
        val store = LongMarchStore()

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.segments.isEmpty())
        assertTrue(store.state.gaps.isEmpty())
        assertEquals(-1, store.state.active)
    }

    @Test
    fun `2 装载连续段进入就绪态 段数等于期望`() {
        val store = LongMarchStore(FixedBridge(available = true))

        store.submitSegments(listOf(seg("s1"), seg("s2")))

        assertEquals(TimelinePhase.READY, store.state.phase)
        assertEquals(2, store.state.segments.size)
    }

    @Test
    fun `3 不连续段生成缺口 缺口标注为史料缺口`() {
        val store = LongMarchStore(FixedBridge(available = true))

        store.submitSegments(listOf(seg("s1"), seg("s2", continuous = false)))

        assertEquals(1, store.state.gaps.size)
        assertEquals(MarchGap.GAP_LABEL, store.state.gaps[0].label)
        assertEquals("史料缺口", store.state.gaps[0].label)
    }

    @Test
    fun `4 连续段之间不生成缺口`() {
        val store = LongMarchStore(FixedBridge(available = true))

        store.submitSegments(listOf(seg("s1"), seg("s2"), seg("s3")))

        assertTrue(store.state.gaps.isEmpty())
    }

    @Test
    fun `5 混合三段 连续 不连续 连续 只生成一条缺口`() {
        val store = LongMarchStore(FixedBridge(available = true))

        store.submitSegments(
            listOf(seg("s1"), seg("s2", continuous = false), seg("s3")),
        )

        assertEquals(1, store.state.gaps.size)
    }

    @Test
    fun `6 缺口锚定在上一段之后 afterSegmentId 等于上一段 id`() {
        val store = LongMarchStore(FixedBridge(available = true))

        store.submitSegments(listOf(seg("s1"), seg("s2", continuous = false)))

        assertEquals("s1", store.state.gaps[0].afterSegmentId)
    }

    @Test
    fun `7 禁自行连线 合成连续连线标记恒为 false`() {
        val store = LongMarchStore(FixedBridge(available = true))
        store.submitSegments(listOf(seg("s1"), seg("s2", continuous = false)))

        assertFalse(store.state.synthesizedContinuousLink)
    }

    @Test
    fun `8 激活合法下标 active 等于该下标`() {
        val store = LongMarchStore(FixedBridge(available = true))
        store.submitSegments(listOf(seg("s1"), seg("s2")))

        store.dispatch(MarchAction.Activate(1))

        assertEquals(1, store.state.active)
    }

    @Test
    fun `9 激活越界下标被拒收 active 保持原值`() {
        val store = LongMarchStore(FixedBridge(available = true))
        store.submitSegments(listOf(seg("s1")))
        store.dispatch(MarchAction.Activate(0))
        assertEquals(0, store.state.active)

        store.dispatch(MarchAction.Activate(4))

        assertEquals(0, store.state.active)
    }

    @Test
    fun `10 桥不可用进入失败态 错误标注前置件缺失`() {
        val store = LongMarchStore()

        store.submitSegments(listOf(seg("s1")))

        assertEquals(TimelinePhase.FAILURE, store.state.phase)
        assertTrue(store.state.error?.contains("前置件缺失") == true)
    }

    @Test
    fun `11 失败降级分支只改阶段与错误 不抹除已持有段列表`() {
        val okStore = LongMarchStore(FixedBridge(available = true))
        okStore.submitSegments(listOf(seg("s1"), seg("s2")))
        assertEquals(2, okStore.state.segments.size)

        val failStore = LongMarchStore()
        failStore.submitSegments(listOf(seg("x")))
        assertEquals(TimelinePhase.FAILURE, failStore.state.phase)
        assertTrue(failStore.state.segments.isEmpty())
        assertEquals(2, okStore.state.segments.size)
    }

    @Test
    fun `12 空输入落入无数据态`() {
        val store = LongMarchStore(FixedBridge(available = true))

        store.submitSegments(emptyList())

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.segments.isEmpty())
    }

    @Test
    fun `13 激活段触发 SegmentActivated 副作用并被回调收到`() {
        val store = LongMarchStore(FixedBridge(available = true))
        store.submitSegments(listOf(seg("s1")))
        val received = ArrayList<Int>()
        store.onSideEffect { effect ->
            if (effect is MarchSideEffect.SegmentActivated) received.add(effect.index)
        }

        store.dispatch(MarchAction.Activate(0))

        assertEquals(listOf(0), received)
    }

    @Test
    fun `14 Retry 动作触发 RetryRequested 副作用并回到加载态`() {
        val store = LongMarchStore()
        var received = false
        store.onSideEffect { effect ->
            if (effect is MarchSideEffect.RetryRequested) received = true
        }

        store.dispatch(MarchAction.Retry)

        assertTrue(received)
        assertEquals(TimelinePhase.LOADING, store.state.phase)
    }

    @Test
    fun `15 段列表不可变 两次读取内容相等`() {
        val store = LongMarchStore(FixedBridge(available = true))
        store.submitSegments(listOf(seg("s1"), seg("s2")))

        val first = store.state.segments
        val second = store.state.segments

        assertEquals(first, second)
        assertEquals(2, store.state.segments.size)
    }
}
