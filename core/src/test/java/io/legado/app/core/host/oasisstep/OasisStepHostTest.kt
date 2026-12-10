package io.legado.app.core.host.oasisstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 分带包测试：五阶落阶、边界等值归属、非法入参、幂等与批次分布。
class OasisStepHostTest {

    private val host = OasisStepHost()
    private val statsHost = OasisStepStatsHost()

    @Test
    fun `零覆盖归入点阶`() {
        val res = host.classify(0.0) as OasisStepResult.Success
        assertEquals(OasisStepLevel.DOTS, res.value.level)
    }

    @Test
    fun `点阶内部数值仍归点`() {
        val res = host.classify(0.005) as OasisStepResult.Success
        assertEquals(OasisStepLevel.DOTS, res.value.level)
    }

    @Test
    fun `边界零点零一归入斑阶`() {
        val res = host.classify(0.01) as OasisStepResult.Success
        assertEquals(OasisStepLevel.SPOT, res.value.level)
    }

    @Test
    fun `斑阶内部数值归斑`() {
        assertEquals(OasisStepLevel.SPOT, (host.classify(0.03) as OasisStepResult.Success).value.level)
    }

    @Test
    fun `边界零点零五归片阶`() {
        assertEquals(OasisStepLevel.PATCH, (host.classify(0.05) as OasisStepResult.Success).value.level)
    }

    @Test
    fun `片阶内部数值归片`() {
        assertEquals(OasisStepLevel.PATCH, (host.classify(0.10) as OasisStepResult.Success).value.level)
    }

    @Test
    fun `边界零点一五归带阶`() {
        assertEquals(OasisStepLevel.BELT, (host.classify(0.15) as OasisStepResult.Success).value.level)
    }

    @Test
    fun `带阶内部数值归带`() {
        assertEquals(OasisStepLevel.BELT, (host.classify(0.30) as OasisStepResult.Success).value.level)
    }

    @Test
    fun `边界零点四零归域阶`() {
        assertEquals(OasisStepLevel.DOMAIN, (host.classify(0.40) as OasisStepResult.Success).value.level)
    }

    @Test
    fun `满覆盖一点零闭区间归域阶`() {
        val res = host.classify(1.0) as OasisStepResult.Success
        assertEquals(OasisStepLevel.DOMAIN, res.value.level)
        assertEquals(1.0, res.value.ratioInBand, 1e-9)
    }

    @Test
    fun `NaN 返回 E_NAN`() {
        assertEquals(OasisStepError.E_NAN, (host.classify(Double.NaN) as OasisStepResult.Failure).code)
    }

    @Test
    fun `无穷返回 E_INF`() {
        assertEquals(OasisStepError.E_INF, (host.classify(Double.POSITIVE_INFINITY) as OasisStepResult.Failure).code)
    }

    @Test
    fun `负值返回 E_BELOW_ZERO`() {
        assertEquals(OasisStepError.E_BELOW_ZERO, (host.classify(-0.2) as OasisStepResult.Failure).code)
    }

    @Test
    fun `超一返回 E_ABOVE_ONE`() {
        assertEquals(OasisStepError.E_ABOVE_ONE, (host.classify(1.5) as OasisStepResult.Failure).code)
    }

    @Test
    fun `同一覆盖两次落阶一致即幂等`() {
        val a = host.classify(0.22) as OasisStepResult.Success
        val b = host.classify(0.22) as OasisStepResult.Success
        assertEquals(a.value.level, b.value.level)
        assertEquals(a.value.ratioInBand, b.value.ratioInBand, 1e-12)
    }

    @Test
    fun `批次分布统计主导阶`() {
        val results = host.classifyBatch(listOf(0.5, 0.6, 0.02))
        val dist = statsHost.summarize(results)
        assertEquals(3, dist.total)
        assertEquals(OasisStepLevel.DOMAIN, dist.majority)
        assertEquals(2, dist.counts[OasisStepLevel.DOMAIN])
    }

    @Test
    fun `失败按错误码分组`() {
        val results = listOf(host.classify(-1.0), host.classify(2.0), host.classify(0.1))
        val groups = statsHost.groupErrors(results)
        assertEquals(1, groups[OasisStepError.E_BELOW_ZERO])
        assertEquals(1, groups[OasisStepError.E_ABOVE_ONE])
    }

    @Test
    fun `阶表边界共五阶且文案含阈值`() {
        val table = statsHost.boundaryTable()
        assertEquals(5, table.size)
        assertTrue(table.any { it.first == OasisStepLevel.DOMAIN })
    }

    @Test
    fun `空批次占比为零不崩`() {
        val dist = statsHost.summarize(emptyList())
        assertEquals(0.0, statsHost.ratioOf(dist, OasisStepLevel.BELT), 1e-9)
    }

    @Test
    fun `validity range and range pair`() {
        assertTrue(host.isValid(0.5))
        assertTrue(host.isValid(1.0))
        assertFalse(host.isValid(-0.1))
        assertFalse(host.isValid(1.1))
        assertFalse(host.isValid(Double.NaN))
        assertFalse(host.isValid(Double.POSITIVE_INFINITY))
        assertEquals(0.40 to 1.00, host.coverageRange(OasisStepLevel.DOMAIN))
        assertEquals("片[0.05–0.15开)", host.bandLabel(OasisStepLevel.PATCH))
    }

    @Test
    fun `transition up down same and undecided`() {
        assertEquals("升阶至带", host.transition(0.005, 0.30))
        assertEquals("降阶至点", host.transition(0.30, 0.005))
        assertEquals("维持斑", host.transition(0.03, 0.04))
        assertEquals("未定级", host.transition(Double.NaN, 0.30))
    }

    @Test
    fun `batch counts levels in order and labels`() {
        val results = host.classifyBatch(listOf(0.0, 0.03, 0.10, 0.30, 0.5))
        assertEquals(5, host.validCount(results))
        assertEquals(0, host.invalidCount(results))
        assertEquals(
            listOf(OasisStepLevel.DOTS, OasisStepLevel.SPOT, OasisStepLevel.PATCH, OasisStepLevel.BELT, OasisStepLevel.DOMAIN),
            host.levelsIn(results)
        )
        assertEquals(listOf("点", "斑", "片", "带", "域"), host.levelLabels())
    }

    @Test
    fun `failure flags majority label and balanced`() {
        val results = host.classifyBatch(listOf(0.5, 0.6, 0.02, -1.0))
        val dist = statsHost.summarize(results)
        assertTrue(statsHost.hasFailure(results))
        assertEquals(3, statsHost.validCount(results))
        assertEquals(1, statsHost.invalidCount(results))
        assertEquals("域", statsHost.majorityLabel(dist))
        assertEquals(listOf(OasisStepError.E_BELOW_ZERO), statsHost.failureReasons(results))
        assertFalse(statsHost.isBalanced(dist))
        assertEquals(0.5, statsHost.ratioOf(dist, OasisStepLevel.DOMAIN), 1e-9)
    }
}
