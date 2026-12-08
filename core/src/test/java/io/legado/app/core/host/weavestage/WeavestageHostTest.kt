package io.legado.app.core.host.weavestage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编织分阶测试：五阶落档、四个边界值归属（归高阶）、边界标记、非法入参、
 * 幂等、空态、分布统计。边界归属结论与 Model 注释互为验收依据。
 */
class WeavestageHostTest {

    private val host = WeavestageHost()

    // 细篾 0.5mm：破篾档
    @Test
    fun `细篾落入破篾`() {
        val r = host.classify(WeaveStageInput(0.5))
        assertEquals(WeaveStage.SPLIT.code, r.stageCode)
        assertFalse(r.boundaryHit)
    }

    // 1.5mm：起底档
    @Test
    fun `中细篾落入起底`() {
        val r = host.classify(WeaveStageInput(1.5))
        assertEquals(WeaveStage.BASE.code, r.stageCode)
    }

    // 2.75mm：编身档
    @Test
    fun `中等篾宽落入编身`() {
        val r = host.classify(WeaveStageInput(2.75))
        assertEquals(WeaveStage.BODY.code, r.stageCode)
    }

    // 4.0mm：收口档
    @Test
    fun `加粗篾落入收口`() {
        val r = host.classify(WeaveStageInput(4.0))
        assertEquals(WeaveStage.RIM.code, r.stageCode)
    }

    // 6.0mm：上提梁档
    @Test
    fun `宽篾落入提梁`() {
        val r = host.classify(WeaveStageInput(6.0))
        assertEquals(WeaveStage.HANDLE.code, r.stageCode)
    }

