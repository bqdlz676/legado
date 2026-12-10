package io.legado.app.core.host.bambooweavestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 编帮分阶宿主单测：覆盖五阶区间、边界归属、非法入参与幂等。 */
class BambooWeaveStepHostTest {

    private val host = BambooWeaveStepHost

    @Test
    fun `低帮高落破篾`() {
        assertEquals(WeaveStage.SPLIT_STRIP, host.classify(1.0).stage)
    }

    @Test
    fun `中低帮高落编底`() {
        assertEquals(WeaveStage.WEAVE_BASE, host.classify(6.0).stage)
    }

    @Test
    fun `中帮高落起帮`() {
        assertEquals(WeaveStage.RAISE_SIDE, host.classify(12.0).stage)
    }

    @Test
    fun `中高帮高落收口`() {
        assertEquals(WeaveStage.CLOSE_RIM, host.classify(18.0).stage)
    }

    @Test
    fun `高帮高落上提手`() {
        assertEquals(WeaveStage.ADD_HANDLE, host.classify(25.0).stage)
    }

    @Test
    fun `边界 B1 归高阶编底`() {
        // 左闭右开：恰 4.0 计入编底，不归破篾。
        assertEquals(WeaveStage.WEAVE_BASE, host.classify(StepBoundary.B1).stage)
    }

    @Test
    fun `边界 B2 归高阶起帮`() {
        assertEquals(WeaveStage.RAISE_SIDE, host.classify(StepBoundary.B2).stage)
    }

    @Test
    fun `边界 B3 归高阶收口`() {
        assertEquals(WeaveStage.CLOSE_RIM, host.classify(StepBoundary.B3).stage)
    }

    @Test
    fun `边界 B4 归高阶上提手`() {
        assertEquals(WeaveStage.ADD_HANDLE, host.classify(StepBoundary.B4).stage)
    }

    @Test
    fun `NaN 帮高返回未定阶错误 201`() {
        val r = host.classify(Double.NaN)
        assertEquals(WeaveStage.UNKNOWN, r.stage)
        assertEquals(STEP_ERR_NONFINITE, r.code)
    }

    @Test
    fun `负帮高返回未定阶错误 202`() {
        val r = host.classify(-1.0)
        assertEquals(WeaveStage.UNKNOWN, r.stage)
        assertEquals(STEP_ERR_RANGE, r.code)
    }

    @Test
    fun `零帮高返回未定阶错误 202`() {
        val r = host.classify(0.0)
        assertEquals(STEP_ERR_RANGE, r.code)
    }

    @Test
    fun `超上限帮高返回错误 202`() {
        val r = host.classify(35.0)
        assertEquals(STEP_ERR_RANGE, r.code)
    }

    @Test
    fun `恰在上限三十厘米判合法归上提手`() {
        // 量程口径为 (0, 30]：checkHeight `v <= 0 || v > 30` 才越界，上限 30.0 闭合放行。
        // 手算：30.0 不大于 30.0，checkHeight=STEP_OK；stageOf 中 30.0 不小于任一 B1–B4，
        // 末段 else 落 ADD_HANDLE。
        val r = host.classify(StepBoundary.HEIGHT_MAX)
        assertEquals(STEP_OK, r.code)
        assertEquals(WeaveStage.ADD_HANDLE, r.stage)
    }

    @Test
    fun `重复落阶幂等一致`() {
        assertEquals(host.classify(12.0), host.classify(12.0))
    }

    @Test
    fun `下一工序顺推一道`() {
        assertEquals(WeaveStage.WEAVE_BASE, host.nextStage(WeaveStage.SPLIT_STRIP))
        assertEquals(WeaveStage.ADD_HANDLE, host.nextStage(WeaveStage.CLOSE_RIM))
    }

    @Test
    fun `上一工序逆推一道`() {
        assertEquals(WeaveStage.CLOSE_RIM, host.previousStage(WeaveStage.ADD_HANDLE))
    }

    @Test
    fun `批次汇总统计各阶数量`() {
        val results = listOf(
            host.classify(1.0),
            host.classify(6.0),
            host.classify(12.0)
        )
        val stats = BambooWeaveStepStats.summarize(results)
        assertEquals(3, stats.total)
        assertTrue(stats.perStage[WeaveStage.SPLIT_STRIP] == 1)
        assertTrue(stats.perStage[WeaveStage.WEAVE_BASE] == 1)
    }
}
