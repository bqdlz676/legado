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

    /** 过渡短句：同阶平笔、入重按笔、入轻提笔。 */
    @Test
    fun `transition phrases by rank direction`() {
        assertEquals("平笔驻", host.transition(CallusStepStage.ZHU, CallusStepStage.ZHU))
        assertEquals("按笔由驻入顿", host.transition(CallusStepStage.ZHU, CallusStepStage.DUN))
        assertEquals("提笔由顿入驻", host.transition(CallusStepStage.DUN, CallusStepStage.ZHU))
    }

    /** 相邻阶：最重阶无上邻，最轻阶无下邻，驻的上邻是顿。 */
    @Test
    fun `neighbor ends and middle`() {
        assertEquals(null, host.heavierNeighbor(CallusStepStage.DUN))
        assertEquals(null, host.lighterNeighbor(CallusStepStage.FEI))
        assertEquals(CallusStepStage.DUN, host.heavierNeighbor(CallusStepStage.ZHU))
    }

    /** 排名比较：顿重于飞。 */
    @Test
    fun `rank compare dun above fei`() {
        assertTrue(host.compareRank(CallusStepStage.DUN, CallusStepStage.FEI) > 0)
    }

    /** 区间粗筛：合法真，越界与非有限假。 */
    @Test
    fun `force in range coarse filter`() {
        assertTrue(host.forceInRange(50.0))
        assertFalse(host.forceInRange(-1.0))
        assertFalse(host.forceInRange(Double.NaN))
    }

    /** 动作短句：合法拼阶名动作字，非法返无动作。 */
    @Test
    fun `pressure word valid and invalid`() {
        assertEquals("顿按", host.pressureWord(host.classify(CallusStepInput(85.0))))
        assertEquals("无动作", host.pressureWord(host.classify(CallusStepInput(-1.0))))
    }

    /** 错误码文案三态固定。 */
    @Test
    fun `explain code phrases`() {
        assertEquals("笔力分数非有限值", host.explain(CallusStepCode.ERR_NONFINITE))
        assertEquals("笔力分数超出0到100区间", host.explain(CallusStepCode.ERR_RANGE))
        assertEquals("正常", host.explain(CallusStepCode.OK))
    }

    /** 边界对照表六条、全阶序列五阶。 */
    @Test
    fun `boundary table and all stages`() {
        assertEquals(6, host.boundaryTable().size)
        assertEquals(6, host.attributionMap().size)
        assertEquals(5, host.allStages().size)
    }

    /** 非法分数直取：标签未定档、排名 0。 */
    @Test
    fun `direct getters invalid fallback`() {
        assertEquals("未定档", host.stageLabelOf(101.0))
        assertEquals(0, host.rankOf(101.0))
    }

    /** 空报告：计数归零、主导阶未定档、均值与边界零。 */
    @Test
    fun `empty report zeroed`() {
        val report = stats.summarize(emptyList())
        assertEquals(0, report.sampleCount)
        assertEquals(0, report.okCount)
        assertEquals(0, report.errorCount)
        assertEquals("未定档", report.dominantStage)
        assertEquals(0.0, report.averageRank, 0.0)
        assertEquals(0, report.boundaryCount)
    }

    /** 成功失败占比互补，边界占比无成功样本回落零。 */
    @Test
    fun `ratios complement and boundary fallback`() {
        val results = listOf(
            host.classify(CallusStepInput(85.0)),
            host.classify(CallusStepInput(-1.0))
        )
        assertEquals(0.5, stats.errorRatio(results), 0.0)
        assertEquals(0.5, stats.okRatio(results), 0.0)
        assertEquals(0.0, stats.boundaryRatio(results), 0.0)
    }

    /** 最重最轻阶：成功样本内按排名取两端。 */
    @Test
    fun `heaviest and lightest stage`() {
        val results = listOf(
            host.classify(CallusStepInput(85.0)),
            host.classify(CallusStepInput(30.0))
        )
        assertEquals("顿", stats.heaviestStage(results))
        assertEquals("走", stats.lightestStage(results))
    }

    /** 阶序计数表从重到轻铺五桶，空阶补 0。 */
    @Test
    fun `ordered counts five buckets`() {
        val results = listOf(host.classify(CallusStepInput(85.0)))
        val counts = stats.orderedCounts(results)
        assertEquals(5, counts.size)
        assertEquals("顿" to 1, counts.first())
        assertEquals("飞" to 0, counts.last())
    }

    /** 汇总两次相等，统计层无可变状态。 */
    @Test
    fun `summarize idempotent`() {
        val results = listOf(host.classify(CallusStepInput(50.0)))
        assertTrue(stats.idempotent(results))
    }

    /** 无穷分数同样归非有限错误码，不落任何一阶。 */
    @Test
    fun `infinite score returns nonfinite error`() {
        val result = host.classify(CallusStepInput(Double.POSITIVE_INFINITY))
        assertEquals(CallusStepCode.ERR_NONFINITE, result.errorCode)
    }

    /** 边界识别真值：四条内边界与两端点命中，阶内中点不命中。 */
    @Test
    fun `boundary predicate true on edges and endpoints`() {
        assertTrue(host.isBoundary(20.0))
        assertTrue(host.isBoundary(100.0))
        assertTrue(host.isBoundary(0.0))
        assertFalse(host.isBoundary(50.0))
    }

    /** 轻阶相邻：驻的下一阶是行；两端点已在 neighbor 用例覆盖。 */
    @Test
    fun `lighter neighbor of zhu is xing`() {
        assertEquals(CallusStepStage.XING, host.lighterNeighbor(CallusStepStage.ZHU))
    }

    /** 按排名取阶：5 取顿，越界排名返空。 */
    @Test
    fun `byRank resolves stage or null`() {
        assertEquals(CallusStepStage.DUN, CallusStepTable.byRank(5))
        assertEquals(null, CallusStepTable.byRank(0))
    }

    /** 高阶带宽闭区间多算 1 分；动作描述拼阶名与笔法字。 */
    @Test
    fun `stage band width and describe`() {
        assertEquals(21.0, CallusStepStage.DUN.bandWidth(), 1e-9)
        assertEquals("顿按", CallusStepStage.DUN.describe())
    }

    /** 校验直返码：区间内 OK，越界 RANGE。 */
    @Test
    fun `validate returns ok and range codes`() {
        assertEquals(CallusStepCode.OK, host.validate(CallusStepInput(50.0)))
        assertEquals(CallusStepCode.ERR_RANGE, host.validate(CallusStepInput(101.0)))
    }
}
