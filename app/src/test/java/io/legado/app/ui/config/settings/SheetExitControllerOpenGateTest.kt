package io.legado.app.ui.config.settings

import androidx.compose.runtime.mutableStateOf
import io.legado.app.ui.book.read.NoteDialogExitGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * B30-R2 设置域弹层程序化打开过闸入口 [SheetExitController.openIfAllowed] 单测
 * （纯 JVM，不依赖 Compose / Android 运行时）。
 *
 * 放行口径复用 B30 纯 JVM 基类 `SheetExitPhaseGate.tryOpen()`：仅 REMOVED 段放行；
 * OPEN（节点已在场）与 EXITING（离场动画播放中）拒收，阶段与负载均不动。本类只断言
 * 控制器薄封装的接线行为，不重复断言基类迁移规则（基类自有覆盖）。
 *
 * 断言与缺陷判据一一对应：
 *  - 离场段内 open 请求被拒；
 *  - REMOVED 段放行；
 *  - 连续两次 open 只认一次（OPEN 段重复请求拒收）。
 */
class SheetExitControllerOpenGateTest {

    private fun newController() = SheetExitController(NoteDialogExitGate(), mutableStateOf(false))

    @Test
    fun `离场段内 openIfAllowed 请求被拒 阶段不动`() {
        val controller = newController()
        controller.open()
        controller.beginExit()

        val accepted = controller.openIfAllowed()

        assertFalse(accepted)
        // 拒收不改阶段：子树仍保留、可见性仍 false，离场动画播完前不叠新弹层。
        assertEquals(true, controller.isComposed)
        assertFalse(controller.visible)
    }

    @Test
    fun `REMOVED 段 openIfAllowed 放行并进入在场态`() {
        val controller = newController()

        val accepted = controller.openIfAllowed()

        assertEquals(true, accepted)
        assertEquals(true, controller.visible)
        assertEquals(true, controller.isComposed)
        assertEquals(true, controller.canOpen)
    }

    @Test
    fun `连续两次 open 只认一次 第二次在场段被拒收`() {
        val controller = newController()

        assertEquals(true, controller.openIfAllowed()) // REMOVED → OPEN
        val second = controller.openIfAllowed() // OPEN 段重复请求拒收

        assertFalse(second)
        // 第二次拒收不改阶段：仍在场、仍可见。
        assertEquals(true, controller.visible)
        assertEquals(true, controller.isComposed)
    }

    @Test
    fun `离场收束回 REMOVED 后 openIfAllowed 再次放行`() {
        val controller = newController()
        controller.openIfAllowed()
        controller.beginExit()
        controller.finishExit()

        val accepted = controller.openIfAllowed()

        assertEquals(true, accepted)
        assertEquals(true, controller.visible)
        assertEquals(true, controller.canOpen)
    }
}
