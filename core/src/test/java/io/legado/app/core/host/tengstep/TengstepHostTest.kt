package io.legado.app.core.host.tengstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * tengstep 单测：覆盖五阶正常落阶、四条边界等值归属、非法入参、幂等与空态汇总。
 * 边界归属是本包写死的契约，必须逐条钉死，防止后续改动把临界值归到下一阶。
 */
class TengstepHostTest {

    private val host = TengstepHost()

    @Test
    fun `高浓度 0 9 归入焦阶`() {
        assertEquals(InkTier.JIAO, host.assign(ConcentrationSample(0.9)).tier)
    }

    @Test
    fun `中高浓度 0 7 归入浓阶`() {
        assertEquals(InkTier.NONG, host.assign(ConcentrationSample(0.7)).tier)
    }

    @Test
    fun `中浓度 0 5 归入重阶`() {
        assertEquals(InkTier.ZHONG, host.assign(ConcentrationSample(0.5)).tier)
    }

    @Test
    fun `中低浓度 0 3 归入淡阶`() {
        assertEquals(InkTier.DAN, host.assign(ConcentrationSample(0.3)).tier)
    }

    @Test
    fun `低浓度 0 1 归入清阶`() {
        assertEquals(InkTier.QING, host.assign(ConcentrationSample(0.1)).tier)
    }

    @Test
    fun `边界 0 8 等值归上归入焦阶`() {
        assertEquals(InkTier.JIAO, host.assign(ConcentrationSample(0.8)).tier)
    }

    @Test
    fun `边界 0 6 等值归上归入浓阶`() {
        assertEquals(InkTier.NONG, host.assign(ConcentrationSample(0.6)).tier)
    }

    @Test
    fun `边界 0 4 等值归上归入重阶`() {
        assertEquals(InkTier.ZHONG, host.assign(ConcentrationSample(0.4)).tier)
    }

    @Test
    fun `边界 0 2 等值归上归入淡阶`() {
        assertEquals(InkTier.DAN, host.assign(ConcentrationSample(0.2)).tier)
    }

    @Test
    fun `浓度 0 归入清阶`() {
        assertEquals(InkTier.QING, host.assign(ConcentrationSample(0.0)).tier)
    }

    @Test
    fun `浓度 1 归入焦阶`() {
        assertEquals(InkTier.JIAO, host.assign(ConcentrationSample(1.0)).tier)
    }

    @Test
    fun `NaN 浓度返回 NaN 错误码且 tier 为空`() {
        val result = host.assign(ConcentrationSample(Double.NaN))
        assertEquals(StepIssue.VALUE_NAN, result.issue)
        assertNull(result.tier)
    }

    @Test
    fun `无穷浓度返回无穷错误码`() {
        val result = host.assign(ConcentrationSample(Double.POSITIVE_INFINITY))
        assertEquals(StepIssue.VALUE_INFINITE, result.issue)
    }

    @Test
    fun `浓度大于 1 返回越界错误码`() {
        val result = host.assign(ConcentrationSample(1.3))
        assertEquals(StepIssue.OUT_OF_RANGE, result.issue)
    }

    @Test
    fun `浓度小于 0 返回越界错误码`() {
        val result = host.assign(ConcentrationSample(-0.1))
        assertEquals(StepIssue.OUT_OF_RANGE, result.issue)
    }

    @Test
    fun `同一浓度重复落阶一致即幂等`() {
        val sample = ConcentrationSample(0.6)
        assertEquals(host.assign(sample).tier, host.assign(sample).tier)
    }

    @Test
    fun `空列表汇总得到确定空快照`() {
        val stats = StepStats.from(emptyList(), emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.jiaoCount)
    }

    @Test
    fun `边界值两次落阶归属一致`() {
        val first = host.assign(ConcentrationSample(0.6)).tier
        val second = host.assign(ConcentrationSample(0.6)).tier
        assertEquals(first, second)
    }

    @Test
    fun `批量汇总各阶计数与样本一致`() {
        val samples = listOf(
            ConcentrationSample(0.9),
            ConcentrationSample(0.7),
            ConcentrationSample(0.3)
        )
        val stats = StepStats.from(host.assignAll(samples), samples)
        assertEquals(3, stats.valid)
        assertEquals(1, stats.jiaoCount)
        assertEquals(1, stats.nongCount)
        assertEquals(1, stats.danCount)
    }
}
