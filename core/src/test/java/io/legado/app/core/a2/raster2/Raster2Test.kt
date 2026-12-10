package io.legado.app.core.a2.raster2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * raster2 三件（Raster2 / Raster2Dedupe2 / Raster2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：Bresenham 水平 / 对角 / 陡直线像素；矩形行优先填充；
 * 扫描线圆对称计数；裁剪框剔除标 CLAMPED；退化形状标 INVALID；去重排序对账。
 */
class Raster2Test {

    /** 正常：水平直线 5 个像素，y 恒为 0，x 从 0 到 4。 */
    @Test
    fun lineHorizontalFivePixels() {
        val result = Raster2.line(0, 0, 4, 0)
        assertEquals(Raster2Probe2.ASSUMED, result.probe)
        assertEquals(5, result.pixels.size)
        assertEquals(
            listOf(0, 1, 2, 3, 4),
            result.pixels.map { it.x },
        )
        assertTrue(result.pixels.all { it.y == 0 })
    }

    /** 正常：对角直线 4 个像素，逐点落在 y = x 上。 */
    @Test
    fun lineDiagonalFourPixels() {
        val result = Raster2.line(0, 0, 3, 3)
        assertEquals(4, result.pixels.size)
        assertEquals(
            listOf(Raster2Pixel2(0, 0), Raster2Pixel2(1, 1), Raster2Pixel2(2, 2), Raster2Pixel2(3, 3)),
            result.pixels,
        )
    }

    /** 正常：陡直线（dx=1, dy=3）Bresenham 落点为 (0,0)(0,1)(1,2)(1,3)。 */
    @Test
    fun lineSteepBresenhamPixels() {
        val result = Raster2.line(0, 0, 1, 3)
        assertEquals(
            listOf(
                Raster2Pixel2(0, 0),
                Raster2Pixel2(0, 1),
                Raster2Pixel2(1, 2),
                Raster2Pixel2(1, 3),
            ),
            result.pixels,
        )
    }

    /** 正常：3×2 矩形填充 6 像素，按行优先顺序产出。 */
    @Test
    fun rectFillRowMajor() {
        val result = Raster2.rect(0, 0, 3, 2)
        assertEquals(Raster2Probe2.ASSUMED, result.probe)
        assertEquals(6, result.pixels.size)
        assertEquals(
            listOf(
                Raster2Pixel2(0, 0), Raster2Pixel2(1, 0), Raster2Pixel2(2, 0),
                Raster2Pixel2(0, 1), Raster2Pixel2(1, 1), Raster2Pixel2(2, 1),
            ),
            result.pixels,
        )
    }

    /** 正常：半径 2 圆填充 13 像素，圆心与四条轴端点都在集合内，左右对称。 */
    @Test
    fun circleRadiusTwoSymmetryCount() {
        val result = Raster2.circle(0, 0, 2)
        assertEquals(13, result.pixels.size)
        val set = result.pixels.toSet()
        assertTrue(Raster2Pixel2(0, 0) in set)
        assertTrue(Raster2Pixel2(2, 0) in set)
        assertTrue(Raster2Pixel2(-2, 0) in set)
        assertTrue(Raster2Pixel2(0, 2) in set)
        assertTrue(Raster2Pixel2(0, -2) in set)
        assertEquals(set, result.pixels.map { Raster2Pixel2(-it.x, it.y) }.toSet())
    }

    /** 边界：两端点相同返单点，不重复出点。 */
    @Test
    fun lineSinglePoint() {
        val result = Raster2.line(7, 7, 7, 7)
        assertEquals(1, result.pixels.size)
        assertEquals(Raster2Pixel2(7, 7), result.pixels.first())
    }

    /** 边界：反向端点栅格化出同一坐标集合。 */
    @Test
    fun lineReverseEndpointsSameSet() {
        val forward = Raster2.line(0, 0, 3, 2).pixels
        val backward = Raster2.line(3, 2, 0, 0).pixels
        assertTrue(Raster2Dedupe2.sameSet(forward, backward))
    }

