package io.legado.app.ui.map.view.astro

import io.legado.app.core.sky.SolarDialGeometry2
import io.legado.app.ui.map.host.DialArcView
import io.legado.app.ui.map.host.DialNodeView
import io.legado.app.ui.map.host.SolarTermDialPhase
import io.legado.app.ui.map.host.SolarTermDialState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-238 [SolarTermDialRenderPlan] 单测：24 节点 + 12 卦段、空盘骨架兜底、
 * 只读消费甲-3 [SolarDialGeometry2] 纯算结论；禁空白。
 */
class SolarTermDialRenderPlanTest {

    private fun readyState(): SolarTermDialState {
        val nodes = SolarDialGeometry2.dialPoints().map {
            DialNodeView(index = it.index, termName = it.termName, angleDeg = it.angleDeg)
        }
        val arcs = SolarDialGeometry2.guaSegments().map {
            DialArcView(index = it.index, guaName = it.guaName, startDeg = it.startDeg, endDeg = it.endDeg)
        }
        return SolarTermDialState(
            nodes = nodes,
            arcs = arcs,
            skeletonVisible = false,
            phase = SolarTermDialPhase.READY,
            message = null,
        )
    }

    @Test
    fun `空态骨架可见 落 24 刻度位 12 卦段位`() {
        val frame = SolarTermDialRenderPlan.build(SolarTermDialState.empty())
        assertTrue(frame.skeletonVisible)
        assertEquals(24, frame.nodes.size)
        assertEquals(12, frame.arcs.size)
    }

    @Test
    fun `骨架节点 real 为假 名称留空待纯算回填`() {
        val frame = SolarTermDialRenderPlan.build(SolarTermDialState.empty())
        assertTrue(frame.nodes.all { !it.real && it.termName.isEmpty() })
    }

    @Test
    fun `骨架卦段 real 为假 卦名留空`() {
        val frame = SolarTermDialRenderPlan.build(SolarTermDialState.empty())
        assertTrue(frame.arcs.all { !it.real && it.guaName.isEmpty() })
    }

    @Test
    fun `就绪态骨架关闭 槽位来自 host 快照`() {
        val frame = SolarTermDialRenderPlan.build(readyState())
        assertFalse(frame.skeletonVisible)
        assertEquals(24, frame.nodes.size)
        assertEquals(12, frame.arcs.size)
        assertTrue(frame.nodes.all { it.real })
    }

    @Test
    fun `甲-3 点位门面映射为 24 实盘节点`() {
        val (nodes, _) = SolarTermDialRenderPlan.fromGeometry(
            SolarDialGeometry2.dialPoints(),
            SolarDialGeometry2.guaSegments(),
        )
        assertEquals(24, nodes.size)
    }

    @Test
    fun `甲-3 卦段门面映射为 12 实盘弧段`() {
        val (_, arcs) = SolarTermDialRenderPlan.fromGeometry(
            SolarDialGeometry2.dialPoints(),
            SolarDialGeometry2.guaSegments(),
        )
        assertEquals(12, arcs.size)
    }

    @Test
    fun `首点位为冬至 角度 0 度`() {
        val (nodes, _) = SolarTermDialRenderPlan.fromGeometry(
            SolarDialGeometry2.dialPoints(),
            SolarDialGeometry2.guaSegments(),
        )
        assertEquals("冬至", nodes.first().termName)
        assertEquals(0.0, nodes.first().angleDeg, 0.0001)
    }

    @Test
    fun `夏至点位在对面 180 度`() {
        val frame = SolarTermDialRenderPlan.build(readyState())
        val summer = frame.nodes.first { it.index == 12 }
        assertEquals("夏至", summer.termName)
        assertEquals(180.0, summer.angleDeg, 0.0001)
    }

    @Test
    fun `首卦段为复卦 起止 0 到 30 度`() {
        val (_, arcs) = SolarTermDialRenderPlan.fromGeometry(
            SolarDialGeometry2.dialPoints(),
            SolarDialGeometry2.guaSegments(),
        )
        assertEquals("复", arcs.first().guaName)
        assertEquals(0.0, arcs.first().startDeg, 0.0001)
        assertEquals(30.0, arcs.first().endDeg, 0.0001)
    }

    @Test
    fun `末卦段为坤卦 收尾 360 度`() {
        val frame = SolarTermDialRenderPlan.build(readyState())
        assertEquals("坤", frame.arcs.last().guaName)
        assertEquals(360.0, frame.arcs.last().endDeg, 0.0001)
    }

    @Test
    fun `失败态骨架仍在 兜底 24 加 12 槽位`() {
        val frame = SolarTermDialRenderPlan.build(SolarTermDialState.failed("geometry down"))
        assertTrue(frame.skeletonVisible)
        assertEquals(24, frame.nodes.size)
        assertEquals(12, frame.arcs.size)
    }

    @Test
    fun `实盘节点角度归一在 0 到 360 度区间`() {
        val frame = SolarTermDialRenderPlan.build(readyState())
        assertTrue(frame.nodes.all { it.angleDeg >= 0.0 && it.angleDeg < 360.0 })
    }

    @Test
    fun `骨架槽位常量为 24 刻度 12 卦段`() {
        assertEquals(24, SolarTermDialRenderPlan.SKELETON_NODE_COUNT)
        assertEquals(12, SolarTermDialRenderPlan.SKELETON_ARC_COUNT)
    }

    @Test
    fun `节点标签骨架落占位 实盘落名加角度`() {
        val frame = SolarTermDialRenderPlan.build(readyState())
        assertTrue(SolarTermDialRenderPlan.nodeLabel(frame.nodes.first()).contains("冬至"))
        val skeleton = SolarTermDialRenderPlan.skeletonNodes().first()
        assertTrue(SolarTermDialRenderPlan.nodeLabel(skeleton).contains("刻度"))
    }

    @Test
    fun `加载态骨架保持可见`() {
        val loading = SolarTermDialState.loading(SolarTermDialState.empty())
        val frame = SolarTermDialRenderPlan.build(loading)
        assertTrue(frame.skeletonVisible)
    }
}