    // 边界 1.0：按归高阶规则落入起底，且标记边界命中
    @Test
    fun `边界一点零归高阶起底`() {
        val r = host.classify(WeaveStageInput(StageBoundaries.B1))
        assertEquals(WeaveStage.BASE.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    // 边界 2.0：归高阶编身
    @Test
    fun `边界二点零归高阶编身`() {
        val r = host.classify(WeaveStageInput(StageBoundaries.B2))
        assertEquals(WeaveStage.BODY.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    // 边界 3.5：归高阶收口
    @Test
    fun `边界三点五归高阶收口`() {
        val r = host.classify(WeaveStageInput(StageBoundaries.B3))
        assertEquals(WeaveStage.RIM.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    // 边界 5.0：归高阶提梁
    @Test
    fun `边界五点零归高阶提梁`() {
        val r = host.classify(WeaveStageInput(StageBoundaries.B4))
        assertEquals(WeaveStage.HANDLE.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    // 区间内侧：0.999 仍破篾，5.001 仍提梁，核验左闭右开不越界
    @Test
    fun `区间内侧不越档`() {
        val low = host.classify(WeaveStageInput(0.999))
        val high = host.classify(WeaveStageInput(5.001))
        assertEquals(WeaveStage.SPLIT.code, low.stageCode)
        assertEquals(WeaveStage.HANDLE.code, high.stageCode)
    }

    // NaN 篾宽：数值域拦截，stageCode 置 -1
    @Test
    fun `NaN 篾宽判非有限值`() {
        val r = host.classify(WeaveStageInput(Double.NaN))
        assertEquals(StageErrorCode.ERR_NAN, r.errorCode)
        assertEquals(-1, r.stageCode)
    }

    // 负篾宽：非正数拦截
    @Test
    fun `负篾宽判非正数`() {
        val r = host.classify(WeaveStageInput(-2.0))
        assertEquals(StageErrorCode.ERR_NON_POSITIVE, r.errorCode)
    }

    // 零篾宽：与负值同码，禁止落档
    @Test
    fun `零篾宽判非正数`() {
        val r = host.classify(WeaveStageInput(0.0))
        assertEquals(StageErrorCode.ERR_NON_POSITIVE, r.errorCode)
    }

    // 无穷大篾宽：非有限值拦截
    @Test
    fun `无穷大篾宽判非有限值`() {
        val r = host.classify(WeaveStageInput(Double.POSITIVE_INFINITY))
        assertEquals(StageErrorCode.ERR_NAN, r.errorCode)
    }

    // 批量落阶：输入顺序原样保留
    @Test
    fun `批量落阶保留顺序`() {
        val inputs = listOf(
            WeaveStageInput(0.4),
            WeaveStageInput(1.6),
            WeaveStageInput(2.6),
            WeaveStageInput(4.2),
            WeaveStageInput(7.0)
        )
        val outs = host.classifyAll(inputs)
        assertEquals(5, outs.size)
        assertEquals(WeaveStage.SPLIT.code, outs[0].stageCode)
        assertEquals(WeaveStage.BASE.code, outs[1].stageCode)
        assertEquals(WeaveStage.BODY.code, outs[2].stageCode)
        assertEquals(WeaveStage.RIM.code, outs[3].stageCode)
        assertEquals(WeaveStage.HANDLE.code, outs[4].stageCode)
    }

    // 幂等：同一样本两次判定等值
    @Test
    fun `同一样本两次判定等值`() {
        val input = WeaveStageInput(3.2)
        val (first, second) = host.classifyTwice(input)
        assertEquals(first, second)
    }

    // 空批次统计：零值对象
    @Test
    fun `空批次统计为零值`() {
        val stats = host.summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertTrue(stats.stageCount.isEmpty())
        assertTrue(stats.stageRatio.isEmpty())
    }

    // 各阶计数与占比：占比分母为有效条数
    @Test
    fun `统计各阶计数与占比`() {
        val outs = host.classifyAll(
            listOf(
                WeaveStageInput(0.5),
                WeaveStageInput(1.5),
                WeaveStageInput(1.5),
                WeaveStageInput(4.0)
            )
        )
        val stats = host.summarize(outs)
        assertEquals(4, stats.validCount)
        assertEquals(1, stats.stageCount[WeaveStage.SPLIT.code])
        assertEquals(2, stats.stageCount[WeaveStage.BASE.code])
        assertEquals(0.5, stats.stageRatio[WeaveStage.BASE.code] ?: -1.0, 1.0e-9)
    }

    // 边界命中计数：只数有效样本里的分界值
    @Test
    fun `统计边界命中数`() {
        val outs = host.classifyAll(
            listOf(
                WeaveStageInput(StageBoundaries.B1),
                WeaveStageInput(1.5),
                WeaveStageInput(StageBoundaries.B4)
            )
        )
        val stats = host.summarize(outs)
        assertEquals(2, stats.boundaryHitCount)
    }

    // 非法分码：NaN 与非正数分别落表
    @Test
    fun `统计非法分码`() {
        val outs = host.classifyAll(
            listOf(
                WeaveStageInput(Double.NaN),
                WeaveStageInput(-1.0),
                WeaveStageInput(2.0)
            )
        )
        val stats = host.summarize(outs)
        assertEquals(2, stats.invalidCount)
        assertEquals(1, stats.invalidBreakdown[StageErrorCode.ERR_NAN])
        assertEquals(1, stats.invalidBreakdown[StageErrorCode.ERR_NON_POSITIVE])
    }

    @Test
    fun `相邻跃迁跨度一且方向升阶`() {
        val report = host.transition(WeaveStage.BASE, WeaveStage.BODY)
        assertEquals(1, report.span)
        assertTrue(report.adjacent)
        assertEquals("升阶", report.direction)
    }

    @Test
    fun `跨两阶跃迁非相邻`() {
        val report = host.transition(WeaveStage.SPLIT, WeaveStage.RIM)
        // span=|code 差|（Model:172）：SPLIT(0)→RIM(3) 差 3；adjacent=span==1（175），3 非相邻。
        assertEquals(3, report.span)
        assertFalse(report.adjacent)
    }

    @Test
    fun `同位跃迁跨度零不相邻`() {
        val report = host.transition(WeaveStage.BODY, WeaveStage.BODY)
        assertEquals(0, report.span)
        assertFalse(report.adjacent)
        assertEquals("同位", report.direction)
    }

    @Test
    fun `相邻不同阶记一次跳档且跨度均值为一`() {
        val outs = host.classifyAll(listOf(WeaveStageInput(0.5), WeaveStageInput(1.5)))
        val stats = host.summarize(outs)
        assertEquals(1, stats.consecutiveJumps)
        assertEquals(1.0, stats.averageSpan, 1.0e-9)
    }

    @Test
    fun `工序名清单按出现顺序保留`() {
        val outs = host.classifyAll(listOf(WeaveStageInput(0.5), WeaveStageInput(4.0)))
        val stats = host.summarize(outs)
        assertEquals(listOf(WeaveStage.SPLIT.label, WeaveStage.RIM.label), stats.orderedLabels)
    }
}
