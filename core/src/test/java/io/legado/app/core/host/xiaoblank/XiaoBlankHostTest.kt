package io.legado.app.core.host.xiaoblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 箫声空态宿主测试：六种退化输入逐一覆盖，断言确定对象、非 null、不崩。
 * 口径：任何分支 safe 恒为 true；非法数值钳到安全范围，不透传 NaN。
 */
class XiaoBlankHostTest {

    private fun host() = XiaoBlankHost()

    @Test
    fun `空采样归为空情景`() {
        val outcome = host().analyze(emptyList())
        assertEquals(XiaoBlankHost.SCENARIO_EMPTY, outcome.scenario)
        assertEquals(XiaoBlankHost.ERROR_EMPTY, outcome.errorCode)
        assertTrue(!outcome.ok)
    }

    @Test
    fun `单弦归为单弦情景且可降级`() {
        val outcome = host().analyze(listOf(BlankSample(1.0, 4.0)))
        assertEquals(XiaoBlankHost.SCENARIO_SINGLE, outcome.scenario)
        assertEquals(XiaoBlankHost.ERROR_SINGLE, outcome.errorCode)
        assertTrue(outcome.ok)
    }

    @Test
    fun `零张力归为零张力情景`() {
        val outcome = host().analyze(listOf(BlankSample(1.0, 0.0)))
        assertEquals(XiaoBlankHost.SCENARIO_ZERO_TENSION, outcome.scenario)
        assertEquals(XiaoBlankHost.ERROR_ZERO_TENSION, outcome.errorCode)
    }

    @Test
    fun `全 NaN 归为全 NaN 情景`() {
        val outcome = host().analyze(listOf(BlankSample(Double.NaN, Double.NaN)))
        assertEquals(XiaoBlankHost.SCENARIO_ALL_NAN, outcome.scenario)
        assertEquals(XiaoBlankHost.ERROR_ALL_NAN, outcome.errorCode)
    }

    @Test
    fun `极紧归为极紧情景`() {
        val outcome = host().analyze(listOf(BlankSample(1.0, XiaoBlankHost.TIGHT_THRESHOLD)))
        assertEquals(XiaoBlankHost.SCENARIO_TOO_TIGHT, outcome.scenario)
        assertEquals(XiaoBlankHost.ERROR_TOO_TIGHT, outcome.errorCode)
    }

    @Test
    fun `极松归为极松情景`() {
        val outcome = host().analyze(listOf(BlankSample(1.0, XiaoBlankHost.LOOSE_THRESHOLD / 2.0)))
        assertEquals(XiaoBlankHost.SCENARIO_TOO_LOOSE, outcome.scenario)
        assertEquals(XiaoBlankHost.ERROR_TOO_LOOSE, outcome.errorCode)
    }

    @Test
    fun `结果对象各字段非空且说明列表非空`() {
        val outcome = host().forEmpty()
        assertNotNull(outcome.messages)
        assertTrue(outcome.messages.isNotEmpty())
        assertTrue(outcome.safe)
    }

    @Test
    fun `空采样基频为零比值为一`() {
        val outcome = host().forEmpty()
        assertEquals(0.0, outcome.baseFreq, 1e-12)
        assertEquals(1.0, outcome.ratio, 1e-12)
    }

    @Test
    fun `单弦比值固定为一`() {
        val outcome = host().forSingle(BlankSample(1.0, 4.0))
        assertEquals(1.0, outcome.ratio, 1e-12)
    }

    @Test
    fun `同输入两次兜底情景一致幂等`() {
        val samples = listOf(BlankSample(1.0, 0.0))
        assertEquals(host().analyze(samples).scenario, host().analyze(samples).scenario)
    }

    @Test
    fun `批量归类长度与输入一致`() {
        val samples = listOf(
            BlankSample(1.0, 4.0),
            BlankSample(1.0, 0.0),
            BlankSample(Double.NaN, Double.NaN)
        )
        assertEquals(samples.size, host().classifyEach(samples).size)
    }

    @Test
    fun `零张力样本被单独挑出`() {
        val samples = listOf(BlankSample(1.0, 0.0), BlankSample(1.0, 4.0))
        assertEquals(1, host().zeroTensionSamples(samples).size)
    }

