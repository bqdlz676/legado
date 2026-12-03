package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 相机契约单测：俯仰越界夹取、缩放上下限夹取、非法 factor 兜底、聚焦姿态迁移。
 */
class GlobeCameraContractTest {

    @Test
    fun `pitch is clamped to plus and minus 85 degrees`() {
        val top = GlobeCameraContract.rotate(GlobeCameraPose.DEFAULT, 0.0, 200.0)
        assertEquals(GlobeCameraContract.PITCH_LIMIT_DEG, top.pitchDeg, 1e-9)

        val bottom = GlobeCameraContract.rotate(GlobeCameraPose.DEFAULT, 0.0, -200.0)
        assertEquals(-GlobeCameraContract.PITCH_LIMIT_DEG, bottom.pitchDeg, 1e-9)
    }

    @Test
    fun `zoom is clamped to minimum and maximum distance ratio`() {
        // 双指大幅捏合：3.2R / 10 → 0.32R，钳到下限 0.6R。
        val near = GlobeCameraContract.zoom(GlobeCameraPose.DEFAULT, 10f)
        assertEquals(GlobeCameraContract.MIN_DISTANCE_RATIO, near.distanceRatio, 1e-6f)

        // 双指大幅外推：3.2R / 0.05 → 64R，钳到上限 10R。
        val far = GlobeCameraContract.zoom(GlobeCameraPose.DEFAULT, 0.05f)
        assertEquals(GlobeCameraContract.MAX_DISTANCE_RATIO, far.distanceRatio, 1e-6f)
    }

    @Test
    fun `non positive zoom factor keeps original distance`() {
        val kept = GlobeCameraContract.zoom(GlobeCameraPose.DEFAULT, 0f)
        assertEquals(GlobeCameraPose.DEFAULT.distanceRatio, kept.distanceRatio, 1e-6f)
    }

    @Test
    fun `focus on lat lng sets yaw minus lng and clamps pitch`() {
        val posed = GlobeCameraContract.focusOn(GlobeCameraPose.DEFAULT, 95.0, 120.0)
        assertEquals(-120.0, posed.yawDeg.toDouble(), 1e-9)
        // 纬度 95° 越界，钳到 +85°。
        assertEquals(GlobeCameraContract.PITCH_LIMIT_DEG, posed.pitchDeg, 1e-9)
        // 聚焦不改距离比。
        assertEquals(GlobeCameraPose.DEFAULT.distanceRatio, posed.distanceRatio, 1e-6f)
    }

    @Test
    fun `clamp recovers non finite distance to default`() {
        val broken = GlobeCameraPose(0.0, 0.0, Float.NaN)
        val fixed = GlobeCameraContract.clamp(broken)
        assertEquals(GlobeCameraPose.DEFAULT.distanceRatio, fixed.distanceRatio, 1e-6f)
    }
}
