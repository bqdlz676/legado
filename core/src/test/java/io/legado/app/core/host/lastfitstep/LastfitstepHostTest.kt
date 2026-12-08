package io.legado.app.core.host.lastfitstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纳底分阶 Host 测试：覆盖五阶链条、四档边界归属、非法入参、幂等与批次统计。
 * 为什么边界用例逐个断言：3/5/7 归低档是写死口径，任一漂移都必须被测试抓住。
 */
class LastfitstepHostTest {

    private val host = LastfitstepHost()
    private val stats = LastfitstepStats()

    /** 工序链五阶齐全且按 1–5 排序。 */
    @Test
    fun `工序链五阶顺序固定`() {
        val chain = host.stageChain()
        assertEquals(5, chain.size)
        assertEquals(listOf(1, 2, 3, 4, 5), chain.map { it.order })
    }

    /** 一层薄底：落薄底档、纳鞋底阶。 */
    @Test
    fun `一层落薄底档`() {
        val r = host.judge(1.0)
        assertTrue(r.ok)
        assertEquals(LastfitstepGrade.THIN, r.grade)
        assertEquals(LastfitstepStage.STITCH_SOLE, r.stage)
    }

    /** 边界 3 归薄底档（低档），不跨入中薄。 */
    @Test
    fun `边界三层归薄底低档`() {
        val r = host.judge(3.0)
        assertEquals(LastfitstepGrade.THIN, r.grade)
        assertTrue(host.isBoundary(3))
    }

    /** 四层进入中薄档。 */
    @Test
    fun `四层落中薄档`() {
        assertEquals(LastfitstepGrade.MEDIUM_THIN, host.judge(4.0).grade)
    }

    /** 边界 5 归中薄档（低档），不跨入厚底。 */
    @Test
    fun `边界五层归中薄低档`() {
        val r = host.judge(5.0)
        assertEquals(LastfitstepGrade.MEDIUM_THIN, r.grade)
    }

    /** 六层进入厚底档。 */
    @Test
    fun `六层落厚底档`() {
        assertEquals(LastfitstepGrade.THICK, host.judge(6.0).grade)
    }

    /** 边界 7 归厚底档（低档），不跨入特厚。 */
    @Test
    fun `边界七层归厚底低档`() {
        val r = host.judge(7.0)
        assertEquals(LastfitstepGrade.THICK, r.grade)
    }

    /** 八层进入特厚档。 */
    @Test
    fun `八层落特厚档`() {
        assertEquals(LastfitstepGrade.EXTRA_THICK, host.judge(8.0).grade)
    }

    /** 特厚档落楦型定形阶。 */
    @Test
    fun `特厚档落定型阶`() {
        val r = host.judge(20.0)
        assertEquals(LastfitstepStage.LAST_SHAPE, r.stage)
    }

    /** 零层数：小于下限拒收。 */
    @Test
    fun `零层数拒收`() {
        val r = host.judge(0.0)
        assertFalse(r.ok)
        assertEquals(LastfitstepError.ERR_NEG, r.errorCode)
    }

    /** 负层数：同样按下限拒收。 */
    @Test
    fun `负层数拒收`() {
        val r = host.judge(-5.0)
        assertEquals(LastfitstepError.ERR_NEG, r.errorCode)
    }

    /** NaN 层数：有限性检查拦截。 */
    @Test
    fun `NaN 层数拒收`() {
        val r = host.judge(Double.NaN)
        assertEquals(LastfitstepError.ERR_NAN, r.errorCode)
    }

    /** 超上限层数：30 超过 20。 */
    @Test
    fun `超上限层数拒收`() {
        val r = host.judge(30.0)
        assertEquals(LastfitstepError.ERR_OVER, r.errorCode)
    }

    /** 幂等：同一层数两次判定一致，Host 无隐藏状态。 */
    @Test
    fun `重复判定结果一致`() {
        assertEquals(host.judge(6.0), host.judge(6.0))
    }

    /** 下一阶：打袼褙之后是裁鞋面。 */
    @Test
    fun `下一阶工序推进`() {
        assertEquals(LastfitstepStage.CUT_UPPER, host.nextStage(LastfitstepStage.PREP_BOARD))
    }

