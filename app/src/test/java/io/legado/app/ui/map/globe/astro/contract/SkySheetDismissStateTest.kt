package io.legado.app.ui.map.globe.astro.contract

import io.legado.app.ui.map.globe.GlobeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Sheet 关闭快照 / 状态回滚纯 JVM 单测（判据 12；§七 跨态约束、§十四.12）。
 *
 * 口径：Sheet 关闭经 [GlobeController.dismissSheet] 收口——只隐藏卡片，**不**清 selectedId、
 * **不**回写相机姿态；关闭前后相机 yaw / pitch 与选中 id 逐位相等。打开时刻快照
 * （姿态 + 选中 id）由门面留存，供关闭前后按值比对。选中态真正清空只发生在点空白天空
 * （[GlobeController.selectStar] 传 null）这条独立路径上，与 Sheet 关闭无关。
 */
class SkySheetDismissStateTest {

    @Test
    fun `关闭Sheet 相机姿态与选中id逐位相等`() {
        val controller = GlobeController()
        controller.enterSky(SkyViewMode.SKY_HEAVEN)
        controller.setSkyPose(25.0, -10.0)
        controller.selectStar(7L)

        val before = controller.scene.sky!!
        val beforePose = before.cameraYawPitch!!
        val beforeZoom = controller.scene.distanceRatio
        assertEquals(7L, before.selectedId)
        val openSnapshot = controller.sheetOpenSnapshot

        // 宿主 onDismiss 同款调用：dismissSheet 不写回姿态、不清选中 id。
        controller.dismissSheet()

        val after = controller.scene.sky!!
        // 相机姿态逐位相等：yaw / pitch 双标量不变（本层无四元数结构，口径见验收单备注）。
        assertEquals(beforePose.yawDeg, after.cameraYawPitch!!.yawDeg, 0.0)
        assertEquals(beforePose.pitchDeg, after.cameraYawPitch.pitchDeg, 0.0)
        // zoom（相机距离比）逐位相等：关闭链路不写回相机距离。
        assertEquals(beforeZoom, controller.scene.distanceRatio, 0.0f)
        // 选中 id 逐位相等：关闭不把 selectedId 置 null。
        assertEquals(7L, after.selectedId)
        // 打开快照与关闭后现值逐位相等：姿态、选中 id 两份可回读值一致。
        assertEquals(openSnapshot?.selectedId, controller.currentSelectedId)
        assertEquals(openSnapshot?.pose, controller.currentSkyPose)
    }

    @Test
    fun `点空白取消选中才清空id 快照一并回收`() {
        val controller = GlobeController()
        controller.enterSky(SkyViewMode.SKY_HEAVEN)
        controller.setSkyPose(12.0, 5.0)
        controller.selectStar(3L)

        // 独立路径：点空白天空显式取消选中；快照随 id 一并回收，不带旧值进下一次开合。
        controller.selectStar(null)

        assertNull(controller.scene.sky!!.selectedId)
        assertNull(controller.sheetOpenSnapshot)
    }
}
