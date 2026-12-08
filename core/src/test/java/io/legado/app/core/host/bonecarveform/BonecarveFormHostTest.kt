package io.legado.app.core.host.bonecarveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 坯料形制 Host 单测。
 * 覆盖：正常算路、边界（0/1/极大/NaN）、非法入参、幂等、空态、成器率区间归属。
 */
class BonecarveFormHostTest {

    private val host = BonecarveFormHost()
    private val stats = BonecarveFormStats()

    @Test
    fun `正常形制校验通过`() {
        val r = host.evaluateRaw(60.0, 40.0, 5.0)
        assertTrue(r.isValid)
        assertEquals(BonecarveFormCode.OK, r.status)
    }

    @Test
    fun `刻面面积等于双正面加侧沿`() {
        // 10×5×2：双正面 2*10*5=100，侧沿 2*(10+5)*2=60，合计 160
        val r = host.evaluateRaw(10.0, 5.0, 2.0)
        assertEquals(160.0, r.faceArea, 1e-9)
    }

    @Test
    fun `可去料量等于外体积减内芯`() {
        // 外体积 100；内芯长 6、宽 1、厚 2，体积 12；去料 88
        val r = host.evaluateRaw(10.0, 5.0, 2.0)
        assertEquals(88.0, r.removableVolume, 1e-9)
    }

    @Test
    fun `成器率落在零到一区间`() {
        val r = host.evaluateRaw(10.0, 5.0, 2.0)
        assertTrue(r.yieldRate in 0.0..1.0)
        assertEquals(0.12, r.yieldRate, 1e-9)
    }

    @Test
    fun `坯长为零判坯长非法`() {
        val r = host.evaluateRaw(0.0, 40.0, 5.0)
        assertFalse(r.isValid)
        assertEquals(BonecarveFormCode.INVALID_LENGTH, r.status)
    }

    @Test
    fun `壁厚为零判壁厚非法`() {
        val r = host.evaluateRaw(60.0, 40.0, 0.0)
        assertEquals(BonecarveFormCode.INVALID_WALL, r.status)
    }

    @Test
    fun `坯长 NaN 判非有限值`() {
        val r = host.evaluateRaw(Double.NaN, 40.0, 5.0)
        assertEquals(BonecarveFormCode.NOT_FINITE, r.status)
    }

    @Test
    fun `坯宽无穷大判非有限值`() {
        val r = host.evaluateRaw(60.0, Double.POSITIVE_INFINITY, 5.0)
        assertEquals(BonecarveFormCode.NOT_FINITE, r.status)
    }

    @Test
    fun `超上限判越限`() {
        val r = host.evaluateRaw(2000.0, 40.0, 5.0)
        assertEquals(BonecarveFormCode.OVER_LIMIT, r.status)
    }

    @Test
    fun `负坯宽判坯宽非法`() {
        val r = host.evaluateRaw(60.0, -3.0, 5.0)
        assertEquals(BonecarveFormCode.INVALID_WIDTH, r.status)
    }

    @Test
    fun `同输入两次结果一致幂等`() {
        val first = host.evaluateRaw(60.0, 40.0, 5.0)
        val second = host.evaluateRaw(60.0, 40.0, 5.0)
        assertEquals(first, second)
    }

