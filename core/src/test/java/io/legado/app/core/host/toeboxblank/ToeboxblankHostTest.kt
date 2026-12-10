package io.legado.app.core.host.toeboxblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host 测试：逐类核对坏输入返回确定对象，覆盖空态、边界、非法值、幂等与统计。
 * 为什么每个用例先断言情形码再断言值：情形归类错了，值兜底再对也算口径漂移。
 */
class ToeboxblankHostTest {

    private val host = ToeboxblankHost()
    private val stats = ToeboxblankStats()

    /** 空鞋楦：整条记录缺失，返回默认中段码对象。 */
    @Test
    fun `空鞋楦兜底`() {
        val result = host.resolveEmpty()
        assertEquals(BlankCase.EMPTY_LAST, result.case)
        assertTrue(result.repaired)
        assertEquals(ToeboxblankDefaults.LENGTH_MM, result.lengthMm, 1e-9)
    }

    /** 零脚长：归入零脚长情形并修复。 */
    @Test
    fun `零脚长兜底`() {
        val result = host.resolve(0.0, 95.0, 250.0)
        assertEquals(BlankCase.ZERO_LENGTH, result.case)
        assertTrue(result.repaired)
    }

    /** 负脚宽：归入负脚宽情形并修复。 */
    @Test
    fun `负脚宽兜底`() {
        val result = host.resolve(250.0, -12.0, 250.0)
        assertEquals(BlankCase.NEG_WIDTH, result.case)
        assertTrue(result.repaired)
    }

