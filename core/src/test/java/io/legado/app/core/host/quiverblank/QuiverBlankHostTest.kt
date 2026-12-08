package io.legado.app.core.host.quiverblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * quiverblank 单测：覆盖六类空态分档、清洗确定性、非法入参回收、幂等、空态与统计归集。
 * 断言围绕 Host 分档结果与 Stats 聚合板展开；所有结果非空、不抛异常。
 */
class QuiverBlankHostTest {

    /** 空甲片：空列表单独挂 EMPTY 桶，清洗对象回落默认零值，不计回收。 */
    @Test
    fun `空列表归空甲片桶`() {
        val outcomes = QuiverBlankHost.classifyAll(emptyList())
        assertEquals(1, outcomes.size)
        val outcome = outcomes.first()
        assertEquals(BlankBucket.EMPTY, outcome.bucket)
        assertFalse(outcome.recovered)
        assertNotNull(outcome.sanitized)
    }

    /** 零厚度：厚度为零归 ZERO_THICKNESS，其余字段保留。 */
    @Test
    fun `零厚度归零厚度桶`() {
        val case = BlankCase(100.0, 40.0, 0.0, 20.0)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(BlankBucket.ZERO_THICKNESS, outcome.bucket)
        assertEquals(100.0, outcome.sanitized.length, 1e-9)
        assertTrue(outcome.recovered)
    }

    /** 负叠量：归 NEGATIVE_OVERLAP，清洗时叠量夹回零，其余字段不动。 */
    @Test
    fun `负叠量夹回零`() {
        val case = BlankCase(100.0, 40.0, 5.0, -6.0)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(BlankBucket.NEGATIVE_OVERLAP, outcome.bucket)
        assertEquals(0.0, outcome.sanitized.overlap, 1e-9)
        assertEquals(5.0, outcome.sanitized.thickness, 1e-9)
    }

