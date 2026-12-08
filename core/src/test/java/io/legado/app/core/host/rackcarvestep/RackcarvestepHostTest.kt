package io.legado.app.core.host.rackcarvestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 开凹阶·分阶测试：覆盖五档正常落阶、四处分界等值归属、NaN/负值/超上限、幂等与汇总。
 */
class RackcarvestepHostTest {

    private val host = RackcarvestepHost()

    /** 选材档：宽 1.0，小于 3.0。 */
    @Test
    fun `窄槽落入选材档`() {
        val result = host.classify(1.0)
        assertEquals(RackcarvestepStage.SELECT, result.stage)
    }

    /** 开坯档：宽 4.0，落在 3.0–6.0。 */
    @Test
    fun `中窄槽落入开坯档`() {
        val result = host.classify(4.0)
        assertEquals(RackcarvestepStage.BLANK, result.stage)
    }

    /** 雕峰档：宽 8.0，落在 6.0–10.0。 */
    @Test
    fun `中等槽落入雕峰档`() {
        val result = host.classify(8.0)
        assertEquals(RackcarvestepStage.CARVE, result.stage)
    }

    /** 开凹档：宽 12.0，落在 10.0–15.0。 */
    @Test
    fun `中宽槽落入开凹档`() {
        val result = host.classify(12.0)
        assertEquals(RackcarvestepStage.NOTCH, result.stage)
    }

    /** 打磨档：宽 20.0，达到 15.0 以上。 */
    @Test
    fun `宽槽落入打磨档`() {
        val result = host.classify(20.0)
        assertEquals(RackcarvestepStage.POLISH, result.stage)
    }

    /** 分界 3.0 归高阶：恰为 3.0 计入开坯，不留选材档。 */
    @Test
    fun `边界三点零归开坯高阶`() {
        val result = host.classify(3.0)
        assertEquals(RackcarvestepStage.BLANK, result.stage)
    }

    /** 分界 6.0 归高阶：恰为 6.0 计入雕峰。 */
    @Test
    fun `边界六点零归雕峰高阶`() {
        val result = host.classify(6.0)
        assertEquals(RackcarvestepStage.CARVE, result.stage)
    }

    /** 分界 10.0 归高阶：恰为 10.0 计入开凹。 */
    @Test
    fun `边界十点零归开凹高阶`() {
        val result = host.classify(10.0)
        assertEquals(RackcarvestepStage.NOTCH, result.stage)
    }

    /** 分界 15.0 归高阶：恰为 15.0 计入打磨。 */
    @Test
    fun `边界十五点零归打磨高阶`() {
        val result = host.classify(15.0)
        assertEquals(RackcarvestepStage.POLISH, result.stage)
    }

    /** 边界命中标记：恰压分界值时置真。 */
    @Test
    fun `恰压边界标记命中`() {
        assertTrue(host.classify(6.0).boundaryHit)
        assertFalse(host.classify(6.5).boundaryHit)
    }

    /** NaN 宽度：返 NaN 错误码，不抛异常。 */
    @Test
    fun `宽度为 NaN 返回非法码`() {
        val result = host.classify(Double.NaN)
        assertEquals(RackcarvestepCode.ERR_NAN, result.code)
    }

    /** 负宽度：返负值错误码。 */
    @Test
    fun `宽度为负返回负值码`() {
        val result = host.classify(-2.0)
        assertEquals(RackcarvestepCode.ERR_NEGATIVE, result.code)
    }

    /** 超上限宽度：返超尺寸错误码。 */
    @Test
    fun `宽度超上限返回超尺寸码`() {
        val result = host.classify(300.0)
        assertEquals(RackcarvestepCode.ERR_OVERSIZE, result.code)
    }

    /** 幂等：同一宽度连判两次，阶号一致。 */
    @Test
    fun `同一宽度复判阶号一致`() {
        assertTrue(host.isIdempotent(8.0))
    }

    /** 批量落阶：条数与顺序保持不变。 */
    @Test
    fun `批量落阶保持顺序`() {
        val results = host.classifyAll(listOf(1.0, 12.0, 20.0))
        assertEquals(3, results.size)
        assertEquals(RackcarvestepStage.SELECT, results[0].stage)
        assertEquals(RackcarvestepStage.NOTCH, results[1].stage)
        assertEquals(RackcarvestepStage.POLISH, results[2].stage)
    }

    /** 区间口径：开坯档下界 3.0 含、上界 6.0 不含。 */
    @Test
    fun `档位区间下界含上界不含`() {
        val result = host.classify(4.0)
        assertEquals(3.0, result.lowerBound, 1e-9)
        assertEquals(6.0, result.upperBound, 1e-9)
    }

    /** 汇总：各档件数分组计数。 */
    @Test
    fun `汇总统计各档件数`() {
        val stats = RackcarvestepStats()
        stats.record(host.classify(1.0))
        stats.record(host.classify(4.0))
        stats.record(host.classify(4.0))
        val report = stats.summarize()
        assertEquals(2, report.stageCounts[RackcarvestepStage.BLANK])
        assertEquals(1, report.stageCounts[RackcarvestepStage.SELECT])
    }

    /** 汇总：非法条目计入未定阶。 */
    @Test
    fun `汇总非法条目计入未定阶`() {
        val stats = RackcarvestepStats()
        stats.record(host.classify(Double.NaN))
        val report = stats.summarize()
        assertEquals(1, report.unresolved)
    }

    @Test
    fun `filter counts stage helpers`() {
        val results = host.classifyAll(listOf(1.0, 4.0, 6.0, Double.NaN, 300.0))
        assertEquals(1, host.filterStage(results, RackcarvestepStage.BLANK).size)
        assertEquals(1, host.boundaryCount(results))
        assertEquals(2, host.unresolvedCount(results))
        assertEquals("雕峰", host.stageNameOf(8.0))
        assertTrue(host.isValidWidth(8.0))
        assertFalse(host.isValidWidth(-1.0))
    }

    @Test
    fun `calc labels bounds helpers`() {
        assertEquals(listOf(3.0, 6.0, 10.0, 15.0), RackcarvestepCalc.boundaries())
        assertTrue(RackcarvestepCalc.isValidStage(2))
        assertFalse(RackcarvestepCalc.isValidStage(-1))
        assertTrue(RackcarvestepCalc.isNegative(-2.0))
        assertTrue(RackcarvestepCalc.isOversize(300.0))
        assertTrue(RackcarvestepCalc.bandLabel(RackcarvestepStage.POLISH).contains("以上"))
        assertEquals("料窄待选材", RackcarvestepCalc.widthLabel(1.0))
        assertEquals(5, RackcarvestepCalc.bandCount())
        assertEquals(3.0, RackcarvestepCalc.lowerBoundOf(RackcarvestepStage.BLANK), 1e-9)
        assertEquals(6.0, RackcarvestepCalc.upperBoundOf(RackcarvestepStage.BLANK), 1e-9)
    }
}
