package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.GlobeController
import io.legado.app.ui.map.globe.render.FrameSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图层位掩码单测（契约 211 / F-12）：位与图层映射、开关落位、关闭层零数据图元、
 * 快照不可变（apply 不回写入参）。
 *
 * 绘制归零口径：关闭的层整段跳过 draw（零 draw call）；本层纯 JVM 缝上能构造的断言是
 * 「位关闭 + 兜底数据为空」，pass 入口先判位再取数据，两层同时成立才不产生绘制。
 */
class MapLayerMaskTest {

    private fun rawSnapshot(): FrameSnapshot =
        GlobeController().nextFrame(0.016, System.currentTimeMillis())

    @Test
    fun `八个层位互不相同且按 ordinal 映射 bit`() {
        val bits = MapLayer.entries.map { it.bit }
        assertEquals(8, bits.toSet().size)
        MapLayer.entries.forEach { layer ->
            assertEquals(1 shl layer.ordinal, layer.bit)
        }
    }

    @Test
    fun `默认快照八层全开掩码与位判定一致`() {
        val snapshot = rawSnapshot()
        MapLayer.entries.forEach { layer ->
            assertTrue(snapshot.layerMask and layer.bit != 0)
            assertTrue(snapshot.layerOn(layer))
        }
        // 河流 / 等高线兜底数据为空列表（矢量 / 高程 PNG 插口就位前无图元可画）。
        assertTrue(snapshot.rivers.isEmpty())
        assertTrue(snapshot.contours.isEmpty())
    }

    @Test
    fun `默认开关六层开两层关掩码落位`() {
        val toggles = MapLayerToggles()
        val snapshot = toggles.apply(rawSnapshot())
        assertTrue(snapshot.layerOn(MapLayer.POWER))
        assertTrue(snapshot.layerOn(MapLayer.CITY))
        assertTrue(snapshot.layerOn(MapLayer.RIVER))
        assertTrue(snapshot.layerOn(MapLayer.ROUTE))
        assertTrue(snapshot.layerOn(MapLayer.ATMOSPHERE))
        assertTrue(snapshot.layerOn(MapLayer.CLOUD))
        assertFalse(snapshot.layerOn(MapLayer.CONTOUR))
        assertFalse(snapshot.layerOn(MapLayer.SATELLITE))
    }

    @Test
    fun `关掉河流等高线卫星三层后位归零且无数据图元`() {
        val toggles = MapLayerToggles(riverOn = false, contourOn = false, satelliteOn = false)
        val snapshot = toggles.apply(rawSnapshot())
        assertFalse(snapshot.layerOn(MapLayer.RIVER))
        assertFalse(snapshot.layerOn(MapLayer.CONTOUR))
        assertFalse(snapshot.layerOn(MapLayer.SATELLITE))
        // 大气 / 云层不在本次关闭集，位保持开。
        assertTrue(snapshot.layerOn(MapLayer.ATMOSPHERE))
        assertTrue(snapshot.layerOn(MapLayer.CLOUD))
        // 兜底数据源为空：关闭位 + 空列表 = 该层零绘制，不画透明填充凑画面。
        assertTrue(snapshot.rivers.isEmpty())
        assertTrue(snapshot.contours.isEmpty())
    }

    @Test
    fun `apply 不改入参快照且其余层兜底数据完好`() {
        val raw = rawSnapshot()
        val toggles = MapLayerToggles(riverOn = false, contourOn = false, satelliteOn = false)
        val applied = toggles.apply(raw)
        // 入参掩码保持全开，未被回写。
        MapLayer.entries.forEach { assertTrue(raw.layerOn(it)) }
        // 未关闭的既有层兜底数据一字不差：路线 / 光针 / 标签 / 势力。
        assertNotNull(applied.route)
        assertTrue(applied.markers.isNotEmpty())
        assertTrue(applied.visibleLabels.isNotEmpty())
        assertTrue(applied.powerLayer.powers.isNotEmpty())
    }

    @Test
    fun `翻转开关掩码同步翻位`() {
        val toggles = MapLayerToggles()
        toggles.toggle(MapLayer.CONTOUR)
        assertTrue(toggles.apply(rawSnapshot()).layerOn(MapLayer.CONTOUR))
        toggles.toggle(MapLayer.RIVER)
        assertFalse(toggles.apply(rawSnapshot()).layerOn(MapLayer.RIVER))
    }

    @Test
    fun `路线城池疆域关闭后对应数据归零`() {
        val toggles = MapLayerToggles(
            powerOn = false,
            cityOn = false,
            routeOn = false,
        )
        val snapshot = toggles.apply(rawSnapshot())
        assertFalse(snapshot.layerOn(MapLayer.POWER))
        assertFalse(snapshot.layerOn(MapLayer.CITY))
        assertFalse(snapshot.layerOn(MapLayer.ROUTE))
        assertTrue(snapshot.route == null)
        assertTrue(snapshot.markers.isEmpty())
        assertTrue(snapshot.visibleLabels.isEmpty())
        assertTrue(snapshot.powerLayer.powers.isEmpty())
    }
}
