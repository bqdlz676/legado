package io.legado.app.core.host.foldlayerstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * foldlayerstep 测试：覆盖五阶正常落阶、四条边界等值归属、非法入参、
 * 幂等、空态汇总与阶段分布；边界值归属是本包重点，逐条钉死。
 */
class FoldLayerStepHostTest {

    private val host = FoldLayerStepHost()
    private val stats = FoldLayerStepStats()

    @Test
    fun `零次对折落起稿阶`() {
        // foldCount=0 是折次下界，未对折，归起稿。
        val r = host.classifyByFold(0)
        assertTrue(r.ok)
        assertEquals(CutStage.DRAFT, r.stage)
        assertEquals("起稿", r.stageZh)
    }

    @Test
    fun `边界折次1归折叠高阶不归起稿`() {
        // 左闭右开：1 恰为第一条边界，归折叠阶，不归起稿。
        val r = host.classifyByFold(1)
        assertEquals(CutStage.FOLD, r.stage)
        assertEquals(StepSpec.BOUNDARY_ONE, r.nearestBoundary)
    }

    @Test
    fun `折次2仍在折叠阶`() {
        // [1,3) 中段：2 次对折处于折叠阶。
        assertEquals(CutStage.FOLD, host.classifyByFold(2).stage)
    }

    @Test
    fun `边界折次3归粗剪高阶不归折叠`() {
        // 3 恰为第二条边界，归粗剪阶，不归折叠阶。
        val r = host.classifyByFold(3)
        assertEquals(CutStage.ROUGH, r.stage)
        assertEquals(StepSpec.BOUNDARY_TWO, r.nearestBoundary)
    }

    @Test
    fun `折次4仍在粗剪阶`() {
        // [3,5) 中段：4 次对折处于粗剪阶。
        assertEquals(CutStage.ROUGH, host.classifyByFold(4).stage)
    }

    @Test
    fun `边界折次5归细镂高阶不归粗剪`() {
        // 5 恰为第三条边界，归细镂阶，不归粗剪阶。
        val r = host.classifyByFold(5)
        assertEquals(CutStage.FINE, r.stage)
        assertEquals(StepSpec.BOUNDARY_THREE, r.nearestBoundary)
    }

    @Test
    fun `折次6仍在细镂阶`() {
        // [5,7) 中段：6 次对折处于细镂阶。
        assertEquals(CutStage.FINE, host.classifyByFold(6).stage)
    }

    @Test
    fun `边界折次7归揭离高阶不归细镂`() {
        // 7 恰为第四条边界，归揭离阶，不归细镂阶。
        val r = host.classifyByFold(7)
        assertEquals(CutStage.RELEASE, r.stage)
        assertEquals(StepSpec.BOUNDARY_FOUR, r.nearestBoundary)
    }

    @Test
    fun `折次12仍在揭离阶`() {
        // 硬上限内的最高折次，仍落揭离阶。
        assertEquals(CutStage.RELEASE, host.classifyByFold(12).stage)
    }

    @Test
    fun `负折次判非法折叠不抛异常`() {
        // 负折次无工序意义，返错误码对象而非抛异常。
        val r = host.classify(FoldLayerStepInput(-2, 0.1))
        assertNotNull(r)
        assertTrue(!r.ok)
        assertEquals(StepCode.BAD_FOLD, r.code)
    }

    @Test
    fun `超上限折次判非法折叠`() {
        // 13 次对折超出 MAX_FOLD=12，归非法折叠。
        val r = host.classify(FoldLayerStepInput(13, 0.1))
        assertEquals(StepCode.BAD_FOLD, r.code)
    }

    @Test
    fun `参考厚度NaN判非法NaN`() {
        // 浮点辅助入参缺失单列 BAD_NAN，与整数越界区分。
        val r = host.classify(FoldLayerStepInput(3, Double.NaN))
        assertEquals(StepCode.BAD_NAN, r.code)
        assertNotNull(r)
    }

    @Test
    fun `同入参连判两次幂等一致`() {
        // 幂等：Host 无缓存无随机，两次落阶阶段与边界一致。
        val input = FoldLayerStepInput(4, 0.1)
        val (first, second) = host.classifyTwice(input)
        assertEquals(first.stage, second.stage)
        assertEquals(first.nearestBoundary, second.nearestBoundary)
    }

