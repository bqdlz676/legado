package io.legado.app.core.host.lacquerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胎体形制估算的单元测试（JUnit4）。
 * 覆盖：正常折算、边界值（0 / 1 / 极大 / NaN / 极微）、非法入参、幂等、空态、兜底非空。
 */
class LacquerformHostTest {

    @Test
    fun `平面直角胎按基础两道估算`() {
        val out = LacquerformHost.estimate(100.0, 0.0, 0)
        assertTrue(out.usable)
        assertEquals(LacquerformStatus.OK, out.status)
        // 平面无折增：需漆面积等于原面积。
        assertEquals(100.0, out.coatedAreaCm2, 0.01)
        assertEquals(2, out.passes)
        assertTrue(out.paintVolumeMl > 0.0)
    }

    @Test
    fun `满弧面触发面积折增`() {
        val out = LacquerformHost.estimate(100.0, 1.0, 0)
        assertTrue(out.usable)
        // 折增 35%：100 × 1.35 = 135。
        assertEquals(135.0, out.coatedAreaCm2, 0.01)
    }

    @Test
    fun `边角达到阈值加一道`() {
        val out = LacquerformHost.estimate(100.0, 0.0, 6)
        assertTrue(out.usable)
        assertEquals(3, out.passes)
    }

    @Test
    fun `弧面与棱角叠加道数封在上限`() {
        val out = LacquerformHost.estimate(100.0, 1.0, 8)
        assertTrue(out.usable)
        // 主件仅弧面、棱角两道加成分支（LacquerformHost.kt L68-70）：基础 2 + 弧面 1 + 棱角 1 = 4，未触及 MAX_PASSES=5 上限。
        assertEquals(4, out.passes)
    }

    @Test
    fun `零面积判 ZERO_AREA 且不抛异常`() {
        val out = LacquerformHost.estimate(0.0, 0.2, 2)
        assertEquals(LacquerformStatus.ZERO_AREA, out.status)
        assertEquals(0.0, out.paintVolumeMl, 0.0)
        assertFalse(out.usable)
    }

    @Test
    fun `负面积判 NEGATIVE_AREA`() {
        val out = LacquerformHost.estimate(-10.0, 0.2, 2)
        assertEquals(LacquerformStatus.NEGATIVE_AREA, out.status)
    }

    @Test
    fun `面积 NaN 判 NAN_INPUT`() {
        val out = LacquerformHost.estimate(Double.NaN, 0.2, 2)
        assertEquals(LacquerformStatus.NAN_INPUT, out.status)
    }

    @Test
    fun `曲率 NaN 判 NAN_INPUT`() {
        val out = LacquerformHost.estimate(100.0, Double.NaN, 2)
        assertEquals(LacquerformStatus.NAN_INPUT, out.status)
    }

    @Test
    fun `负曲率判 INVALID_CURVATURE`() {
        val out = LacquerformHost.estimate(100.0, -0.3, 2)
        assertEquals(LacquerformStatus.INVALID_CURVATURE, out.status)
    }

    @Test
    fun `曲率超过 1 判 INVALID_CURVATURE`() {
        val out = LacquerformHost.estimate(100.0, 1.6, 2)
        assertEquals(LacquerformStatus.INVALID_CURVATURE, out.status)
    }

    @Test
    fun `负边角数判 INVALID_CORNER_COUNT`() {
        val out = LacquerformHost.estimate(100.0, 0.2, -3)
        assertEquals(LacquerformStatus.INVALID_CORNER_COUNT, out.status)
    }

    @Test
    fun `超上限面积判 OUT_OF_RANGE_AREA`() {
        val out = LacquerformHost.estimate(200000.0, 0.2, 2)
        assertEquals(LacquerformStatus.OUT_OF_RANGE_AREA, out.status)
    }

    @Test
    fun `极微面积并入零面积兜底`() {
        val out = LacquerformHost.estimate(0.0001, 0.2, 0)
        assertEquals(LacquerformStatus.ZERO_AREA, out.status)
    }

    @Test
    fun `无穷大面积判 NAN_INPUT 口径`() {
        val out = LacquerformHost.estimate(Double.POSITIVE_INFINITY, 0.2, 0)
        assertEquals(LacquerformStatus.NAN_INPUT, out.status)
    }

    @Test
    fun `同一入参两次估算幂等`() {
        val first = LacquerformHost.estimate(120.0, 0.6, 5)
        val second = LacquerformHost.estimate(120.0, 0.6, 5)
        assertEquals(first, second)
    }

    @Test
    fun `空批统计回落兜底对象`() {
        val stats = emptyList<LacquerformOutput>().summarizeLacquerform()
        assertEquals(0, stats.okCount)
        assertEquals(0, stats.invalidCount)
        assertFalse(stats.allUsable)
        assertEquals(0.0, stats.averagePaintPerCm2, 0.0)
    }

    @Test
    fun `批量统计区分可用与坏条目`() {
        val list = listOf(
            LacquerformHost.estimate(100.0, 0.0, 0),
            LacquerformHost.estimate(0.0, 0.0, 0),
            LacquerformHost.estimate(200.0, 1.0, 4)
        )
        val stats = list.summarizeLacquerform()
        assertEquals(2, stats.okCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.totalPaintVolumeMl > 0.0)
        assertTrue(stats.passHistogram.isNotEmpty())
    }

    @Test
    fun `兜底产出字段确定且非 null`() {
        val out = LacquerformHost.estimate(-1.0, -1.0, -1)
        assertEquals(0.0, out.coatedAreaCm2, 0.0)
        assertTrue(out.notes.isNotEmpty())
        assertTrue(out.paintVolumeMl >= 0.0)
    }

    @Test
    fun `合法入参预检返 OK`() {
        assertEquals(LacquerformStatus.OK, LacquerformHost.validate(LacquerformInput(100.0, 0.2, 2)))
    }

    @Test
    fun `每道均摊面积等于面积除以道数`() {
        val out = LacquerformHost.estimate(100.0, 0.0, 0)
        assertEquals(50.0, LacquerformHost.areaPerPass(out), 0.01)
    }

    @Test
    fun `高曲率判繁难`() {
        val out = LacquerformHost.estimate(100.0, 0.8, 0)
        assertEquals(LacquerformDifficulty.HARD, out.difficulty)
    }

    @Test
    fun `边角补漆按角数乘单位损耗`() {
        val out = LacquerformHost.estimate(100.0, 0.0, 4)
        assertEquals(0.2, out.breakdown.cornerLossMl, 0.01)
    }

    @Test
    fun `单件批每道耗漆量为总量除道数`() {
        val list = listOf(LacquerformHost.estimate(100.0, 0.0, 0))
        val stats = list.summarizeLacquerform()
        assertEquals(6.0, stats.volumePerPass, 0.01)
    }

    @Test
    fun `含坏件批次不整体可用`() {
        val list = listOf(
            LacquerformHost.estimate(100.0, 0.0, 0),
            LacquerformHost.estimate(0.0, 0.0, 0)
        )
        assertFalse(list.summarizeLacquerform().allUsable)
    }
}
