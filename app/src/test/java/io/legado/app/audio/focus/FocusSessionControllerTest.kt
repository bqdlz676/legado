package io.legado.app.audio.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** [FocusSessionController] 快照与动作转发纯 JVM 验收。 */
class FocusSessionControllerTest {

    @Test
    fun `完整闭环结算并出分享卡`() {
        val controller = FocusSessionController(FocusSession.InMemoryFocusStore(0))
        controller.choose(FocusScenario("read", "阅读"))
        controller.start(25)
        controller.tick(120)
        controller.requestEnd()
        val settlement = controller.end(confirmed = true)
        assertNotNull(settlement)
        assertEquals(2, settlement!!.minutes)
        assertNotNull(settlement.shareCard)
        assertEquals(FocusPhase.FINISHED, controller.snapshot().phase)
    }

    @Test
    fun `未选场景摘要为占位文案`() {
        val controller = FocusSessionController()
        assertEquals(FocusPhase.SELECTING, controller.snapshot().phase)
        assertEquals("选择专注场景后开始计时", controller.snapshot().summary)
    }

    @Test
    fun `计时中摘要显示已专注时长`() {
        val controller = FocusSessionController()
        controller.choose(FocusScenario("read", "阅读"))
        controller.start(25)
        controller.tick(90)
        assertEquals("已专注 1 分 30 秒", controller.snapshot().summary)
    }

    @Test
    fun `取消继续不结算，回到运行态`() {
        val controller = FocusSessionController()
        controller.choose(FocusScenario("read", "阅读"))
        controller.start(25)
        controller.tick(60)
        controller.requestEnd()
        assertNull(controller.end(confirmed = false))
        assertEquals(FocusPhase.RUNNING, controller.snapshot().phase)
    }

    @Test
    fun `中途放弃不计成绩`() {
        val controller = FocusSessionController()
        controller.choose(FocusScenario("read", "阅读"))
        controller.start(25)
        controller.tick(30)
        controller.abandon()
        assertEquals(FocusPhase.ABANDONED, controller.snapshot().phase)
    }
}
