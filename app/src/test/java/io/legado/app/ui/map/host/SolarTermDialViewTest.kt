package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-238 [SolarTermDialStore] 单测：消费甲-3 [SolarDialGeometry2] 真实纯算结果；
 * 未就绪画空盘骨架（禁空白），失败态骨架兜底。
 */
class SolarTermDialViewTest {

    @Test
    fun `初始为无数据态 点位卦段为空 骨架可见`() {
        val store = SolarTermDialStore()
        val state = store.currentState()
        assertEquals(SolarTermDialPhase.EMPTY, state.phase)
        assertTrue(state.nodes.isEmpty())
        assertTrue(state.arcs.isEmpty())
        assertTrue(state.skeletonVisible)
    }

    @Test
    fun `无数据态提示文案非空`() {
        val store = SolarTermDialStore()
        assertTrue(store.currentState().message!!.isNotBlank())
    }

    @Test
    fun `装载成功回写 24 个节气刻度位`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        assertEquals(24, store.currentState().nodes.size)
    }

    @Test
    fun `装载成功回写 12 段卦条弧`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        assertEquals(12, store.currentState().arcs.size)
    }

    @Test
    fun `首点位为冬至 角度 0 度`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        val first = store.currentState().nodes.first()
        assertEquals("冬至", first.termName)
        assertEquals(0.0, first.angleDeg, 0.0001)
    }

    @Test
    fun `夏至点位在对面 180 度`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        val summer = store.currentState().nodes.first { it.index == 12 }
        assertEquals("夏至", summer.termName)
        assertEquals(180.0, summer.angleDeg, 0.0001)
    }

    @Test
    fun `首卦段为复卦 起止 0 到 30 度`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        val first = store.currentState().arcs.first()
        assertEquals("复", first.guaName)
        assertEquals(0.0, first.startDeg, 0.0001)
        assertEquals(30.0, first.endDeg, 0.0001)
    }

    @Test
    fun `末卦段收尾 360 度`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        val last = store.currentState().arcs.last()
        assertEquals("坤", last.guaName)
        assertEquals(360.0, last.endDeg, 0.0001)
    }

    @Test
    fun `就绪态关闭骨架 只画实盘`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        assertEquals(false, store.currentState().skeletonVisible)
    }

    @Test
    fun `纯算抛异常落失败态 骨架仍在`() {
        val store = SolarTermDialStore(
            pointProvider = { throw IllegalStateException("geometry down") },
            segmentProvider = { emptyList() },
        )
        store.dispatch(SolarTermDialAction.Load)
        val state = store.currentState()
        assertEquals(SolarTermDialPhase.FAILED, state.phase)
        assertTrue(state.skeletonVisible)
        assertTrue(state.message!!.isNotBlank())
    }

    @Test
    fun `失败态点位卦段为空但骨架兜底 禁空白`() {
        val store = SolarTermDialStore(
            pointProvider = { throw IllegalStateException("x") },
            segmentProvider = { emptyList() },
        )
        store.dispatch(SolarTermDialAction.Load)
        val state = store.currentState()
        assertTrue(state.nodes.isEmpty())
        assertTrue(state.arcs.isEmpty())
        assertTrue(state.skeletonVisible)
    }

    @Test
    fun `骨架槽位常量为 24 刻度 12 卦段`() {
        assertEquals(24, SolarTermDialState.SKELETON_NODE_COUNT)
        assertEquals(12, SolarTermDialState.SKELETON_ARC_COUNT)
    }

    @Test
    fun `观察者随装载变更被回调`() {
        val store = SolarTermDialStore()
        var notified = 0
        store.registerObserver { notified++ }
        store.dispatch(SolarTermDialAction.Load)
        assertEquals(1, notified)
    }

    @Test
    fun `加载态骨架保持可见`() {
        val loading = SolarTermDialState.loading(SolarTermDialState.empty())
        assertEquals(SolarTermDialPhase.LOADING, loading.phase)
        assertTrue(loading.skeletonVisible)
    }

    @Test
    fun `全部点位角度归一在 0 到 360 度区间`() {
        val store = SolarTermDialStore()
        store.dispatch(SolarTermDialAction.Load)
        val inRange = store.currentState().nodes.all { it.angleDeg >= 0.0 && it.angleDeg < 360.0 }
        assertTrue(inRange)
    }
}