    @Test
    fun `空批次汇总全零不除零`() {
        // 空态：汇总全零，合格率兜底为 0。
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.okCount)
        assertEquals("", s.dominantStage)
        assertEquals(0.0, stats.passRatio(emptyList()), 1e-9)
    }

    @Test
    fun `批量落阶顺序一致单条失败不拖垮批次`() {
        // 合法与非法混排：批次条数与入参一致，顺序不串。
        val inputs = listOf(
            FoldLayerStepInput(0, 0.1),
            FoldLayerStepInput(-1, 0.1),
            FoldLayerStepInput(7, 0.1)
        )
        val batch = host.classifyBatch(inputs)
        assertEquals(3, batch.size)
        assertEquals(CutStage.DRAFT, batch[0].stage)
        assertTrue(!batch[1].ok)
        assertEquals(CutStage.RELEASE, batch[2].stage)
    }

    @Test
    fun `阶段分组计数与单阶段计数一致`() {
        // 两条粗剪、一条细镂：分组与单阶段计数互相印证。
        val a = host.classifyByFold(3)
        val b = host.classifyByFold(4)
        val c = host.classifyByFold(5)
        val results = listOf(a, b, c)
        assertEquals(2, stats.countStage(results, CutStage.ROUGH))
        assertEquals(1, stats.countStage(results, CutStage.FINE))
        assertEquals(2, stats.summarize(results).stageCounts[CutStage.ROUGH.zh])
    }

    @Test
    fun `主阶取条数最多并列按序确定`() {
        // 三条折叠、一条粗剪：主阶为折叠。
        val results = listOf(
            host.classifyByFold(1),
            host.classifyByFold(2),
            host.classifyByFold(1),
            host.classifyByFold(3)
        )
        assertEquals("折叠", stats.summarize(results).dominantStage)
    }

    @Test
    fun `覆盖率统计不同阶段个数`() {
        // 起稿、折叠、揭离各一条：覆盖 3 个不同阶段。
        val results = listOf(
            host.classifyByFold(0),
            host.classifyByFold(1),
            host.classifyByFold(7)
        )
        assertEquals(3, stats.coveredStageCount(results))
    }

    @Test
    fun `阶段占比按成功样本归一`() {
        // 两条粗剪共三条成功：粗剪占比 2/3。
        val results = listOf(
            host.classifyByFold(3),
            host.classifyByFold(4),
            host.classifyByFold(5)
        )
        assertEquals(2.0 / 3.0, stats.stageShare(results, CutStage.ROUGH), 1e-9)
    }

    @Test
    fun `边界只读出口四条顺序正确`() {
        // 边界列表按折次轴升序，与 StepSpec 常量对应。
        assertEquals(listOf(1, 3, 5, 7), host.boundaries())
    }

    @Test
    fun `区间表五段与阶段一一对应`() {
        // 五段区间下界上界依次衔接；末段上界为哨兵 MAX_FOLD+1。
        val intervals = host.intervals()
        assertEquals(5, intervals.size)
        assertEquals(CutStage.DRAFT, intervals[0].stage)
        assertEquals(CutStage.RELEASE, intervals[4].stage)
    }

    @Test
    fun `边界值判定命中四条边界其余为否`() {
        // 1/3/5/7 命中；0/2/6 不命中。
        assertTrue(host.isBoundary(3))
        assertTrue(host.isBoundary(7))
        assertTrue(!host.isBoundary(0))
        assertTrue(!host.isBoundary(6))
    }

    @Test
    fun `相邻边界上下界配对正确`() {
        // 折次 4：下方边界 3，上方边界 5；揭离段上方返哨兵。
        val (lower, upper) = host.neighbors(4)
        assertEquals(3, lower)
        assertEquals(5, upper)
        val (highLower, highUpper) = host.neighbors(9)
        assertEquals(7, highLower)
        assertEquals(StepSpec.MAX_FOLD + 1, highUpper)
    }

    @Test
    fun `落阶描述串含阶段与要点`() {
        // 合法入参描述应含阶段中文名；非法入参返回错误说明。
        val ok = host.describe(FoldLayerStepInput(5, 0.1))
        assertTrue(ok.contains("细镂"))
        val bad = host.describe(FoldLayerStepInput(-1, 0.1))
        assertTrue(bad.isNotBlank())
    }

    @Test
    fun `批量带序号回写位置不串`() {
        // 两条入参：配对下标与结果一一对应。
        val indexed = host.classifyIndexed(listOf(FoldLayerStepInput(0, 0.1), FoldLayerStepInput(7, 0.1)))
        assertEquals(0, indexed[0].first)
        assertEquals(1, indexed[1].first)
        assertEquals(CutStage.DRAFT, indexed[0].second.stage)
    }

    @Test
    fun `最高最低阶段从成功样本选取`() {
        // 起稿、折叠、揭离混排：最高揭离，最低起稿。
        val results = listOf(host.classifyByFold(0), host.classifyByFold(2), host.classifyByFold(7))
        assertEquals(CutStage.RELEASE, stats.highestStage(results))
        assertEquals(CutStage.DRAFT, stats.lowestStage(results))
    }

    @Test
    fun `失败摘要按错误码聚合`() {
        // 一条负折次、一条 NaN 厚度：摘要各记一条。
        val results = listOf(
            host.classify(FoldLayerStepInput(-1, 0.1)),
            host.classify(FoldLayerStepInput(3, Double.NaN))
        )
        val summary = stats.invalidSummary(results)
        assertEquals(1, summary[StepCode.BAD_FOLD])
        assertEquals(1, summary[StepCode.BAD_NAN])
    }

    @Test
    fun `固定序阶段条数表缺阶段补零`() {
        // 只落折叠与揭离：表长五阶，其余阶段计数为零。
        val results = listOf(host.classifyByFold(1), host.classifyByFold(7))
        val ordered = stats.orderedStageCounts(results)
        assertEquals(5, ordered.size)
        assertEquals(1, ordered.first { it.first == "折叠" }.second)
        assertEquals(0, ordered.first { it.first == "细镂" }.second)
    }

    @Test
    fun `Host 窗口边界集合阶序注记出口回查`() {
        assertEquals(0..StepSpec.MAX_FOLD, host.foldCountWindow())
        assertEquals(setOf(1, 3, 5, 7), host.boundarySet())
        assertEquals(5, host.stageCodeOf(CutStage.RELEASE))
        assertTrue(host.stageNote(CutStage.RELEASE).contains("揭离"))
        assertEquals(0 to 1, host.neighbors(0))
        assertEquals(StepSpec.MAX_FOLD + 1, host.intervals()[4].upper)
        assertEquals(CutStage.FOLD, host.classifyByFold(1).stage)
    }

    @Test
    fun `Stats 批次合格率阶序覆盖失败分组边界对齐回查`() {
        val results = listOf(
            host.classifyByFold(0),
            host.classifyByFold(1),
            host.classifyByFold(3),
            host.classify(FoldLayerStepInput(-1, 0.1)),
            host.classify(FoldLayerStepInput(3, Double.NaN))
        )
        assertEquals(3, stats.summarize(results).okCount)
        assertEquals(2, stats.summarize(results).invalidCount)
        assertEquals(3.0 / 5.0, stats.passRatio(results), 1e-9)
        assertEquals(2.0 / 5.0, stats.invalidRatio(results), 1e-9)
        assertEquals(2.0, stats.averageStageCode(results), 1e-9)
        assertEquals(3.0 / 5.0, stats.completionRatio(results), 1e-9)
        assertEquals(listOf(CutStage.DRAFT, CutStage.FOLD, CutStage.ROUGH), stats.orderedStages(results))
        assertEquals(1, stats.countInvalidByCode(results, StepCode.BAD_FOLD))
        assertEquals(1, stats.countInvalidByCode(results, StepCode.BAD_NAN))
        assertEquals(2, stats.boundaryAlignedCount(results))
        assertEquals(0.0, stats.safeRatio(0, 0), 1e-9)
        assertEquals(0.5, stats.safeRatio(2, 4), 1e-9)
    }
}