    /** 全 NaN：四项均 NaN 归 ALL_NAN，清洗对象回落默认零值。 */
    @Test
    fun `全 NaN 回落默认零值`() {
        val case = BlankCase(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(BlankBucket.ALL_NAN, outcome.bucket)
        assertEquals(0.0, outcome.sanitized.length, 1e-9)
        assertEquals(0.0, outcome.sanitized.overlap, 1e-9)
        assertTrue(outcome.recovered)
    }

    /** 极巨：片长越过上限归 EXTREME_MAX，清洗夹紧到上限。 */
    @Test
    fun `极巨值夹紧到上限`() {
        val case = BlankCase(2.0e6, 40.0, 5.0, 20.0)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(BlankBucket.EXTREME_MAX, outcome.bucket)
        assertEquals(QuiverBlankHost.extremeMax(), outcome.sanitized.length, 1e-9)
    }

    /** 极微：非零片宽低于下限归 EXTREME_MIN，清洗抬到下限。 */
    @Test
    fun `极微值抬到下限`() {
        val case = BlankCase(100.0, 1.0e-12, 5.0, 20.0)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(BlankBucket.EXTREME_MIN, outcome.bucket)
        assertEquals(QuiverBlankHost.extremeMin(), outcome.sanitized.width, 1e-9)
    }

    /** 正常入参：六类空态均不命中归 OK，原值放行，不计回收。 */
    @Test
    fun `正常入参归正常桶`() {
        val case = BlankCase(100.0, 40.0, 5.0, 20.0)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(BlankBucket.OK, outcome.bucket)
        assertFalse(outcome.recovered)
        assertTrue(QuiverBlankHost.isNormal(case))
    }

    /** 六类结果对象均非空：桶位、清洗对象、文案三项齐备。 */
    @Test
    fun `各档结果对象均非空`() {
        val cases = listOf(
            BlankCase(0.0, 0.0, 0.0, 0.0),
            BlankCase(100.0, 40.0, 0.0, 20.0),
            BlankCase(100.0, 40.0, 5.0, -1.0),
            BlankCase(Double.NaN, Double.NaN, Double.NaN, Double.NaN),
            BlankCase(3.0e6, 40.0, 5.0, 20.0),
            BlankCase(100.0, 2.0e-12, 5.0, 20.0)
        )
        for (outcome in QuiverBlankHost.classifyAll(cases)) {
            assertNotNull(outcome.bucket)
            assertNotNull(outcome.sanitized)
            assertNotNull(outcome.message)
        }
    }

    /** 幂等：同一条目连分两次，桶位与清洗对象逐项一致。 */
    @Test
    fun `重复分档结果一致`() {
        val case = BlankCase(2.0e6, 1.0e-12, 5.0, -3.0)
        val first = QuiverBlankHost.classify(case)
        val second = QuiverBlankHost.classify(case)
        assertEquals(first.bucket, second.bucket)
        assertEquals(first.sanitized, second.sanitized)
    }

    /** 部分 NaN：单字段 NaN 夹为零，结果确定不崩；不按全 NaN 归桶。 */
    @Test
    fun `部分 NaN 夹零后确定落档`() {
        val case = BlankCase(Double.NaN, 40.0, 5.0, 20.0)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(0.0, outcome.sanitized.length, 1e-9)
        assertNotNull(outcome.bucket)
    }

    /** 空态统计板：空表 total 为零，各桶计数为零，不返 null。 */
    @Test
    fun `空表统计板全零`() {
        val board = QuiverBlankStats.tally(emptyList())
        assertEquals(0, board.total)
        assertEquals(0, board.okCount)
        assertTrue(QuiverBlankStats.recoveredBuckets(board).isEmpty())
    }

    /** 混合批次：桶位逐条归集，回收数与异常数分别累加。 */
    @Test
    fun `混合批次桶位归集`() {
        val cases = listOf(
            BlankCase(100.0, 40.0, 5.0, 20.0),
            BlankCase(100.0, 40.0, 0.0, 20.0),
            BlankCase(100.0, 40.0, 5.0, -2.0),
            BlankCase(2.0e6, 40.0, 5.0, 20.0)
        )
        val board = QuiverBlankStats.tally(QuiverBlankHost.classifyAll(cases))
        assertEquals(4, board.total)
        assertEquals(1, board.okCount)
        assertEquals(3, board.abnormalCount)
        assertEquals(1, QuiverBlankStats.bucketCount(board, BlankBucket.ZERO_THICKNESS))
        assertEquals(1, QuiverBlankStats.bucketCount(board, BlankBucket.NEGATIVE_OVERLAP))
        assertEquals(1, QuiverBlankStats.bucketCount(board, BlankBucket.EXTREME_MAX))
    }

    /** 桶位中文名反查：知名桶位命中，未知名返回 null。 */
    @Test
    fun `桶位按中文名反查`() {
        assertEquals(BlankBucket.ALL_NAN, QuiverBlankHost.bucketByLabel("全NaN"))
        assertEquals(null, QuiverBlankHost.bucketByLabel("不存在桶位"))
    }

    /** 可回收判定：零厚度/负叠量/全 NaN/极巨/极微可回收，EMPTY 与 OK 不可回收。 */
    @Test
    fun `可回收桶位判定`() {
        assertTrue(QuiverBlankHost.isRecoverable(BlankBucket.EXTREME_MIN))
        assertFalse(QuiverBlankHost.isRecoverable(BlankBucket.EMPTY))
        assertFalse(QuiverBlankHost.isRecoverable(BlankBucket.OK))
    }

    /** 批量清洗：sanitizeAll 返回与原表等长的确定对象表。 */
    @Test
    fun `批量清洗表长一致`() {
        val cases = listOf(
            BlankCase(100.0, 40.0, 5.0, 20.0),
            BlankCase(2.0e6, 40.0, 5.0, 20.0)
        )
        val sanitized = QuiverBlankHost.sanitizeAll(cases)
        assertEquals(2, sanitized.size)
        assertNotNull(sanitized.first())
    }

    /** 档位优先级：零厚度先于极微判定，厚度为零不被抬到下限。 */
    @Test
    fun `零厚度优先于极微判定`() {
        val case = BlankCase(100.0, 40.0, 0.0, 20.0)
        val outcome = QuiverBlankHost.classify(case)
        assertEquals(BlankBucket.ZERO_THICKNESS, outcome.bucket)
        assertEquals(0.0, outcome.sanitized.thickness, 1e-9)
    }

    /** 统计辅助：正常率、异常率与主导桶位可查；全正常时汇总标记为正常。 */
    @Test
    fun `统计辅助比率与标记落位`() {
        val cases = listOf(BlankCase(100.0, 40.0, 5.0, 20.0))
        val board = QuiverBlankStats.tally(QuiverBlankHost.classifyAll(cases))
        assertEquals(1.0, QuiverBlankStats.normalRate(board), 1e-9)
        assertEquals(0.0, QuiverBlankStats.abnormalRate(board), 1e-9)
        assertTrue(QuiverBlankStats.allOk(board))
        assertEquals(BlankBucket.OK.label, QuiverBlankStats.summaryTag(board))
    }

    @Test
    fun `describe defaults order`() {
        val ok = BlankCase(100.0, 40.0, 5.0, 20.0)
        assertTrue(QuiverBlankHost.describe(QuiverBlankHost.classify(ok)).contains("正常"))
        val def = QuiverBlankHost.defaultCase()
        assertEquals(0.0, def.length, 1e-9)
        assertEquals(0.0, def.overlap, 1e-9)
        assertEquals(1.0e6, QuiverBlankHost.extremeMax(), 1e-12)
        assertEquals(1.0e-9, QuiverBlankHost.extremeMin(), 1e-12)
        assertEquals(BlankBucket.EXTREME_MIN.order, QuiverBlankHost.orderOf(BlankBucket.EXTREME_MIN))
        assertEquals(7, QuiverBlankHost.allBuckets().size)
    }

    @Test
    fun `first sanitized direct sanitize`() {
        val cases = listOf(okCase(), BlankCase(100.0, 40.0, 0.0, 20.0))
        // 笔误回正：firstSanitized 返回可空 BlankCase?，长度是 Double；先 assertNotNull 再取非空长度，避免 Double? 传给 Double 形参，未新增主源成员。
        val first = QuiverBlankHost.firstSanitized(cases)
        assertNotNull(first)
        assertEquals(100.0, first!!.length, 1e-9)
        assertEquals(null, QuiverBlankHost.firstSanitized(emptyList()))

        val nan = BlankCase(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(QuiverBlankHost.defaultCase(), QuiverBlankHost.sanitize(nan, BlankBucket.ALL_NAN))
        assertFalse(QuiverBlankHost.isNormal(BlankCase(100.0, 40.0, 5.0, -1.0)))
    }

    private fun okCase() = BlankCase(100.0, 40.0, 5.0, 20.0)
}
