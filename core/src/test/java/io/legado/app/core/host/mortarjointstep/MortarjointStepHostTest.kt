package io.legado.app.core.host.mortarjointstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凿刻分阶包测试：五阶正例、四档边界归属（归高阶）、非法深度、幂等、空态齐套。
 */
class MortarjointStepHostTest {

    @Test
    fun `浅凿命中粗凿 下一阶为细凿`() {
        val host = MortarjointStepHost()
        val state = host.assign(0.5)
        val a = (state as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.ROUGH_CHISEL, a.stage)
        assertEquals(0, a.stageIndex)
        assertEquals("细凿", a.nextStageLabel)
    }

    @Test
    fun `中浅凿命中细凿 下一阶为镂空`() {
        val host = MortarjointStepHost()
        val a = (host.assign(3.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.FINE_CHISEL, a.stage)
        assertEquals("镂空", a.nextStageLabel)
    }

    @Test
    fun `剔地命中镂空 下一阶为磨光`() {
        val host = MortarjointStepHost()
        val a = (host.assign(5.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.HOLLOW, a.stage)
        assertEquals("磨光", a.nextStageLabel)
    }

    @Test
    fun `收光命中磨光 下一阶为上色`() {
        val host = MortarjointStepHost()
        val a = (host.assign(7.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.POLISH, a.stage)
        assertEquals("上色", a.nextStageLabel)
    }

    @Test
    fun `最深命中上色 无下一阶`() {
        val host = MortarjointStepHost()
        val a = (host.assign(9.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.COLOR, a.stage)
        assertNull(a.nextStageLabel)
    }

    @Test
    fun `边界二点零归高阶细凿`() {
        val host = MortarjointStepHost()
        val a = (host.assign(2.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.FINE_CHISEL, a.stage)
    }

    @Test
    fun `边界四点零归高阶镂空`() {
        val host = MortarjointStepHost()
        val a = (host.assign(4.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.HOLLOW, a.stage)
    }

    @Test
    fun `边界六点零归高阶磨光`() {
        val host = MortarjointStepHost()
        val a = (host.assign(6.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.POLISH, a.stage)
    }

    @Test
    fun `边界八点零归高阶上色`() {
        val host = MortarjointStepHost()
        val a = (host.assign(8.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.COLOR, a.stage)
    }

    @Test
    fun `起点零归粗凿`() {
        val host = MortarjointStepHost()
        val a = (host.assign(0.0) as MortarjointStepState.Assigned).assignment
        assertEquals(MortarjointStepStage.ROUGH_CHISEL, a.stage)
    }

    @Test
    fun `负深度返回非法`() {
        val host = MortarjointStepHost()
        val state = host.assign(-1.0)
        assertTrue(state is MortarjointStepState.Invalid)
        assertEquals(
            MORTARJOINT_STEP_ERR_NEGATIVE,
            (state as MortarjointStepState.Invalid).errorCode
        )
    }

    @Test
    fun `NaN 深度返回非数值错误`() {
        val host = MortarjointStepHost()
        val state = host.assign(Double.NaN)
        assertEquals(
            MORTARJOINT_STEP_ERR_NAN,
            (state as MortarjointStepState.Invalid).errorCode
        )
    }

    @Test
    fun `无穷深度返回无穷错误`() {
        val host = MortarjointStepHost()
        val state = host.assign(Double.POSITIVE_INFINITY)
        assertEquals(
            MORTARJOINT_STEP_ERR_INFINITE,
            (state as MortarjointStepState.Invalid).errorCode
        )
    }

    @Test
    fun `同深度两次落阶一致 幂等`() {
        val host = MortarjointStepHost()
        val first = (host.assign(3.5) as MortarjointStepState.Assigned).assignment
        val second = (host.assign(3.5) as MortarjointStepState.Assigned).assignment
        assertEquals(first.stage, second.stage)
        assertEquals(first.stageIndex, second.stageIndex)
    }

    @Test
    fun `新建宿主初始为非法空态`() {
        val host = MortarjointStepHost()
        assertTrue(host.state() is MortarjointStepState.Invalid)
        assertEquals(-1, host.currentStageIndex())
    }

    @Test
    fun `复位后回到非法空态并清空命中表`() {
        val host = MortarjointStepHost()
        host.assign(1.0)
        host.reset()
        assertTrue(host.state() is MortarjointStepState.Invalid)
        assertEquals(0, host.assignCallCount())
        assertEquals(emptyMap<String, Int>(), host.stageHitMap())
    }

    @Test
    fun `分阶命中次数累计正确`() {
        val host = MortarjointStepHost()
        host.assign(1.0)
        host.assign(3.0)
        host.assign(1.5)
        val hits = host.stageHitMap()
        assertEquals(2, hits["粗凿"])
        assertEquals(1, hits["细凿"])
    }

    @Test
    fun `非法调用计入 invalid 计数`() {
        val host = MortarjointStepHost()
        host.assign(-2.0)
        host.assign(Double.NaN)
        assertEquals(0, host.assignCallCount())
        assertEquals(2, host.invalidCallCount())
    }

    @Test
    fun `previous stage walks back and first stage null`() {
        val host = MortarjointStepHost()
        assertEquals(MortarjointStepStage.ROUGH_CHISEL, host.previousStage(MortarjointStepStage.FINE_CHISEL))
        assertNull(host.previousStage(MortarjointStepStage.ROUGH_CHISEL))
    }

    @Test
    fun `transition threshold and last stage null`() {
        val host = MortarjointStepHost()
        val t = host.transition(MortarjointStepStage.ROUGH_CHISEL)
        assertEquals(MortarjointStepStage.FINE_CHISEL, t.to)
        assertEquals(2.0, t.thresholdMm, 1e-9)
        assertNull(host.transition(MortarjointStepStage.COLOR).to)
    }

    @Test
    fun `labels count boundaries and out of range`() {
        val host = MortarjointStepHost()
        assertEquals(5, host.stageCount())
        assertEquals(4, host.boundaries().size)
        assertEquals("上色", host.labelAt(4))
        assertNull(host.labelAt(99))
    }

    @Test
    fun `validity check and stageAt guard`() {
        val host = MortarjointStepHost()
        assertTrue(host.isValidDepth(1.0))
        assertFalse(host.isValidDepth(-1.0))
        assertFalse(host.isValidDepth(Double.NaN))
        assertEquals(MortarjointStepStage.FINE_CHISEL, host.stageAt(3.0))
        assertNull(host.stageAt(-1.0))
    }

    @Test
    fun `stats snapshot carries assigned and invalid counts`() {
        val host = MortarjointStepHost()
        host.assign(1.0)
        host.assign(Double.NaN)
        val stats = host.toStats()
        assertEquals(1, stats.assignedCalls)
        assertEquals(1, stats.invalidCalls)
        assertEquals(1.0, stats.effortTotal, 1e-9)
    }
}
