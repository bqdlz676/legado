package io.legado.app.core.host.sootbeatingstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 捶墨分阶测试：覆盖五阶落定、四档边界归属、负值兜底、空态统计与幂等性。
 * 边界归属以 Host 类注释写死口径为准：20/80/200 均归高阶。
 */
class SootBeatingStepHostTest {

    private val host = SootBeatingStepHost()
    private val stats = SootBeatingStepStats()

    @Test
    fun `零次捶打归烧烟`() {
        val ok = host.classify(0) as StepResult.Ok
        assertEquals(BeatingStage.SOOT_BURNING, ok.info.stage)
    }

    @Test
    fun `一次捶打归和胶`() {
        val ok = host.classify(1) as StepResult.Ok
        assertEquals(BeatingStage.GLUE_MIXING, ok.info.stage)
    }

    @Test
    fun `十九次仍归和胶`() {
        val ok = host.classify(19) as StepResult.Ok
        assertEquals(BeatingStage.GLUE_MIXING, ok.info.stage)
    }

    @Test
    fun `二十次边界归捶打高阶`() {
        val ok = host.classify(20) as StepResult.Ok
        assertEquals(BeatingStage.BEATING, ok.info.stage)
    }

    @Test
    fun `七十九次归捶打`() {
        val ok = host.classify(79) as StepResult.Ok
        assertEquals(BeatingStage.BEATING, ok.info.stage)
    }

    @Test
    fun `八十次边界归入模高阶`() {
        val ok = host.classify(80) as StepResult.Ok
        assertEquals(BeatingStage.MOLDING, ok.info.stage)
    }

    @Test
    fun `一百九十九次归入模`() {
        val ok = host.classify(199) as StepResult.Ok
        assertEquals(BeatingStage.MOLDING, ok.info.stage)
    }

    @Test
    fun `两百次边界归晾墨高阶`() {
        val ok = host.classify(200) as StepResult.Ok
        assertEquals(BeatingStage.DRYING, ok.info.stage)
    }

    @Test
    fun `负次数返回错误不抛异常`() {
        val fail = host.classify(-5) as StepResult.Fail
        assertEquals(StepErrorCode.NEGATIVE_HITS, fail.code)
        assertTrue(fail.reason.isNotEmpty())
    }

    @Test
    fun `空批次摘要计数为零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.count)
        assertEquals(0.0, summary.averageHits, 1e-9)
        assertEquals(-1, summary.furthestOrder)
    }

    @Test
    fun `五阶分布逐阶计数正确`() {
        val records = listOf(
            BeatingRecord(0, "一"),
            BeatingRecord(10, "二"),
            BeatingRecord(40, "三"),
            BeatingRecord(120, "四"),
            BeatingRecord(300, "五")
        )
        val summary = stats.summarize(records)
        assertEquals(5, summary.count)
        assertEquals(1, stats.countOf(summary, BeatingStage.SOOT_BURNING))
        assertEquals(1, stats.countOf(summary, BeatingStage.GLUE_MIXING))
        assertEquals(1, stats.countOf(summary, BeatingStage.BEATING))
        assertEquals(1, stats.countOf(summary, BeatingStage.MOLDING))
        assertEquals(1, stats.countOf(summary, BeatingStage.DRYING))
    }

    @Test
    fun `空表均值受除零保护返回零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0.0, summary.averageHits, 1e-9)
        assertEquals(0.0, stats.progressRatio(summary), 1e-9)
    }

    @Test
    fun `同一批次两次判定结果一致幂等`() {
        val first = host.classify(60)
        val second = host.classify(60)
        assertEquals(first, second)
    }

    @Test
    fun `工序序号沿链条单调递增`() {
        assertTrue(host.orderOf(BeatingStage.SOOT_BURNING) < host.orderOf(BeatingStage.DRYING))
        assertEquals(0, host.orderOf(BeatingStage.SOOT_BURNING))
        assertEquals(4, host.orderOf(BeatingStage.DRYING))
    }

    @Test
    fun `极多次数归入晾墨`() {
        val ok = host.classify(9999) as StepResult.Ok
        assertEquals(BeatingStage.DRYING, ok.info.stage)
    }

    @Test
    fun `相邻边界十九与二十分属两阶`() {
        val low = host.classify(19) as StepResult.Ok
        val high = host.classify(20) as StepResult.Ok
        assertFalse(low.info.stage == high.info.stage)
    }

    @Test
    fun `汇总时剔除负次记录`() {
        val records = listOf(BeatingRecord(30, "正"), BeatingRecord(-2, "负"))
        val summary = stats.summarize(records)
        assertEquals(1, summary.count)
    }

    @Test
    fun `同阶判定一致异阶判定相左`() {
        assertTrue(host.sameStage(BeatingRecord(20, "a"), BeatingRecord(40, "b")))
        assertFalse(host.sameStage(BeatingRecord(0, "a"), BeatingRecord(40, "b")))
    }

    @Test
    fun `阶段进入阈值与边界口径一致`() {
        assertEquals(1, host.thresholdOf(BeatingStage.GLUE_MIXING))
        assertEquals(20, host.thresholdOf(BeatingStage.BEATING))
        assertEquals(80, host.thresholdOf(BeatingStage.MOLDING))
        assertEquals(200, host.thresholdOf(BeatingStage.DRYING))
    }

    @Test
    fun `距下一阶差额按阈值计算`() {
        val remain = host.hitsToNextStage(BeatingRecord(10, "x"))
        assertEquals(10, remain)
        val finalRemain = host.hitsToNextStage(BeatingRecord(300, "y"))
        assertEquals(0, finalRemain)
    }

    @Test
    fun `边界次数被识别为交接点`() {
        assertTrue(host.isBoundary(20))
        assertTrue(host.isBoundary(80))
        assertFalse(host.isBoundary(21))
    }

    // 手算：和胶档下限 GLUE_MIN_HITS=1 也在边界清单内；0 锤属烧烟起点非交接边界。
    @Test
    fun `和胶边界一识别为交接点零锤不是`() {
        assertTrue(host.isBoundary(1))
        assertFalse(host.isBoundary(0))
    }

    // 手算：20 锤已入捶打阶，下一阶入模阈值 80，差额 80-20=60；末阶差额回 0 已另测。
    @Test
    fun `捶打边界二十距入模还差六十锤`() {
        assertEquals(60, host.hitsToNextStage(BeatingRecord(20, "x")))
    }

    @Test
    fun `边界批次单独计数`() {
        val records = listOf(BeatingRecord(20, "a"), BeatingRecord(21, "b"), BeatingRecord(80, "c"))
        assertEquals(2, stats.boundaryCount(records))
    }

    @Test
    fun `阶段占比合计为一`() {
        val records = listOf(BeatingRecord(0, "a"), BeatingRecord(40, "b"))
        val summary = stats.summarize(records)
        val total = BeatingStage.values().sumOf { stats.percentageOf(summary, it) }
        assertEquals(1.0, total, 1e-9)
    }

    @Test
    fun `阶段中文注记可生成`() {
        val note = host.describe(BeatingRecord(40, "批次甲"))
        assertTrue(note.contains("捶打"))
    }
}
