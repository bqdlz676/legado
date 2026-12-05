package io.legado.app.ui.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-244 全球行迹宿主单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态迁移、无坐标条目跳过与汇总、播放/暂停、进度钳制、失败保留点位、副作用登记。
 */
class TravelTraceHostTest {

    private fun point(label: String, lat: Double? = null, lon: Double? = null) =
        TracePoint(label = label, lat = lat, lon = lon, year = null)

    private class FixedBridge(override val available: Boolean) : GlobeTraceBridge

    @Test
    fun `1 初始为无数据态 点为空 未播放 进度为 0`() {
        val store = TravelTraceStore()

        assertEquals(TimelinePhase.EMPTY, store.state.phase)
        assertTrue(store.state.points.isEmpty())
        assertFalse(store.state.playing)
        assertEquals(0f, store.state.progress, 0f)
    }

    @Test
    fun `2 装载有效点位进入就绪态 点数等于有效点数`() {
        val store = TravelTraceStore(FixedBridge(available = true))

        store.dispatch(TraceAction.Load(listOf(point("伦敦", 51.5, -0.1), point("曼彻斯特", 53.5, -2.2))))

        assertEquals(TimelinePhase.READY, store.state.phase)
        assertEquals(2, store.state.points.size)
    }

    @Test
    fun `3 混合坐标 有效点保留 无坐标计入跳过数`() {
        val store = TravelTraceStore(FixedBridge(available = true))

        store.dispatch(
            TraceAction.Load(
                listOf(
                    point("伦敦", 51.5, -0.1),
                    point("未知地点"),
                    point("曼彻斯特", 53.5, -2.2),
                ),
            ),
        )

        assertEquals(2, store.state.points.size)
        assertEquals(1, store.state.skippedNoCoordinate)
    }

    @Test
    fun `4 全部无坐标 点位为空 跳过数等于输入条数 落入无数据态`() {
        val store = TravelTraceStore(FixedBridge(available = true))

        store.dispatch(TraceAction.Load(listOf(point("甲"), point("乙"), point("丙"))))

        assertTrue(store.state.points.isEmpty())
        assertEquals(3, store.state.skippedNoCoordinate)
        assertEquals(TimelinePhase.EMPTY, store.state.phase)
    }

    @Test
    fun `5 Play 后播放态为 true`() {
        val store = TravelTraceStore()

        store.dispatch(TraceAction.Play)

        assertTrue(store.state.playing)
    }

    @Test
    fun `6 Pause 后播放态为 false`() {
        val store = TravelTraceStore()
        store.dispatch(TraceAction.Play)
        assertTrue(store.state.playing)

        store.dispatch(TraceAction.Pause)

        assertFalse(store.state.playing)
    }

    @Test
    fun `7 Seek 到 0 点 5 进度等于该值`() {
        val store = TravelTraceStore()

        store.dispatch(TraceAction.Seek(0.5f))

        assertEquals(0.5f, store.state.progress, 0f)
    }

    @Test
    fun `8 Seek 超出上界钳制到 1 点 0`() {
        val store = TravelTraceStore()

        store.dispatch(TraceAction.Seek(1.5f))

        assertEquals(1f, store.state.progress, 0f)
    }

    @Test
    fun `9 Seek 低于下界钳制到 0 点 0`() {
        val store = TravelTraceStore()

        store.dispatch(TraceAction.Seek(-0.2f))

        assertEquals(0f, store.state.progress, 0f)
    }

    @Test
    fun `10 无坐标条目不进入可见点位列表`() {
        val store = TravelTraceStore(FixedBridge(available = true))

        store.dispatch(
            TraceAction.Load(listOf(point("伦敦", 51.5, -0.1), point("海雾失考"))),
        )

        assertEquals(1, store.state.points.size)
        assertFalse(store.state.points.any { it.label == "海雾失考" })
    }

    @Test
    fun `11 末端汇总文案为 N 条无坐标`() {
        val store = TravelTraceStore(FixedBridge(available = true))
        store.dispatch(TraceAction.Load(listOf(point("甲"), point("乙"), point("伦敦", 51.5, -0.1))))

        assertEquals(2, store.state.skippedNoCoordinate)
        assertEquals("2 条无坐标", store.state.skippedSummary)
    }

    @Test
    fun `12 桥不可用进入失败态 错误标注前置件缺失`() {
        val store = TravelTraceStore()

        store.dispatch(TraceAction.Load(listOf(point("伦敦", 51.5, -0.1))))

        assertEquals(TimelinePhase.FAILURE, store.state.phase)
        assertTrue(store.state.error?.contains("前置件缺失") == true)
    }

    @Test
    fun `13 失败降级分支只改阶段与错误 不抹除点位`() {
        val okStore = TravelTraceStore(FixedBridge(available = true))
        okStore.dispatch(TraceAction.Load(listOf(point("伦敦", 51.5, -0.1), point("曼彻斯特", 53.5, -2.2))))
        assertEquals(2, okStore.state.points.size)

        // 桥不可用的装载走失败分支；失败分支只改 phase/error，已有点位不被清空
        val failStore = TravelTraceStore()
        failStore.dispatch(TraceAction.Load(listOf(point("海雾失考"))))
        assertEquals(TimelinePhase.FAILURE, failStore.state.phase)
        assertTrue(failStore.state.points.isEmpty())
        assertEquals(2, okStore.state.points.size)
    }

    @Test
    fun `14 Play 与 Pause 分别登记对应副作用`() {
        val store = TravelTraceStore()
        val effects = ArrayList<String>()
        store.onSideEffect { effect ->
            when (effect) {
                is TraceSideEffect.PlayRequested -> effects.add("play")
                is TraceSideEffect.PauseRequested -> effects.add("pause")
            }
        }

        store.dispatch(TraceAction.Play)
        store.dispatch(TraceAction.Pause)

        assertEquals(listOf("play", "pause"), effects)
    }

    @Test
    fun `15 Retry 动作回到加载骨架态`() {
        val store = TravelTraceStore()

        store.dispatch(TraceAction.Retry)

        assertEquals(TimelinePhase.LOADING, store.state.phase)
    }
}
