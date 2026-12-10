package io.legado.app.core.a2.clip2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * clip2 三件（Rect / Dirty / ClipStats）纯 JVM 单测。
 *
 * 断言回源生产件口径：求交取大取小、空交集返零矩形；负宽高归一双标；差集不相交返
 * 原矩形；合并按两轴间距判据；超画布钳回。每条用例标注「改坏哪条规则会让它红」。
 */
class Clip2Test {

    /** 正常：相交矩形返回重叠部分。 */
    @Test
    fun intersectReturnsOverlap() {
        val a = ClipRect(0.0, 0.0, 10.0, 10.0, swapped = false, invalid = false)
        val b = ClipRect(5.0, 5.0, 10.0, 10.0, swapped = false, invalid = false)
        val result = Rect.intersect(a, b)
        assertFalse(result.empty)
        assertEquals(5.0, result.rect.w, 1e-9)
        assertEquals(5.0, result.rect.h, 1e-9)
    }

    /** 边界：完全不相交返零矩形并标 empty。 */
    @Test
    fun disjointReturnsEmptyZeroRect() {
        val a = ClipRect(0.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val b = ClipRect(10.0, 10.0, 4.0, 4.0, swapped = false, invalid = false)
        val result = Rect.intersect(a, b)
        assertTrue(result.empty)
        assertEquals(0.0, result.rect.w, 1e-9)
        assertEquals(0.0, result.rect.h, 1e-9)
    }

    /** 边界：边相接（右边界 == 左边界）不算相交。 */
    @Test
    fun touchingEdgeIsEmpty() {
        val a = ClipRect(0.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val b = ClipRect(4.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        assertTrue(Rect.intersect(a, b).empty)
    }

    /** 非法：负宽归一取正，同时标 swapped 与 invalid。 */
    @Test
    fun negativeSizeNormalizedAndMarked() {
        val rect = Rect.normalize(1.0, 2.0, -4.0, 5.0)
        assertTrue(rect.swapped)
        assertTrue(rect.invalid)
        assertEquals(4.0, rect.w, 1e-9)
        assertEquals(5.0, rect.h, 1e-9)
    }

    /** 非法：NaN 宽兜底零矩形并标 invalid。 */
    @Test
    fun nanSizeInvalid() {
        val rect = Rect.normalize(0.0, 0.0, Double.NaN, 3.0)
        assertTrue(rect.invalid)
        assertEquals(0.0, rect.w, 1e-9)
    }

    /** 边界：差集不相交时残余仍是原矩形本身。 */
    @Test
    fun disjointSubtractKeepsWhole() {
        val a = ClipRect(0.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val b = ClipRect(10.0, 10.0, 4.0, 4.0, swapped = false, invalid = false)
        val result = Rect.subtract(a, b)
        assertEquals(1, result.parts.size)
        assertEquals(a, result.parts.first())
    }

    /** 正常：b 完全落入 a 时差集四条残余。 */
    @Test
    fun containedSubtractSplitsFourStrips() {
        val a = ClipRect(0.0, 0.0, 10.0, 10.0, swapped = false, invalid = false)
        val b = ClipRect(2.0, 2.0, 6.0, 6.0, swapped = false, invalid = false)
        val result = Rect.subtract(a, b)
        assertEquals(4, result.parts.size)
    }

    /** 正常：b 压在 a 右下角时残余左条与上条。 */
    @Test
    fun overlappingSubtractResidualStrips() {
        val a = ClipRect(0.0, 0.0, 10.0, 10.0, swapped = false, invalid = false)
        val b = ClipRect(2.0, 2.0, 20.0, 20.0, swapped = false, invalid = false)
        val result = Rect.subtract(a, b)
        assertEquals(2, result.parts.size)
    }

    /** 正常：相邻间距 ≤ 阈值的两块脏区并成一块。 */
    @Test
    fun adjacentWithinThresholdMerges() {
        val a = ClipRect(0.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val b = ClipRect(5.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val result = Dirty.merge(listOf(a, b), threshold = 1.0, canvasW = 100.0, canvasH = 100.0)
        assertEquals(1, result.merged.size)
        assertEquals(9.0, result.merged.first().w, 1e-9)
    }

    /** 非法：阈值 <0 判 invalid 取 0，退化为只合并相交矩形。 */
    @Test
    fun negativeThresholdInvalidTreatedZero() {
        val a = ClipRect(0.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val b = ClipRect(5.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val result = Dirty.merge(listOf(a, b), threshold = -1.0, canvasW = 100.0, canvasH = 100.0)
        assertEquals(1, result.invalidCount)
        assertEquals(2, result.merged.size)
    }

    /** 边界：合并后面积超过画布，钳到画布内并计 oversized。 */
    @Test
    fun oversizedClampedToCanvas() {
        val a = ClipRect(-5.0, -5.0, 20.0, 20.0, swapped = false, invalid = false)
        val result = Dirty.merge(listOf(a), threshold = 0.0, canvasW = 10.0, canvasH = 10.0)
        assertEquals(1, result.oversizedCount)
        assertEquals(10.0, result.merged.first().w, 1e-9)
        assertEquals(10.0, result.merged.first().h, 1e-9)
    }

    /** 对账：求交分流 empty/swapped/invalid，合并率与平均脏区面积可核。 */
    @Test
    fun statsReconcileIntersectAndMerge() {
        val recorder = ClipStatsRecorder()
        val clean = ClipRect(0.0, 0.0, 4.0, 4.0, swapped = false, invalid = false)
        val swapped = Rect.normalize(0.0, 0.0, -3.0, 3.0)
        recorder.recordIntersect(Rect.intersect(clean, clean))
        recorder.recordIntersect(Rect.intersect(clean, swapped))
        val merge = Dirty.merge(listOf(clean, clean), threshold = 0.0, canvasW = 100.0, canvasH = 100.0)
        recorder.recordMerge(merge, inputCount = 2)
        val stats = recorder.snapshot()
        assertEquals(2L, stats.intersectCount)
        assertEquals(1L, stats.swappedCount)
        assertEquals(0.5, stats.mergeRate, 1e-9)
        assertTrue(stats.averageDirtyArea > 0.0)
    }

    /** 兜底：空基线各项归零、比率为 0。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = ClipStatsRecorder().snapshot()
        assertEquals(ClipStats.Empty, stats)
        assertEquals(0.0, stats.averageDirtyArea, 1e-9)
        assertEquals(0.0, stats.mergeRate, 1e-9)
    }
}
