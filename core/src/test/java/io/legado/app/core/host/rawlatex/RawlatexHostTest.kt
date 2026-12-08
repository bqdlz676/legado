package io.legado.app.core.host.rawlatex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 髹涂分阶单元测试（JUnit4）。
 * 覆盖：五阶区间、四个边界值归高阶、正常 / 边界 / 非法入参、幂等、空态、批量分布。
 */
class RawlatexHostTest {

    @Test
    fun `零厚度落入打底阶`() {
        val out = RawlatexHost.classify(0.0)
        assertTrue(out.usable)
        assertEquals(RawlatexStage.BASE, out.stage)
    }

    @Test
    fun `区间下界以下仍属打底`() {
        val out = RawlatexHost.classify(19.9)
        assertEquals(RawlatexStage.BASE, out.stage)
    }

    @Test
    fun `边界 20 归高阶中涂`() {
        val out = RawlatexHost.classify(20.0)
        assertEquals(RawlatexStage.MID, out.stage)
    }

    @Test
    fun `中涂区间内取值`() {
        val out = RawlatexHost.classify(59.9)
        assertEquals(RawlatexStage.MID, out.stage)
    }

    @Test
    fun `边界 60 归高阶面漆`() {
        val out = RawlatexHost.classify(60.0)
        assertEquals(RawlatexStage.TOP, out.stage)
    }

    @Test
    fun `面漆区间内取值`() {
        val out = RawlatexHost.classify(119.9)
        assertEquals(RawlatexStage.TOP, out.stage)
    }

    @Test
    fun `边界 120 归高阶推光`() {
        val out = RawlatexHost.classify(120.0)
        assertEquals(RawlatexStage.POLISH, out.stage)
    }

    @Test
    fun `推光区间内取值`() {
        val out = RawlatexHost.classify(179.9)
        assertEquals(RawlatexStage.POLISH, out.stage)
    }

    @Test
    fun `边界 180 归高阶描金`() {
        val out = RawlatexHost.classify(180.0)
        assertEquals(RawlatexStage.GOLD, out.stage)
    }

    @Test
    fun `厚膜开口区间归描金`() {
        val out = RawlatexHost.classify(500.0)
        assertEquals(RawlatexStage.GOLD, out.stage)
    }

    @Test
    fun `NaN 厚度判 NAN_INPUT 且不抛异常`() {
        val out = RawlatexHost.classify(Double.NaN)
        assertEquals(RawlatexStatus.NAN_INPUT, out.status)
        assertFalse(out.usable)
        assertEquals(RawlatexStage.UNKNOWN, out.stage)
    }

    @Test
    fun `负厚度判 NEGATIVE`() {
        val out = RawlatexHost.classify(-3.0)
        assertEquals(RawlatexStatus.NEGATIVE, out.status)
    }

    @Test
    fun `超上限厚度判 OVERSIZED`() {
        val out = RawlatexHost.classify(20000.0)
        assertEquals(RawlatexStatus.OVERSIZED, out.status)
    }

    @Test
    fun `无穷大厚度判 NAN_INPUT 口径`() {
        val out = RawlatexHost.classify(Double.POSITIVE_INFINITY)
        assertEquals(RawlatexStatus.NAN_INPUT, out.status)
    }

    @Test
    fun `同一厚度两次落阶幂等`() {
        val first = RawlatexHost.classify(88.0)
        val second = RawlatexHost.classify(88.0)
        assertEquals(first, second)
    }

    @Test
    fun `四个边界值全部归高阶`() {
        assertEquals(RawlatexStage.MID, RawlatexHost.classify(20.0).stage)
        assertEquals(RawlatexStage.TOP, RawlatexHost.classify(60.0).stage)
        assertEquals(RawlatexStage.POLISH, RawlatexHost.classify(120.0).stage)
        assertEquals(RawlatexStage.GOLD, RawlatexHost.classify(180.0).stage)
    }

    @Test
    fun `空批统计回落兜底`() {
        val stats = emptyList<RawlatexOutput>().summarizeRawlatex()
        assertEquals(0, stats.usableCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0.0, stats.usableRatio, 0.0)
        assertEquals(RawlatexStage.UNKNOWN, stats.dominantStage)
    }

    @Test
    fun `批量统计分布与坏条目计数`() {
        val list = listOf(
            RawlatexHost.classify(10.0),
            RawlatexHost.classify(30.0),
            RawlatexHost.classify(30.0),
            RawlatexHost.classify(Double.NaN)
        )
        val stats = list.summarizeRawlatex()
        assertEquals(3, stats.usableCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(RawlatexStage.MID, stats.dominantStage)
        assertEquals(0.75, stats.usableRatio, 0.001)
    }

    @Test
    fun `贴边件计入近边界计数`() {
        val list = listOf(RawlatexHost.classify(20.5), RawlatexHost.classify(80.0))
        val stats = list.summarizeRawlatex()
        assertTrue(stats.nearBoundaryCount >= 1)
    }

    @Test
    fun `各阶建议遍数非负且与阶位绑定`() {
        RawlatexStage.values().filter { it.isRealStage }.forEach { stage ->
            assertTrue(stage.recommendedPasses >= 0)
            assertEquals(stage.recommendedPasses, RawlatexHost.recommendedPassesOf(stage))
        }
    }

    @Test
    fun `meta stage neighbors compare`() {
        val base = RawlatexHost.metaOf(RawlatexStage.BASE)
        assertEquals(0, base.orderIndex)
        assertTrue(base.isFirst)
        assertFalse(base.isLast)
        val gold = RawlatexHost.metaOf(RawlatexStage.GOLD)
        assertEquals(240.0, gold.midUm, 1e-9)
        assertTrue(gold.isLast)

        assertEquals(RawlatexStage.TOP, RawlatexHost.nextStage(RawlatexStage.MID))
        assertEquals(RawlatexStage.GOLD, RawlatexHost.nextStage(RawlatexStage.GOLD))
        assertEquals(RawlatexStage.MID, RawlatexHost.previousStage(RawlatexStage.TOP))
        assertTrue(RawlatexHost.compare(RawlatexStage.BASE, RawlatexStage.GOLD) < 0)
        assertEquals(0.0, RawlatexHost.progressOf(RawlatexStage.BASE), 1e-9)
        assertEquals(1.0, RawlatexHost.progressOf(RawlatexStage.GOLD), 1e-9)
        assertTrue(RawlatexHost.isNearBoundary(20.0))
        assertFalse(RawlatexHost.isNearBoundary(80.0))
    }

    @Test
    fun `group count helpers`() {
        val list = listOf(
            RawlatexHost.classify(10.0),
            RawlatexHost.classify(30.0),
            RawlatexHost.classify(30.0)
        )
        assertEquals(2, RawlatexHost.countStage(list, RawlatexStage.MID))
        assertEquals(8, RawlatexHost.totalPasses(list))
        assertEquals(2, RawlatexHost.groupByStage(list).size)
        assertTrue(RawlatexHost.isValidThickness(50.0))
        assertFalse(RawlatexHost.isValidThickness(Double.NaN))
        assertEquals(5, RawlatexHost.stageCount())
        assertEquals(5, RawlatexHost.stageLabels().size)
        assertTrue(RawlatexHost.describe(RawlatexStage.MID).contains("中涂"))
    }
}
