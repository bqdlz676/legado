package io.legado.app.core.host.callusstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔力五阶测试：覆盖五阶正常落阶、四条边界等值归属、0/100 端点、非法入参与幂等统计。
 * 边界归属以模型层写死的左闭右开口径为准。
 */
class CallusstepHostTest {

    private val host = CallusstepHost()
    private val stats = CallusstepStats()

    /** 85 分重按：落顿阶。 */
    @Test
    fun `score eighty five lands on dun`() {
        assertEquals("顿", host.classify(CallusStepInput(85.0)).stageLabel)
    }

    /** 70 分停驻：落驻阶。 */
    @Test
    fun `score seventy lands on zhu`() {
        assertEquals("驻", host.classify(CallusStepInput(70.0)).stageLabel)
    }

    /** 50 分中行：落行阶。 */
    @Test
    fun `score fifty lands on xing`() {
        assertEquals("行", host.classify(CallusStepInput(50.0)).stageLabel)
    }

    /** 30 分轻走：落走阶。 */
    @Test
    fun `score thirty lands on zou`() {
        assertEquals("走", host.classify(CallusStepInput(30.0)).stageLabel)
    }

    /** 10 分飞白：落飞阶。 */
    @Test
    fun `score ten lands on fei`() {
        assertEquals("飞", host.classify(CallusStepInput(10.0)).stageLabel)
    }

    /** 等值归属：80 归顿（驻阶上界不含 80）。 */
    @Test
    fun `boundary eighty belongs to dun`() {
        val result = host.classify(CallusStepInput(80.0))
        assertEquals("顿", result.stageLabel)
        assertTrue(result.onBoundary)
    }

    /** 等值归属：60 归附（行阶上界不含 60）。 */
    @Test
    fun `boundary sixty belongs to zhu`() {
        assertEquals("驻", host.classify(CallusStepInput(60.0)).stageLabel)
    }

    /** 等值归属：40 归行（走阶上界不含 40）。 */
    @Test
    fun `boundary forty belongs to xing`() {
        assertEquals("行", host.classify(CallusStepInput(40.0)).stageLabel)
    }

    /** 等值归属：20 归走（飞阶上界不含 20）。 */
    @Test
    fun `boundary twenty belongs to zou`() {
        assertEquals("走", host.classify(CallusStepInput(20.0)).stageLabel)
    }

    /** 端点 0：归飞阶下界。 */
    @Test
    fun `zero lands on fei`() {
        assertEquals("飞", host.classify(CallusStepInput(0.0)).stageLabel)
    }

    /** 端点 100：归顿阶闭上界。 */
    @Test
    fun `hundred lands on dun`() {
        assertEquals("顿", host.classify(CallusStepInput(100.0)).stageLabel)
    }

    /** NaN 分数：归非有限错误码，不落阶。 */
    @Test
    fun `nan score returns nonfinite error`() {
        val result = host.classify(CallusStepInput(Double.NaN))
        assertEquals(CallusStepCode.ERR_NONFINITE, result.errorCode)
        assertFalse(result.onBoundary)
    }

    /** 负分：归区间越界错误码，不按飞白处理。 */
    @Test
    fun `negative score returns range error`() {
        val result = host.classify(CallusStepInput(-5.0))
        assertEquals(CallusStepCode.ERR_RANGE, result.errorCode)
    }

    /** 超百分：归区间越界错误码。 */
    @Test
    fun `score above hundred returns range error`() {
        val result = host.classify(CallusStepInput(101.0))
        assertEquals(CallusStepCode.ERR_RANGE, result.errorCode)
    }

    /** 幂等：同一分数落阶两次结果相等。 */
    @Test
    fun `classify is idempotent`() {
        val input = CallusStepInput(55.0)
        assertEquals(host.classify(input), host.classify(input))
    }

    /** 批量统计：阶计数与逐条落阶一致，失败条数单独累计。 */
    @Test
    fun `stats tally matches per-stage results`() {
        val results = listOf(
            host.classify(CallusStepInput(85.0)),
            host.classify(CallusStepInput(30.0)),
            host.classify(CallusStepInput(-1.0))
        )
        val report = stats.summarize(results)
        assertEquals(3, report.sampleCount)
        assertEquals(2, report.okCount)
        assertEquals(1, report.errorCount)
        assertEquals(1, stats.countOf(results, "顿"))
        assertEquals(1, stats.countOf(results, "走"))
    }
}
