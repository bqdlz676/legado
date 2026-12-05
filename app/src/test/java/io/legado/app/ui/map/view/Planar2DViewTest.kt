package io.legado.app.ui.map.view

import io.legado.app.ui.map.host.LatLng2
import io.legado.app.ui.map.host.Marker
import io.legado.app.ui.map.host.PLANAR_EMPTY_HINT
import io.legado.app.ui.map.host.PLANAR_FAILED_BADGE
import io.legado.app.ui.map.host.PlanarPhase
import io.legado.app.ui.map.host.PlanarState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-231 [Planar2DVisualPlan] 单测：绢帛空图 / 骨架瓦片 / 上一帧保留 + 角标三态与帧字段映射。
 */
class Planar2DViewTest {

    private fun sampleState() = PlanarState(
        center = LatLng2(30.05, 120.10),
        zoom = 5.5f,
        markers = listOf(Marker("m1", "临安", LatLng2(30.0, 120.0))),
    )

    @Test
    fun `EMPTY 槽位为绢帛空图`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.EMPTY, sampleState(), null, null)
        assertTrue(slot is Planar2DVisualPlan.PlanarSlot.EmptySilk)
    }

    @Test
    fun `空态提示文案等于 host 冻结空图提示`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.EMPTY, sampleState(), null, null)
        assertEquals(PLANAR_EMPTY_HINT, (slot as Planar2DVisualPlan.PlanarSlot.EmptySilk).hint)
    }

    @Test
    fun `LOADING 槽位为骨架瓦片`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.LOADING, sampleState(), null, null)
        assertTrue(slot is Planar2DVisualPlan.PlanarSlot.LoadingTiles)
    }

    @Test
    fun `READY 槽位回写中心坐标`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.READY, sampleState(), null, null)
        val ready = slot as Planar2DVisualPlan.PlanarSlot.ReadyFrame
        assertEquals(30.05, ready.center.lat, 0.0001)
        assertEquals(120.10, ready.center.lon, 0.0001)
    }

    @Test
    fun `READY 槽位回写缩放级别`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.READY, sampleState(), null, null)
        assertEquals(5.5f, (slot as Planar2DVisualPlan.PlanarSlot.ReadyFrame).zoom, 0.0001f)
    }

    @Test
    fun `READY 槽位标记条数等于输入`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.READY, sampleState(), null, null)
        assertEquals(1, (slot as Planar2DVisualPlan.PlanarSlot.ReadyFrame).markers.size)
    }

    @Test
    fun `标记行字段映射 id title 经纬度`() {
        val rows = Planar2DVisualPlan.markerRows(sampleState().markers)
        assertEquals(1, rows.size)
        val row = rows.first()
        assertEquals("m1", row.id)
        assertEquals("临安", row.title)
        assertEquals(30.0, row.lat, 0.0001)
        assertEquals(120.0, row.lon, 0.0001)
    }

    @Test
    fun `FAILED 槽位保留上一帧透传`() {
        val lastGood = sampleState()
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.FAILED, sampleState(), lastGood, "超时")
        val failed = slot as Planar2DVisualPlan.PlanarSlot.FailedFrame
        assertEquals(lastGood, failed.lastGood)
    }

    @Test
    fun `失败角标文案等于 host 冻结角标`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.FAILED, sampleState(), null, "超时")
        assertEquals(PLANAR_FAILED_BADGE, (slot as Planar2DVisualPlan.PlanarSlot.FailedFrame).badge)
    }

    @Test
    fun `失败原因落入副文案`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.FAILED, sampleState(), null, "网络超时")
        assertEquals("网络超时", (slot as Planar2DVisualPlan.PlanarSlot.FailedFrame).reason)
    }

    @Test
    fun `从未成功过的失败态上一帧为 null`() {
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.FAILED, sampleState(), null, "x")
        assertNull((slot as Planar2DVisualPlan.PlanarSlot.FailedFrame).lastGood)
    }

    @Test
    fun `骨架瓦片行列常量为 3 行 3 列`() {
        assertEquals(3, Planar2DVisualPlan.TILE_ROWS)
        assertEquals(3, Planar2DVisualPlan.TILE_COLS)
    }

    @Test
    fun `中心标签格式化经纬度`() {
        assertEquals("纬 30.05, 经 120.1", Planar2DVisualPlan.centerLabel(LatLng2(30.05, 120.1)))
    }

    @Test
    fun `缩放标签格式化一位小数`() {
        assertEquals("缩放 5.5", Planar2DVisualPlan.zoomLabel(5.5f))
    }

    @Test
    fun `空标记列表就绪态 markers 为空`() {
        val empty = PlanarState(LatLng2(0.0, 0.0), 0f, emptyList())
        val slot = Planar2DVisualPlan.resolveSlot(PlanarPhase.READY, empty, null, null)
        assertTrue((slot as Planar2DVisualPlan.PlanarSlot.ReadyFrame).markers.isEmpty())
    }
}
