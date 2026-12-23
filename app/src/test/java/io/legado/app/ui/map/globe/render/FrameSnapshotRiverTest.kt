package io.legado.app.ui.map.globe.render

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.data.SeedRivers
import io.legado.app.ui.map.globe.host.GlobeProjection
import io.legado.app.ui.map.globe.host.MapLayer
import io.legado.app.ui.map.globe.host.layerOn
import io.legado.app.ui.map.globe.replay.route.GlobeRiver
import io.legado.app.ui.map.globe.scene.GlobeScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 河流水系接线单测：快照携带河流表、合成河流可进采样与投影、pass 门位源码钉。
 *
 * 改坏推演：快照装配漏带 [SeedRivers] → 首帧 rivers 断言红；字段改名 / 漏 import → 编译红；
 * pass 门位改回摸开关或漏读 RIVER 位（`layerOn(MapLayer.RIVER)`）→ 源码钉红。
 */
class FrameSnapshotRiverTest {

    private fun syntheticRiver() = GlobeRiver(
        id = "r_test",
        name = "测试河",
        // 默认姿态 yaw/pitch=0 朝向东经 0° 经线，合成点须落在正面半球，投影才会判 visible。
        pts = listOf(34.0 to 2.0, 35.0 to 4.0, 36.0 to 6.0),
        width = 0.4,
    )

    @Test
    fun `首帧快照带上种子河流兜底表`() {
        val snapshot = FrameSnapshot.from(GlobeScene())
        assertEquals(SeedRivers.all, snapshot.rivers)
    }

    @Test
    fun `合成河流塞进快照后随 copy 保留`() {
        val base = FrameSnapshot.from(GlobeScene())
        val out = base.copy(rivers = listOf(syntheticRiver()))
        assertEquals(1, out.rivers.size)
        assertEquals("r_test", out.rivers.first().id)
        assertTrue(out.layerOn(MapLayer.RIVER))
    }

    @Test
    fun `河流采样点可投影到屏幕且点数与模型一致`() {
        val proj = GlobeProjection(
            viewportWidth = 400f,
            viewportHeight = 400f,
            radiusPx = 128f,
        )
        val sampled = syntheticRiver().sampledPoints(GlobeConfig.RADIUS.toDouble(), perSegment = 12)
        val projected = sampled.map { proj.project(it) }
        assertEquals(sampled.size, projected.size)
        assertTrue(projected.any { it.visible })
    }

    @Test
    fun `pass 河流门读快照 RIVER 位且遍历快照河流表`() {
        val root = sequenceOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val pass = File(root, "io/legado/app/ui/map/globe/host/EarthGlobePass.kt").readText()
        assertTrue(pass.contains("if (snapshot.layerOn(MapLayer.RIVER))"))
        assertTrue(pass.contains("snapshot.rivers.forEach"))
        val snapshot = File(root, "io/legado/app/ui/map/globe/render/FrameSnapshot.kt").readText()
        assertTrue(snapshot.contains("val rivers: List<GlobeRiver>"))
    }
}