    @Test
    fun `极紧极松样本分别挑出`() {
        val samples = listOf(
            BlankSample(1.0, XiaoBlankHost.TIGHT_THRESHOLD),
            BlankSample(1.0, XiaoBlankHost.LOOSE_THRESHOLD / 2.0)
        )
        assertEquals(1, host().tightSamples(samples).size)
        assertEquals(1, host().looseSamples(samples).size)
    }

    @Test
    fun `整批兜底全部安全`() {
        val samples = listOf(
            BlankSample(Double.NaN, Double.NaN),
            BlankSample(0.0, 0.0),
            BlankSample(1.0, XiaoBlankHost.TIGHT_THRESHOLD)
        )
        assertTrue(host().batchSafe(samples))
    }

    @Test
    fun `统计区分可降级与失败`() {
        val outcomes = listOf(
            host().forSingle(BlankSample(1.0, 4.0)),
            host().forZeroTension(BlankSample(1.0, 0.0))
        )
        val stats = XiaoBlankStats().summarize(outcomes, 2)
        assertEquals(1, stats.recoveredCount)
        assertEquals(1, stats.failedCount)
    }

    @Test
    fun `极紧基频钳制后为有限值`() {
        val outcome = host().forTooTight(BlankSample(1.0, 1.0e15))
        assertTrue(outcome.baseFreq.isFinite())
    }

    @Test
    fun `极松基频为零`() {
        val outcome = host().forTooLoose(BlankSample(1.0, 1.0e-9))
        assertEquals(0.0, outcome.baseFreq, 1e-12)
    }

    @Test
    fun `全 NaN 结果不带 NaN 基频`() {
        val outcome = host().forAllNaN(BlankSample(Double.NaN, Double.NaN))
        assertTrue(outcome.baseFreq.isFinite())
    }

    @Test
    fun `错误码可映射回情景名`() {
        assertEquals(XiaoBlankHost.SCENARIO_TOO_TIGHT, host().scenarioOf(XiaoBlankHost.ERROR_TOO_TIGHT))
        assertEquals(XiaoBlankHost.SCENARIO_SINGLE, host().scenarioOf(XiaoBlankHost.ERROR_SINGLE))
    }

    @Test
    fun `非法入参全程不抛异常`() {
        var crashed = false
        try {
            host().analyze(listOf(BlankSample(Double.NaN, Double.POSITIVE_INFINITY)))
            host().analyze(emptyList())
            host().nanSamples(listOf(BlankSample(Double.NaN, Double.NaN)))
        } catch (_: Throwable) {
            crashed = true
        }
        assertTrue(!crashed)
    }

    @Test
    fun `merge sums recovered failed and total samples`() {
        val a = XiaoBlankStats().summarize(
            listOf(host().forSingle(BlankSample(1.0, 4.0))), 1
        )
        val b = XiaoBlankStats().summarize(
            listOf(host().forZeroTension(BlankSample(1.0, 0.0))), 1
        )
        val m = XiaoBlankStats().merge(a, b)
        assertEquals(1, m.recoveredCount)
        assertEquals(1, m.failedCount)
        assertEquals(2, m.totalSamples)
    }

    @Test
    fun `recovered ratio splits recovered over total`() {
        val outcomes = listOf(
            host().forSingle(BlankSample(1.0, 4.0)),
            host().forZeroTension(BlankSample(1.0, 0.0))
        )
        val stats = XiaoBlankStats().summarize(outcomes, 2)
        assertEquals(0.5, XiaoBlankStats().recoveredRatio(stats), 1e-9)
    }

    @Test
    fun `scenario count groups by scenario`() {
        val samples = listOf(BlankSample(1.0, 4.0), BlankSample(1.0, 0.0))
        val count = host().scenarioCount(samples)
        assertEquals(2, count.size)
        assertEquals(1, count[XiaoBlankHost.SCENARIO_SINGLE])
    }

    @Test
    fun `labelOf unknown code returns other`() {
        assertEquals("其他", XiaoBlankStats().labelOf(99))
    }
}
