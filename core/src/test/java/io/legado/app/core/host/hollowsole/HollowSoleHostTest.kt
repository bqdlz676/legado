package io.legado.app.core.host.hollowsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凿齿分阶测试：覆盖五段落阶、四档边界归属、非法入参、幂等与空态统计。
 * 边界归属口径：边界值归高阶（左闭右开），断言逐条锁定。
 */
class HollowSoleHostTest {

    private val host = HollowSoleHost()

    @Test
    fun `低齿高落选板段`() {
        val result = host.classify(5.0)
        assertEquals(ToothStage.SELECT_BOARD, result.stage)
        assertEquals(StageCode.OK, result.code)
    }

    @Test
    fun `中低齿高落刨平段`() {
        val result = host.classify(15.0)
        assertEquals(ToothStage.PLANE_FLAT, result.stage)
    }

    @Test
    fun `中齿高落凿齿段`() {
        val result = host.classify(25.0)
        assertEquals(ToothStage.CHISEL_TOOTH, result.stage)
    }

    @Test
    fun `中高齿高落装带段`() {
        val result = host.classify(35.0)
        assertEquals(ToothStage.STRAP_ON, result.stage)
    }

    @Test
    fun `高齿高落打磨段`() {
        val result = host.classify(50.0)
        assertEquals(ToothStage.POLISH, result.stage)
    }

    @Test
    fun `边界十毫米归高阶刨平`() {
        // 10.0 不留在选板尾，推入刨平段：左闭右开，边界归高阶。
        val result = host.classify(10.0)
        assertEquals(ToothStage.PLANE_FLAT, result.stage)
    }

    @Test
    fun `边界二十毫米归高阶凿齿`() {
        val result = host.classify(20.0)
        assertEquals(ToothStage.CHISEL_TOOTH, result.stage)
    }

    @Test
    fun `边界三十毫米归高阶装带`() {
        val result = host.classify(30.0)
        assertEquals(ToothStage.STRAP_ON, result.stage)
    }

    @Test
    fun `边界四十毫米归高阶打磨`() {
        val result = host.classify(40.0)
        assertEquals(ToothStage.POLISH, result.stage)
    }

    @Test
    fun `负齿高判 negative`() {
        val result = host.classify(-3.0)
        assertEquals(StageCode.NEGATIVE, result.code)
        assertEquals(-1, result.bandIndex)
    }

    @Test
    fun `NaN 齿高判 non finite`() {
        val result = host.classify(Double.NaN)
        assertEquals(StageCode.NON_FINITE, result.code)
    }

    @Test
    fun `超上限齿高判 above max`() {
        val result = host.classify(200.0)
        assertEquals(StageCode.ABOVE_MAX, result.code)
    }

    @Test
    fun `零齿高落选板段`() {
        val result = host.classify(0.0)
        assertEquals(ToothStage.SELECT_BOARD, result.stage)
    }

    @Test
    fun `同齿高两次落阶一致幂等`() {
        val first = host.classify(22.0)
        val second = host.classify(22.0)
        assertEquals(first.stage, second.stage)
        assertEquals(first.bandIndex, second.bandIndex)
    }

    @Test
    fun `工序阶数为五`() {
        assertEquals(5, host.stageCount())
    }

    @Test
    fun `空统计快照归零且比率不除零`() {
        val stats = HollowSoleStats.Empty
        assertEquals(0, stats.evaluations)
        assertEquals(0.0, stats.validRatio, 1e-9)
        assertEquals(0.0, stats.invalidRatio, 1e-9)
    }

    @Test
    fun `记录仪按阶挂账非法件单列`() {
        val recorder = HollowSoleStats.Recorder()
        recorder.record(host.classify(15.0))
        recorder.record(host.classify(35.0))
        recorder.record(host.classify(Double.NaN))
        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.evaluations)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.countOf(ToothStage.PLANE_FLAT))
        assertEquals(1, snapshot.countOf(ToothStage.STRAP_ON))
        assertTrue(snapshot.validRatio > 0.0)
    }

    // 对账 · 前后邻阶：凿齿邻刨平与装带；首阶无前阶、末阶无后阶，不回绕。
    @Test
    fun `neighbors do not wrap at ends`() {
        assertEquals(ToothStage.PLANE_FLAT, host.previousOf(ToothStage.CHISEL_TOOTH))
        assertEquals(ToothStage.STRAP_ON, host.nextOf(ToothStage.CHISEL_TOOTH))
        assertTrue(host.previousOf(host.firstStage()) == null)
        assertTrue(host.nextOf(host.lastStage()) == null)
    }

    // 对账 · 末阶进度为一；边界序号回查，越界返 null；边界值识别。
    @Test
    fun `progress last stage boundary index and boundary flag`() {
        assertEquals(1.0, host.progressOf(host.lastStage()).ratio, 1e-9)
        assertEquals(10.0, requireNotNull(host.boundaryAt(0)) { "边界序号 0 应存在" }, 1e-9)
        assertTrue(host.boundaryAt(4) == null)
        assertTrue(host.isBoundary(10.0))
    }
}
