package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帧快照与高度合成的纯 JVM 单测。
 *
 * 判据来源：`docs/规格-名著沙盘空间-v2.md` §五（快照六字段、零分配）与
 * `SandboxElevationCompose` 类注释里的四条兜底。
 */
class SandboxSnapshotElevationTest {

    // ── 快照 ──

    @Test
    fun `默认快照为初始态`() {
        val s = SandboxFrameSnapshot()
        assertEquals(0L, s.sceneId)
        assertEquals("", s.bookKey)
        assertEquals(1f, s.camZoom, 0f)
        assertNull(s.selectedNodeId)
    }

    @Test
    fun `进度未满为进场中`() {
        assertTrue(SandboxFrameSnapshot(progress = 0.4f).settling)
        assertFalse(SandboxFrameSnapshot(progress = 1f).settling)
    }

    @Test
    fun `首次比较视为换场`() {
        assertTrue(SandboxFrameSnapshot(sceneId = 1).changedSceneFrom(null))
    }

    @Test
    fun `同场景不算换场`() {
        val a = SandboxFrameSnapshot(sceneId = 1, bookKey = "honglou")
        val b = a.copy(camX = 10f)
        assertFalse(b.changedSceneFrom(a))
    }

    @Test
    fun `换书算换场`() {
        val a = SandboxFrameSnapshot(sceneId = 1, bookKey = "honglou")
        val b = a.copy(bookKey = "sanguo")
        assertTrue(b.changedSceneFrom(a))
    }

    @Test
    fun `复用器链式填写`() {
        val snap = SandboxFrameSnapshotBuilder()
            .scene(7L, "xiyou")
            .camera(1f, 2f, 3f)
            .progress(0.5f)
            .selected("xy_wukong")
            .toSnapshot()
        assertEquals(7L, snap.sceneId)
        assertEquals("xiyou", snap.bookKey)
        assertEquals(3f, snap.camZoom, 0f)
        assertEquals("xy_wukong", snap.selectedNodeId)
    }

    @Test
    fun `进度越界被夹到 0 到 1`() {
        val hi = SandboxFrameSnapshotBuilder().progress(8f).toSnapshot()
        val lo = SandboxFrameSnapshotBuilder().progress(-3f).toSnapshot()
        assertEquals(1f, hi.progress, 0f)
        assertEquals(0f, lo.progress, 0f)
    }

    @Test
    fun `复用器可反复重建快照`() {
        val b = SandboxFrameSnapshotBuilder().scene(1L, "shuihu")
        val s1 = b.camera(0f, 0f, 1f).toSnapshot()
        val s2 = b.camera(5f, 5f, 2f).toSnapshot()
        assertEquals(0f, s1.camX, 0f)
        assertEquals(5f, s2.camX, 0f)
        assertEquals(s1.sceneId, s2.sceneId)
    }

    // ── 高度合成 ──

    private val flatTerrain = TerrainElevation.Flat

    @Test
    fun `地形与地点抬升相加`() {
        assertEquals(10.0, SandboxElevationCompose.compose(3.0, 7.0), 1e-9)
    }

    @Test
    fun `基准面参与相加`() {
        assertEquals(15.0, SandboxElevationCompose.compose(3.0, 7.0, 5.0), 1e-9)
    }

    @Test
    fun `地形 NaN 按零算`() {
        assertEquals(3.0, SandboxElevationCompose.compose(3.0, Double.NaN), 1e-9)
    }

    @Test
    fun `地点抬升 NaN 按零算`() {
        assertEquals(7.0, SandboxElevationCompose.compose(Double.NaN, 7.0), 1e-9)
    }

    @Test
    fun `结果超上限被夹`() {
        assertEquals(
            SandboxElevationCompose.MAX_WORLD_Y,
            SandboxElevationCompose.compose(999.0, 999.0),
            1e-9,
        )
    }

    @Test
    fun `结果超下限被夹`() {
        assertEquals(
            SandboxElevationCompose.MIN_WORLD_Y,
            SandboxElevationCompose.compose(-999.0, -999.0),
            1e-9,
        )
    }

    @Test
    fun `批量合成保持输入顺序`() {
        val places = listOf(
            PlaceHeightInput("b", 1.0, 1.0, 2.0),
            PlaceHeightInput("a", 2.0, 2.0, 4.0),
        )
        val out = SandboxElevationCompose.composeAll(places, flatTerrain)
        assertEquals(listOf("b", "a"), out.map { it.id })
    }

    @Test
    fun `地形为空等价平面`() {
        val p = PlaceHeightInput("a", 0.0, 0.0, 6.0)
        val out = SandboxElevationCompose.composeAll(listOf(p), null)
        assertEquals(6.0, out[0].finalY, 1e-9)
        assertEquals(0.0, out[0].terrainPart, 1e-9)
    }

    @Test
    fun `单点高度与批量结果一致`() {
        val p = PlaceHeightInput("a", 0.3, 0.4, 2.5)
        val single = SandboxElevationCompose.heightOf(p, flatTerrain)
        val batch = SandboxElevationCompose.composeAll(listOf(p), flatTerrain)[0]
        assertEquals(batch.finalY, single.finalY, 1e-9)
    }

    @Test
    fun `非法地形实现不抛异常`() {
        // 实现方违约返回 NaN 时，合成层必须仍然给出有限值
        val bad = object : TerrainElevation {
            override fun heightAt(lat: Double, lng: Double): Double = Double.NaN
        }
        val p = PlaceHeightInput("a", 0.0, 0.0, 4.0)
        val out = SandboxElevationCompose.composeAll(listOf(p), bad)
        assertTrue(out[0].finalY.isFinite())
        assertEquals(4.0, out[0].finalY, 1e-9)
    }

    @Test
    fun `地形异常实现被吞掉`() {
        val throwing = object : TerrainElevation {
            override fun heightAt(lat: Double, lng: Double): Double = throw IllegalStateException("boom")
        }
        val p = PlaceHeightInput("a", 0.0, 0.0, 1.0)
        assertEquals(1.0, SandboxElevationCompose.composeAll(listOf(p), throwing)[0].finalY, 1e-9)
    }
}