    /** 三项全 NaN：归入全 NaN 情形。 */
    @Test
    fun `全 NaN 兜底`() {
        val result = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, result.case)
        assertTrue(result.repaired)
    }

    /** 极巨：脚长 500 超上限，归入极巨情形。 */
    @Test
    fun `极巨超限兜底`() {
        val result = host.resolve(500.0, 95.0, 250.0)
        assertEquals(BlankCase.HUGE, result.case)
        assertTrue(result.repaired)
    }

    /** 极微：脚长 80 低于下限，归入极微情形。 */
    @Test
    fun `极微不足兜底`() {
        val result = host.resolve(80.0, 95.0, 250.0)
        assertEquals(BlankCase.TINY, result.case)
        assertTrue(result.repaired)
    }

    /** 正常记录：原值透传，不标记修复。 */
    @Test
    fun `合法输入透传`() {
        val result = host.resolve(250.0, 95.0, 250.0)
        assertEquals(BlankCase.OK, result.case)
        assertFalse(result.repaired)
        assertEquals(250.0, result.lengthMm, 1e-9)
    }

    /** 六类兜底结果均非 null：逐项取字段不触发空指针。 */
    @Test
    fun `兜底结果字段齐全`() {
        val cases = listOf(
            host.resolveEmpty(),
            host.resolve(0.0, 95.0, 250.0),
            host.resolve(250.0, -12.0, 250.0),
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(500.0, 95.0, 250.0),
            host.resolve(80.0, 95.0, 250.0)
        )
        cases.forEach { result ->
            assertTrue(result.reason.isNotEmpty())
            assertTrue(result.lengthMm > 0.0)
            assertTrue(result.widthMm > 0.0)
            assertTrue(result.girthMm > 0.0)
        }
    }

    /** 极端入参不崩：正负无穷、负值混合调用全部返回对象。 */
    @Test
    fun `极端入参不抛异常`() {
        host.resolve(Double.POSITIVE_INFINITY, -30.0, Double.NEGATIVE_INFINITY)
        host.resolve(-1.0, Double.NaN, 0.0)
        host.resolveEmpty()
    }

    /** 兜底默认值必须落在合法区间内。 */
    @Test
    fun `兜底值在合法区间`() {
        val result = host.resolveEmpty()
        assertTrue(result.lengthMm in ToeboxblankBounds.LENGTH_MIN..ToeboxblankBounds.LENGTH_MAX)
        assertTrue(result.widthMm in ToeboxblankBounds.WIDTH_MIN..ToeboxblankBounds.WIDTH_MAX)
        assertTrue(result.girthMm in ToeboxblankBounds.GIRTH_MIN..ToeboxblankBounds.GIRTH_MAX)
    }

    /** 幂等：同一坏输入两次解析结果一致。 */
    @Test
    fun `重复解析结果一致`() {
        val first = host.resolve(0.0, -5.0, Double.NaN)
        val second = host.resolve(0.0, -5.0, Double.NaN)
        assertEquals(first, second)
    }

    /** 单项非有限值：局部 NaN 也走修复，不泄露 NaN 到下游。 */
    @Test
    fun `局部非有限值修复`() {
        val result = host.resolve(Double.NaN, 95.0, 250.0)
        assertTrue(result.repaired)
        assertTrue(result.lengthMm.isFinite())
    }

    /** 单项解析：长度越界返回默认值与修复标记。 */
    @Test
    fun `单字段长度兜底`() {
        val (value, repaired) = host.resolveLength(0.0)
        assertEquals(ToeboxblankDefaults.LENGTH_MM, value, 1e-9)
        assertTrue(repaired)
        val (okValue, okRepaired) = host.resolveLength(260.0)
        assertEquals(260.0, okValue, 1e-9)
        assertFalse(okRepaired)
    }

    /** 单项解析：负楦围修复为默认楦围。 */
    @Test
    fun `单字段楦围兜底`() {
        val (value, repaired) = host.resolveGirth(-20.0)
        assertEquals(ToeboxblankDefaults.GIRTH_MM, value, 1e-9)
        assertTrue(repaired)
    }

    /** 批次统计：修复率与情形分布。 */
    @Test
    fun `批次修复率统计`() {
        val results = listOf(
            host.resolveEmpty(),
            host.resolve(0.0, 95.0, 250.0),
            host.resolve(250.0, 95.0, 250.0)
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(2, summary.repairedCount)
        assertEquals(2.0 / 3.0, summary.repairRate, 1e-9)
    }

    /** 六类情形计数：空鞋楦命中一次。 */
    @Test
    fun `按情形计数`() {
        val results = listOf(host.resolveEmpty(), host.resolve(80.0, 95.0, 250.0))
        assertEquals(1, stats.countCase(results, BlankCase.EMPTY_LAST))
        assertEquals(1, stats.countCase(results, BlankCase.TINY))
    }

    /** 兜底值自检：整批修复结果均在区间内。 */
    @Test
    fun `兜底值整批合法`() {
        val results = listOf(
            host.resolveEmpty(),
            host.resolve(500.0, 95.0, 250.0),
            host.resolve(250.0, -12.0, 250.0)
        )
        assertTrue(stats.repairedValuesValid(results))
    }

    /** 完好率：未修复条目占比。 */
    @Test
    fun `完好率统计`() {
        val results = listOf(
            host.resolve(250.0, 95.0, 250.0),
            host.resolve(0.0, 95.0, 250.0)
        )
        assertEquals(0.5, stats.pristineRate(results), 1e-9)
    }

    /** 空批次统计：零值兜底，不抛异常。 */
    @Test
    fun `空批次兜底`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.repairRate, 1e-9)
        assertTrue(stats.repairedValuesValid(emptyList()))
    }

    /** 主路径：长 120、宽 50、围 150 压下限等号，不属极微，合法透传。 */
    @Test
    fun `下限等号值合法透传`() {
        val result = host.resolve(120.0, 50.0, 150.0)
        assertEquals(BlankCase.OK, result.case)
        assertFalse(result.repaired)
    }

    /** 边界：长 320、宽 140、围 380 压上限等号，不属极巨，合法透传。 */
    @Test
    fun `上限等号值合法透传`() {
        val result = host.resolve(320.0, 140.0, 380.0)
        assertEquals(BlankCase.OK, result.case)
        assertFalse(result.repaired)
    }
}
