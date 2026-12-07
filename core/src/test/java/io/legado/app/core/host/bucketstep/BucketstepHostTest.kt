package io.legado.app.core.host.bucketstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水位五阶测试：覆盖五阶正例、等值归属、上下界闭开、越界、NaN、幂等与空态。
 */
class BucketstepHostTest {

    private fun readyOf(state: BucketstepState): BucketstepResult {
        assertTrue("应为 Ready", state is BucketstepState.Ready)
        return (state as BucketstepState.Ready).result
    }

    private fun failedCodeOf(state: BucketstepState): BucketstepCode {
        assertTrue("应为 Failed", state is BucketstepState.Failed)
        return (state as BucketstepState.Failed).code
    }

    @Test
    fun `0 点一归涸阶`() {
        assertEquals(BucketstepTier.Dry, readyOf(BucketstepHost.classify(0.1)).tier)
    }

    @Test
    fun `0 点三归浅阶`() {
        assertEquals(BucketstepTier.Shallow, readyOf(BucketstepHost.classify(0.3)).tier)
    }

    @Test
    fun `0 点五归中阶`() {
        assertEquals(BucketstepTier.Middle, readyOf(BucketstepHost.classify(0.5)).tier)
    }

    @Test
    fun `0 点七归深阶`() {
        assertEquals(BucketstepTier.Deep, readyOf(BucketstepHost.classify(0.7)).tier)
    }

    @Test
    fun `0 点九归涌阶`() {
        assertEquals(BucketstepTier.Surge, readyOf(BucketstepHost.classify(0.9)).tier)
    }

    @Test
    fun `等值 0 点 2 归入上一阶浅`() {
        assertEquals(BucketstepTier.Shallow, readyOf(BucketstepHost.classify(0.2)).tier)
    }

    @Test
    fun `等值 0 点 4 归入中阶`() {
        assertEquals(BucketstepTier.Middle, readyOf(BucketstepHost.classify(0.4)).tier)
    }

    @Test
    fun `等值 0 点 6 归入深阶`() {
        assertEquals(BucketstepTier.Deep, readyOf(BucketstepHost.classify(0.6)).tier)
    }

    @Test
    fun `等值 0 点 8 归入涌阶`() {
        assertEquals(BucketstepTier.Surge, readyOf(BucketstepHost.classify(0.8)).tier)
    }

    @Test
    fun `上界 1 点 0 闭归涌阶`() {
        val result = readyOf(BucketstepHost.classify(1.0))
        assertEquals(BucketstepTier.Surge, result.tier)
        assertEquals(1.0, result.upperBound, 1e-9)
    }

    @Test
    fun `下界 0 点 0 归涸阶`() {
        assertEquals(BucketstepTier.Dry, readyOf(BucketstepHost.classify(0.0)).tier)
    }

    @Test
    fun `比值大于 1 归 RatioInvalid`() {
        assertEquals(BucketstepCode.RatioInvalid, failedCodeOf(BucketstepHost.classify(1.2)))
    }

    @Test
    fun `比值小于 0 归 RatioInvalid`() {
        assertEquals(BucketstepCode.RatioInvalid, failedCodeOf(BucketstepHost.classify(-0.1)))
    }

    @Test
    fun `NaN 归 NaNInput`() {
        assertEquals(BucketstepCode.NaNInput, failedCodeOf(BucketstepHost.classify(Double.NaN)))
    }

    @Test
    fun `同比值两次落阶一致幂等`() {
        val first = readyOf(BucketstepHost.classify(0.55))
        val second = readyOf(BucketstepHost.classify(0.55))
        assertEquals(first, second)
    }

    @Test
    fun `界区间文案与阶位配套`() {
        val result = readyOf(BucketstepHost.classify(0.35))
        assertTrue(result.boundsText.isNotBlank())
        assertEquals("浅", result.tier.label)
    }

    @Test
    fun `统计件空档与快照一致`() {
        val stats = BucketstepStats.Empty
        assertEquals(0, stats.judged)
        assertEquals(stats, stats.snapshot())
    }
}