    /** 边界：半径 0 圆返单点圆心，标 ASSUMED。 */
    @Test
    fun circleRadiusZeroDot() {
        val result = Raster2.circle(4, 5, 0)
        assertEquals(1, result.pixels.size)
        assertEquals(Raster2Pixel2(4, 5), result.pixels.first())
        assertEquals(Raster2Probe2.ASSUMED, result.probe)
    }

    /** 边界：1×1 矩形填充单点。 */
    @Test
    fun rectOnePixel() {
        val result = Raster2.rect(2, 3, 1, 1)
        assertEquals(1, result.pixels.size)
        assertEquals(Raster2Pixel2(2, 3), result.pixels.first())
    }

    /** 边界：裁剪框剔出框外像素，发生剔除标 CLAMPED，回执只留框内三点。 */
    @Test
    fun clipToViewportDropsOutside() {
        val clip = Raster2Box2(0, 0, 2, 2)
        val result = Raster2.line(-3, -3, 3, 3, clip)
        assertEquals(Raster2Probe2.CLAMPED, result.probe)
        assertEquals(
            listOf(Raster2Pixel2(0, 0), Raster2Pixel2(1, 1), Raster2Pixel2(2, 2)),
            result.pixels,
        )
    }

    /** 非法：宽或高 ≤0 的矩形返空集，标 INVALID。 */
    @Test
    fun rectNonPositiveWidthInvalid() {
        assertTrue(Raster2.rect(0, 0, 0, 2).pixels.isEmpty())
        assertEquals(Raster2Probe2.INVALID, Raster2.rect(0, 0, 3, -1).probe)
    }

    /** 非法：负半径圆返空集，标 INVALID，不开方负数。 */
    @Test
    fun circleNegativeRadiusInvalid() {
        val result = Raster2.circle(0, 0, -4)
        assertTrue(result.pixels.isEmpty())
        assertEquals(Raster2Probe2.INVALID, result.probe)
    }

    /** 非法：形状整体在裁剪框外，裁剪后为空，记 CLAMPED 而非 INVALID。 */
    @Test
    fun clipAllOutsideClampedEmpty() {
        val clip = Raster2Box2(0, 0, 2, 2)
        val result = Raster2.rect(10, 10, 2, 2, clip)
        assertTrue(result.pixels.isEmpty())
        assertEquals(Raster2Probe2.CLAMPED, result.probe)
    }

    /** 正常：去重排序剔重 2 条，剩余按 (行, 列) 字典序排列。 */
    @Test
    fun dedupeSortedRemovesDuplicates() {
        val raw = listOf(
            Raster2Pixel2(1, 0),
            Raster2Pixel2(0, 0),
            Raster2Pixel2(1, 0),
            Raster2Pixel2(0, 1),
            Raster2Pixel2(0, 0),
        )
        val sorted = Raster2Dedupe2.distinctSorted(raw)
        assertEquals(3, sorted.size)
        assertEquals(
            listOf(Raster2Pixel2(0, 0), Raster2Pixel2(1, 0), Raster2Pixel2(0, 1)),
            sorted,
        )
        assertEquals(
            listOf(Raster2Pixel2(1, 0), Raster2Pixel2(0, 0), Raster2Pixel2(0, 1)),
            Raster2Dedupe2.distinctPreservingOrder(raw),
        )
    }

    /** 正常：累加器对账回执轮次、像素总量、去重剔重与三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Raster2Stats2Recorder()
        recorder.recordResult(Raster2.line(0, 0, 4, 0))
        recorder.recordResult(Raster2.rect(10, 10, 2, 2, Raster2Box2(0, 0, 2, 2)))
        recorder.recordResult(Raster2.rect(0, 0, 0, 2))
        recorder.recordDedupe(before = 5, after = 3)
        val stats = recorder.snapshot()
        assertEquals(3, stats.resultRounds)
        assertEquals(5, stats.pixelTotal)
        assertEquals(1, stats.distinctRounds)
        assertEquals(2, stats.duplicateRemoved)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, Raster2Stats2.Empty.resultRounds)
        assertEquals(0, Raster2Stats2.Empty.duplicateRemoved)
    }
}
