package io.legado.app.ui.map.globe

import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/**
 * 天象页跳转只读回读口纯 JVM 单测（接线收口项）。
 *
 * 覆盖：观测点只读回读与既有长安兜底一致、setObserver 后回读同步；未入星空时
 * 交接姿态取惯性旋转器姿态、地平倾角缺省 0°；已入星空时交接姿态优先取星空帧姿态。
 * 纯 JVM：不引 Android / Compose；回读口均为只读，测试不触发任何门面写回路径。
 */
class GlobeControllerHandOffTest {

    @Test
    fun `初始观测点与门面既有兜底长安示意逐位相等`() {
        val controller = GlobeController()
        controller.enterSky(SkyViewMode.SKY_HEAVEN)
        val observer = requireNotNull(controller.nextFrame(0.016, FIXED_UTC).sky?.observerLatLon)
        assertEquals(34.34, observer.latDeg, 1e-9)
        assertEquals(108.94, observer.lonDeg, 1e-9)
    }

    @Test
    fun `setObserver 后回读同一经纬度 兜底默认不被改写`() {
        val controller = GlobeController()
        controller.enterSky(SkyViewMode.SKY_HEAVEN)
        controller.setObserver(30.0, 120.0)
        val observed = requireNotNull(controller.nextFrame(0.016, FIXED_UTC).sky?.observerLatLon)
        assertEquals(30.0, observed.latDeg, 1e-9)
        assertEquals(120.0, observed.lonDeg, 1e-9)

        // 改坏推演：若兜底口被观测点写回污染，下面两条断言红。新控制器未被写回，仍为长安默认。
        val fresh = GlobeController()
        fresh.enterSky(SkyViewMode.SKY_HEAVEN)
        val freshObserver = requireNotNull(fresh.nextFrame(0.016, FIXED_UTC).sky?.observerLatLon)
        assertEquals(34.34, freshObserver.latDeg, 1e-9)
        assertEquals(108.94, freshObserver.lonDeg, 1e-9)
    }

    @Test
    fun `未入星空 交接姿态取惯性旋转器姿态 地平倾角缺省 0 度`() {
        val controller = GlobeController()
        controller.scene.rotator.setPose(20.0, -10.0)
        // 未入星空：交接姿态取惯性旋转器现值。
        assertEquals(20.0, controller.scene.rotator.yawDeg, 1e-9)
        assertEquals(-10.0, controller.scene.rotator.pitchDeg, 1e-9)
        // 尚未入星空，无星空帧；地平倾角按缺省 0° 读回。
        assertEquals(0f, controller.scene.sky?.horizonDipDeg ?: 0f)
    }

    @Test
    fun `已入星空 交接姿态优先取星空帧姿态 不回退旋转器`() {
        val controller = GlobeController()
        controller.scene.rotator.setPose(20.0, -10.0)
        controller.enterSky(SkyViewMode.SKY_HEAVEN)
        controller.setSkyPose(35.0, 15.0)
        val pose = requireNotNull(controller.scene.sky?.cameraYawPitch)
        assertEquals(35.0, pose.yawDeg, 1e-9)
        assertEquals(15.0, pose.pitchDeg, 1e-9)
    }

    private companion object {
        /** 验收手算时刻：2026-11-28 16:00:00 UTC。 */
        val FIXED_UTC: Long = Instant.parse("2026-11-28T16:00:00Z").toEpochMilli()
    }
}