    /** 末阶之后返回 null，不回环。 */
    @Test
    fun `末阶之后无后续工序`() {
        assertNull(host.nextStage(LastfitstepStage.LAST_SHAPE))
    }

    /** 批次统计：档位分布与边界命中数。 */
    @Test
    fun `批次档位分布统计`() {
        val results = listOf(host.judge(3.0), host.judge(5.0), host.judge(8.0), host.judge(0.0))
        val summary = stats.summarize(results)
        assertEquals(4, summary.total)
        assertEquals(3, summary.okCount)
        assertEquals(2, summary.boundaryCount)
        assertEquals(1, summary.gradeDistribution[LastfitstepGrade.EXTRA_THICK.code])
    }

    /** 进度：定型阶走完五阶，进度为 1。 */
    @Test
    fun `定型阶进度满分`() {
        assertEquals(1.0, stats.progressOf(LastfitstepStage.LAST_SHAPE), 1e-9)
    }

    /** 空批次统计：零值兜底，不抛异常。 */
    @Test
    fun `空批次汇总兜底`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, stats.thickRatio(summary), 1e-9)
    }

    /** 厚底及以上档占比按 G3/G4 折算。 */
    @Test
    fun `厚底占比为厚底特厚比合法件`() {
        val results = listOf(host.judge(3.0), host.judge(5.0), host.judge(8.0), host.judge(0.0))
        val summary = stats.summarize(results)
        assertEquals(1.0 / 3.0, stats.thickRatio(summary), 1e-9)
    }

    /** 批次总工时按合法件档位工时求和。 */
    @Test
    fun `批次总工时为各档工时之和`() {
        val results = listOf(host.judge(3.0), host.judge(5.0), host.judge(8.0))
        assertEquals(8.0, stats.totalWorkload(results), 1e-9)
    }

    /** 最忙阶段取积压条数最多的阶段码。 */
    @Test
    fun `最忙阶段为排队最多工序`() {
        val results = listOf(host.judge(3.0), host.judge(5.0), host.judge(8.0))
        assertEquals(LastfitstepStage.STITCH_SOLE.code, stats.busiestStage(results))
    }

    /** 预估工时合法件取档位工时，非法件回零。 */
    @Test
    fun `预估工时随档位工时非法回零`() {
        assertEquals(4.5, host.estimateLeadTime(8.0), 1e-9)
        assertEquals(0.0, host.estimateLeadTime(0.0), 1e-9)
    }

    /** 空批次平均工时回零。 */
    @Test
    fun `空批平均工时回零`() {
        assertEquals(0.0, stats.averageWorkload(emptyList()), 1e-9)
    }

    /** 档码反查未知码返回 null。 */
    @Test
    fun `档码反查未知码为空`() {
        assertEquals(LastfitstepGrade.THIN, host.gradeByCode("G1"))
        assertNull(host.gradeByCode("G99"))
    }

    /** 工序段截取到落阶档：薄底三阶、特厚五阶。 */
    @Test
    fun `chain length up to anchor stage`() {
        assertEquals(3, host.stagesUpTo(LastfitstepGrade.THIN).size)
        assertEquals(5, host.stagesUpTo(LastfitstepGrade.EXTRA_THICK).size)
    }

    /** 相邻档：薄底厚一档为中薄，特厚薄一档为厚底。 */
    @Test
    fun `thinner and thicker neighbors`() {
        assertEquals(LastfitstepGrade.MEDIUM_THIN, host.thickerNeighbor(LastfitstepGrade.THIN))
        assertEquals(LastfitstepGrade.THICK, host.thinnerNeighbor(LastfitstepGrade.EXTRA_THICK))
    }

    /** 档位区间文案。 */
    @Test
    fun `grade range text`() {
        assertEquals("1–3 层", host.gradeRangeText(LastfitstepGrade.THIN))
    }

    /** 平均工序段长：单条薄底走三阶。 */
    @Test
    fun `average chain length for thin grade`() {
        val results = listOf(host.judge(3.0))
        assertEquals(3.0, stats.averageChainLength(results), 1e-9)
    }

    /** 阶段工时占比：纳鞋底档工时合计除总工时。 */
    @Test
    fun `stage workload share`() {
        val share = host.stageWorkloadShare(LastfitstepStage.STITCH_SOLE, 11.0)
        assertEquals(3.5 / 11.0, share, 1e-9)
    }
}
