package io.legado.app.core.host.slateblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SlateBlankHost 单元测试：六类退化输入归属、固定兜底档、非空不崩、
 * 幂等、批次归集与退化率。JUnit4。
 */
class SlateBlankHostTest {

    private val host = SlateBlankHost()
    private val stats = SlateBlankStats()

    /** 空简：长宽皆零归空简。 */
    @Test
    fun emptySlipClassified() {
        val report = host.resolve(0.0, 0.0, 0.4)
        assertEquals(BlankCategory.EMPTY_SLIP, report.category)
    }

    /** 零字径：字径为零归零字径。 */
    @Test
    fun zeroDiameterClassified() {
        val report = host.resolve(20.0, 1.2, 0.0)
        assertEquals(BlankCategory.ZERO_DIAMETER, report.category)
    }

    /** 负宽：简宽为负归负宽。 */
    @Test
    fun negativeWidthClassified() {
        val report = host.resolve(20.0, -1.0, 0.4)
        assertEquals(BlankCategory.NEGATIVE_WIDTH, report.category)
    }

    /** 全 NaN：三数皆非数归全 NaN。 */
    @Test
    fun allNanClassified() {
        val report = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCategory.ALL_NAN, report.category)
    }

    /** 极巨：简长超上限归极巨。 */
    @Test
    fun giantClassified() {
        val report = host.resolve(200000.0, 1.2, 0.4)
        assertEquals(BlankCategory.GIANT, report.category)
    }

    /** 极微：字径低于下限归极微。 */
    @Test
    fun tinyClassified() {
        val report = host.resolve(20.0, 1.2, 1.0E-9)
        assertEquals(BlankCategory.TINY, report.category)
    }

    /** 标准尺寸：成形。 */
    @Test
    fun validInputClassified() {
        val report = host.resolve(23.0, 1.2, 0.4)
        assertTrue(report.isValid)
        assertEquals(BlankCategory.VALID, report.category)
    }

    /** 任何输入报告都非空。 */
    @Test
    fun reportNeverNull() {
        assertNotNull(host.resolve(Double.NaN, 0.0, -3.0))
    }

    /** 残缺非数：不崩，归入退化类。 */
    @Test
    fun partialNanDoesNotThrow() {
        val report = host.resolve(Double.NaN, 1.2, 0.4)
        assertTrue(!report.isValid)
    }

    /** 退化简兜底总载字固定三十二。 */
    @Test
    fun fallbackTotalFixed() {
        val report = host.resolve(0.0, 0.0, 0.4)
        assertEquals(BlankFallback.TOTAL, report.fallbackTotal)
    }

    /** 退化简兜底行数固定四行。 */
    @Test
    fun fallbackRowsFixed() {
        val report = host.resolve(20.0, -1.0, 0.4)
        assertEquals(BlankFallback.ROWS, report.fallbackRows)
        assertEquals(BlankFallback.CHARS_PER_ROW, report.fallbackCharsPerRow)
    }

    /** 负长：同样按负尺寸兜底。 */
    @Test
    fun negativeLengthDegenerate() {
        val report = host.resolve(-5.0, 1.2, 0.4)
        assertEquals(BlankCategory.NEGATIVE_WIDTH, report.category)
    }

    /** 幂等：同一输入两次解析类别与兜底档一致。 */
    @Test
    fun resolveIsIdempotent() {
        val first = host.resolve(200000.0, 1.2, 0.4)
        val second = host.resolve(200000.0, 1.2, 0.4)
        assertEquals(first, second)
    }

    /** 无穷大：归极巨，不崩。 */
    @Test
    fun infiniteClassifiedGiant() {
        val report = host.resolve(Double.POSITIVE_INFINITY, 1.2, 0.4)
        assertEquals(BlankCategory.GIANT, report.category)
    }

    /** 批次归集：各类计数入账，退化数单列。 */
    @Test
    fun summarizeBatchByCategory() {
        val reports = listOf(
            host.resolve(23.0, 1.2, 0.4),
            host.resolve(0.0, 0.0, 0.4),
            host.resolve(20.0, 1.2, 0.0),
            host.resolve(20.0, -1.0, 0.4)
        )
        val s = stats.summarize(reports)
        assertEquals(4, s.total)
        assertEquals(1, s.validCount)
        assertEquals(3, s.degenerateCount)
        assertEquals(1, s.byCategory[BlankCategory.EMPTY_SLIP])
    }

    /** 兜底使用次数等于退化简数。 */
    @Test
    fun fallbackUsageEqualsDegenerate() {
        val reports = listOf(
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(200000.0, 1.2, 0.4)
        )
        val s = stats.summarize(reports)
        assertEquals(s.degenerateCount, s.fallbackUsage)
    }

    /** 空批：计数全零，退化率记零。 */
    @Test
    fun summarizeEmptyBatch() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, stats.degenerateRatio(emptyList()), 1.0E-9)
    }
}