    @Test
    fun `空批次汇总不抛异常且计数为零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.avgYield, 1e-9)
    }

    @Test
    fun `壁厚大于料宽去料量非负且不抛`() {
        // 壁厚 20 大于料宽 5，内芯截断为零，去料量等于外体积
        val r = host.evaluateRaw(10.0, 5.0, 20.0)
        assertTrue(r.removableVolume >= 0.0)
        assertEquals(1000.0, r.removableVolume, 1e-9)
    }

    @Test
    fun `无效结果派生量全部回零`() {
        val r = host.evaluateRaw(-1.0, 40.0, 5.0)
        assertEquals(0.0, r.faceArea, 1e-9)
        assertEquals(0.0, r.removableVolume, 1e-9)
        assertEquals(0.0, r.yieldRate, 1e-9)
    }

    @Test
    fun `批量计算保持输入次序`() {
        val inputs = listOf(
            BonecarveFormInput(60.0, 40.0, 5.0),
            BonecarveFormInput(0.0, 40.0, 5.0),
            BonecarveFormInput(30.0, 20.0, 3.0)
        )
        val results = host.evaluateBatch(inputs)
        assertEquals(3, results.size)
        assertTrue(results[0].isValid)
        assertFalse(results[1].isValid)
        assertTrue(results[2].isValid)
    }

    @Test
    fun `成器率规范化不越出区间`() {
        val r = host.evaluateRaw(10.0, 5.0, 2.0)
        assertTrue(r.yieldRateClamped in 0.0..1.0)
    }

    @Test
    fun `边界尺寸一毫米可通过校验`() {
        val r = host.evaluateRaw(1.0, 1.0, 1.0)
        assertTrue(r.isValid)
    }

    @Test
    fun `面积拆解与侧沿占比`() {
        val (r, bd) = host.evaluateWithBreakdown(BonecarveFormInput(10.0, 5.0, 2.0))
        assertTrue(r.isValid)
        assertEquals(100.0, bd.frontBackArea, 1e-9)
        assertEquals(60.0, bd.edgeRimArea, 1e-9)
        assertEquals(160.0, bd.totalArea, 1e-9)
        assertEquals(0.375, bd.edgeShare, 1e-9)
        assertTrue(host.describe(r).contains("刻面"))
    }

    @Test
    fun `壁厚配比区间自查与合法判定`() {
        assertEquals(0.4, host.wallRatio(BonecarveFormInput(10.0, 5.0, 2.0)), 1e-9)
        assertEquals(0.0, host.wallRatio(BonecarveFormInput(10.0, 0.0, 2.0)), 1e-9)
        assertTrue(host.isWithinBounds(60.0))
        assertFalse(host.isWithinBounds(2000.0))
        assertFalse(host.isWithinBounds(Double.NaN))
        val r = host.evaluateRaw(10.0, 5.0, 2.0)
        assertTrue(host.sanityRemovable(r.removableVolume, 100.0))
        assertFalse(host.sanityRemovable(-1.0, 100.0))
    }

    @Test
    fun `批量有效件比较与去料率`() {
        val a = host.evaluateRaw(10.0, 5.0, 2.0)
        val b = host.evaluateRaw(30.0, 20.0, 3.0)
        assertEquals(-1, host.compareYield(a, b))
        assertEquals(1, host.compareYield(b, a))
        assertEquals(0, host.compareYield(a, a))
        assertEquals(0.88, a.wasteRate, 1e-9)
        assertTrue(host.validResults(listOf(a, host.evaluateRaw(-1.0, 40.0, 5.0))).size == 1)
    }

    @Test
    fun `双有效汇总极值配比与分桶`() {
        val inputs = listOf(
            BonecarveFormInput(10.0, 5.0, 2.0),
            BonecarveFormInput(30.0, 20.0, 3.0),
            BonecarveFormInput(0.0, 40.0, 5.0)
        )
        val results = host.evaluateBatch(inputs)
        val summary = stats.summarizeWithInputs(results, inputs)
        assertEquals(3, summary.total)
        assertEquals(2, summary.validCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(1660.0, summary.totalArea, 1e-9)
        assertEquals(880.0, summary.totalRemovable, 1e-9)
        assertEquals(0.34, summary.avgYield, 1e-9)
        assertEquals(0.12, summary.minYield, 1e-9)
        assertEquals(0.56, summary.maxYield, 1e-9)
        assertEquals(0.275, summary.avgWallRatio, 1e-9)
        val buckets = stats.yieldBuckets(results)
        assertEquals(1, buckets["低"])
        assertEquals(1, buckets["中"])
        assertEquals(0, buckets["高"])
        assertEquals(1, stats.bestYieldIndex(results))
        assertEquals(0, stats.worstYieldIndex(results))
        assertEquals(2.0 / 3.0, stats.validRatio(results), 1e-9)
        assertEquals(0.66, stats.avgWasteRate(results), 1e-9)
        // totalRemovableVolume 与 summary.totalRemovable 同口径，两批合计 880.0（Host:93-96）。
        assertEquals(880.0, stats.totalRemovableVolume(results), 1e-9)
    }

    @Test
    fun `错误码分组面积桶与空批归零`() {
        val results = host.evaluateBatch(
            listOf(BonecarveFormInput(10.0, 5.0, 2.0), BonecarveFormInput(0.0, 40.0, 5.0))
        )
        val byStatus = stats.countByStatus(results)
        assertEquals(1, byStatus[BonecarveFormCode.OK])
        assertEquals(1, byStatus[BonecarveFormCode.INVALID_LENGTH])
        val area = stats.areaBuckets(results)
        assertEquals(1, area["small"])
        assertEquals(0, area["mid"])
        assertEquals(0, area["large"])
        val empty = stats.summarize(emptyList())
        assertEquals(0, empty.validCount)
        assertEquals(-1, stats.bestYieldIndex(emptyList()))
        assertEquals(-1, stats.worstYieldIndex(emptyList()))
        assertEquals(0.0, stats.validRatio(emptyList()), 1e-9)
    }
}
