package io.legado.app.ui.map.globe.scene

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.data.SeedAtlas
import io.legado.app.ui.map.globe.mesh.LodLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * 场景聚合状态：相机距离钳制、LOD 联动、太阳方向、地名可见性（纯 JVM）。
 *
 * 守的规格：切片 20——缩放只改相机距离与 LOD，不切换页面；相机钳在 [0.6R, 10R]；
 * 远距 LOD0、近距 LOD2；太阳方向为世界空间单位向量。
 *
 * 历史背景：本类对应 2026-11-23 提交 eeebe1455「拆除旧 GLES 地球仪包」连带删掉的
 * 旧 `ui/globe/GlobeSceneTest.kt`；旧链路的 `visiblePlaces()` 接口在新链路拆到
 * 门面快照 `FrameSnapshot.visibleLabels`，本类用 `SeedAtlas.places` + 回放光针两侧
 * 兜住「地名列表非空」这条语义，不硬造同名空壳。
 */
class GlobeSceneTest {

    private companion object {
        private const val FIXED_UTC_MS: Long = 1_700_000_000_000L
    }


    @Test
    fun `初始相机距离在合法区间内`() {
        val scene = GlobeScene()
        val ratio = scene.distanceRatio
        assertTrue(ratio >= GlobeConfig.CAMERA_MIN_DISTANCE_RATIO)
        assertTrue(ratio <= GlobeConfig.CAMERA_MAX_DISTANCE_RATIO)
    }

    @Test
    fun `缩放钳制在最近与最远之间`() {
        val scene = GlobeScene()
        scene.zoom(10f) // 拉近
        assertTrue(scene.distanceRatio <= GlobeConfig.CAMERA_MIN_DISTANCE_RATIO + 1e-3f)
        // 拉远要一次够到上限：zoom(0.1f) 只能把 0.6R 放大到 6R，而上限是 10R，到不了上限。
        // 因此这里用 0.01f（0.6R → 60R 再被钳到 10R）验证真钳制，而不是验证「放大十倍」。
        scene.zoom(0.01f) // 拉远
        assertTrue(scene.distanceRatio >= GlobeConfig.CAMERA_MAX_DISTANCE_RATIO - 1e-3f)
    }

    @Test
    fun `远距更新后选 LOD0`() {
        val scene = GlobeScene()
        scene.setCameraDistance(GlobeConfig.RADIUS * 5f)
        scene.update(0.016, FIXED_UTC_MS)
        assertEquals(LodLevel.LOD0, scene.currentLod)
    }

    @Test
    fun `近距更新后选 LOD2（morph 3 帧归位）`() {
        val scene = GlobeScene()
        scene.setCameraDistance(GlobeConfig.RADIUS * 0.7f)
        repeat(4) { scene.update(0.016, FIXED_UTC_MS) }
        assertEquals(LodLevel.LOD2, scene.currentLod)
    }

    @Test
    fun `太阳方向为单位向量`() {
        val scene = GlobeScene()
        scene.update(0.016, FIXED_UTC_MS)
        val len = sqrt(scene.sunDir.x * scene.sunDir.x +
            scene.sunDir.y * scene.sunDir.y + scene.sunDir.z * scene.sunDir.z)
        assertEquals(1.0, len, 1e-6)
    }

    @Test
    fun `地名种子非空且回放光针随途经点派生`() {
        val scene = GlobeScene()
        assertTrue("种子地名表不得为空", SeedAtlas.places.isNotEmpty())
        assertTrue("默认战役光针列表不得为空", scene.replay.markers().isNotEmpty())
    }

    @Test
    fun `直接设定相机距离仍被钳在合法区间`() {
        val scene = GlobeScene()
        scene.setCameraDistance(GlobeConfig.RADIUS * 100f)
        assertTrue(scene.distanceRatio <= GlobeConfig.CAMERA_MAX_DISTANCE_RATIO + 1e-3f)
        scene.setCameraDistance(GlobeConfig.RADIUS * 0.01f)
        assertTrue(scene.distanceRatio >= GlobeConfig.CAMERA_MIN_DISTANCE_RATIO - 1e-3f)
    }
}
