package io.legado.app.ui.map.globe

import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 天象页跳转只读回读口纯 JVM 单测（接线收口项）。
 *
 * 覆盖：观测点只读回读与既有长安兜底一致、setObserver 后回读同步；未入星空时
 * 交接姿态取惯性旋转器姿态、下沉角落既有默认 0°；已入星空时交接姿态优先取星空帧姿态。
 * 纯 JVM：不引 Android / Compose；新回读口均为只读，测试不触发任何门面写回路径。
 */
class GlobeControllerHandOffTest {

    @Test
    fun `初始观测点与门面既有兜底长安示意逐位相等`() {
        val controller = GlobeController()
        assertEquals(GlobeController.defaultObserver.latDeg, controller.currentObserver.latDeg, 1e-9)
        assertEquals(GlobeController.defaultObserver.lonDeg, controller.currentObserver.lonDeg, 1e-9)
    }

    @Test
    fun `setObserver 后 currentObserver 回读同一经纬度 兜底默认不被改写`() {
        val controller = GlobeController()
        controller.setObserver(30.0, 120.0)
        assertEquals(30.0, controller.currentObserver.latDeg, 1e-9)
        assertEquals(120.0, controller.currentObserver.lonDeg, 1e-9)
        // 改坏推演：若兜底口被观测点写回污染，下面两条断言红。
        assertEquals(34.34, GlobeController.defaultObserver.latDeg, 1e-9)
        assertEquals(108.94, GlobeController.defaultObserver.lonDeg, 1e-9)
    }

    @Test
    fun `未入星空 交接姿态取惯性旋转器姿态 下沉角落默认 0 度`() {
        val controller = GlobeController()
        controller.scene.rotator.setPose(20.0, -10.0)
        val pose = controller.handOffPose
        assertEquals(20.0, pose.yawDeg, 1e-9)
        assertEquals(-10.0, pose.pitchDeg, 1e-9)
        assertEquals(0f, controller.currentHorizonDipDeg)
    }

    @Test
    fun `已入星空 交接姿态优先取星空帧姿态 不回退旋转器`() {
        val controller = GlobeController()
        controller.scene.rotator.setPose(20.0, -10.0)
        controller.enterSky(SkyViewMode.SKY_HEAVEN)
        controller.setSkyPose(35.0, 15.0)
        val pose = controller.handOffPose
        assertEquals(35.0, pose.yawDeg, 1e-9)
        assertEquals(15.0, pose.pitchDeg, 1e-9)
    }
}
