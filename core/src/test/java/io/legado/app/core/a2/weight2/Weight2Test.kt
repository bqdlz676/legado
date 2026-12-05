package io.legado.app.core.a2.weight2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * weight2 三件（WeightNorm2 / Model / Weight2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：SUM 除以和、MAX 除以最大、SOFTMAX 减最大平移后取指数归一；
 * 空序列推定、负权与全零非法、非法回执归一值恒 0。
 */
class Weight2Test {

    /** 正例：和归一 [1,1,2] → [0.25, 0.25, 0.5]，PLAIN。 */
    @Test
    fun sumNormalizePlain() {
        val result = WeightNorm2.normalize(listOf(1.0, 1.0, 2.0), mode = Weight2Mode2.SUM)
        assertEquals(4.0, result.rawSum, 1e-12)
        assertEquals(0.25, result.entries[0].normalized, 1e-9)
        assertEquals(0.25, result.entries[1].normalized, 1e-9)
        assertEquals(0.5, result.entries[2].normalized, 1e-9)
        assertEquals(Weight2Mark2.PLAIN, result.mark)
    }

    /** 正例：最大归一 [2,4] → [0.5, 1.0]，PLAIN。 */
    @Test
    fun maxNormalizePlain() {
        val result = WeightNorm2.normalize(listOf(2.0, 4.0), mode = Weight2Mode2.MAX)
        assertEquals(4.0, result.rawMax, 1e-12)
        assertEquals(0.5, result.entries[0].normalized, 1e-9)
        assertEquals(1.0, result.entries[1].normalized, 1e-9)
        assertEquals(Weight2Mark2.PLAIN, result.mark)
    }

    /** 正例：软最大 [1,1] → [0.5, 0.5]，平移收口记 CLAMPED。 */
    @Test
    fun softmaxNormalizePlain() {
        val result = WeightNorm2.normalize(listOf(1.0, 1.0), mode = Weight2Mode2.SOFTMAX)
        assertEquals(0.5, result.entries[0].normalized, 1e-9)
        assertEquals(0.5, result.entries[1].normalized, 1e-9)
        assertEquals(Weight2Mark2.CLAMPED, result.mark)
    }

    /** 非法：任一权重为负，整份 INVALID，归一值占位 0。 */
    @Test
    fun negativeWeightInvalid() {
        val result = WeightNorm2.normalize(listOf(-1.0, 1.0), mode = Weight2Mode2.SUM)
        assertEquals(Weight2Mark2.INVALID, result.mark)
        assertTrue(result.entries.all { it.normalized == 0.0 })
    }

    /** 非法：全零向量和与最大皆 0，归一不可除，INVALID。 */
    @Test
    fun allZeroInvalid() {
        val result = WeightNorm2.normalize(listOf(0.0, 0.0, 0.0), mode = Weight2Mode2.SUM)
        assertEquals(Weight2Mark2.INVALID, result.mark)
        assertEquals(0.0, result.rawSum, 1e-12)
        assertTrue(result.entries.all { it.normalized == 0.0 })
    }

    /** 推定：空序列无可归一，回执空，ASSUMED。 */
    @Test
    fun emptyInputAssumed() {
        val result = WeightNorm2.normalize(emptyList(), mode = Weight2Mode2.SUM)
        assertTrue(result.entries.isEmpty())
        assertEquals(Weight2Mark2.ASSUMED, result.mark)
    }

    /** 正例：标签按位保留，缺省回退 w0、w1。 */
    @Test
    fun labelsPreservedAndFallback() {
        val named = WeightNorm2.normalize(listOf(1.0, 1.0), listOf("a", "b"), Weight2Mode2.SUM)
        assertEquals("a", named.entries[0].label)
        assertEquals("b", named.entries[1].label)
        val fallback = WeightNorm2.normalize(listOf(1.0, 1.0), mode = Weight2Mode2.SUM)
        assertEquals("w0", fallback.entries[0].label)
        assertEquals("w1", fallback.entries[1].label)
    }

    /** 边界：单条权重最大归一恒为 1.0。 */
    @Test
    fun maxNormalizeSingleEntry() {
        val result = WeightNorm2.normalize(listOf(5.0), mode = Weight2Mode2.MAX)
        assertEquals(1.0, result.entries[0].normalized, 1e-9)
    }

    /** 正例：软最大 [1,2,3] 归一后随原序递增，三者之和 ≈ 1。 */
    @Test
    fun softmaxMonotoneOrder() {
        val result = WeightNorm2.normalize(listOf(1.0, 2.0, 3.0), mode = Weight2Mode2.SOFTMAX)
        val n = result.entries.map { it.normalized }
        assertTrue(n[0] < n[1])
        assertTrue(n[1] < n[2])
        assertEquals(1.0, n.sum(), 1e-9)
    }

    /** 边界：软最大超大输入先减最大值平移，不取 exp(1000)，结果均分 0.5 且无 NaN。 */
    @Test
    fun softmaxShiftStability() {
        val result = WeightNorm2.normalize(listOf(1000.0, 1000.0), mode = Weight2Mode2.SOFTMAX)
        assertEquals(0.5, result.entries[0].normalized, 1e-9)
        assertEquals(0.5, result.entries[1].normalized, 1e-9)
        assertTrue(result.entries.none { it.normalized.isNaN() })
    }

    /** 正例：和归一 [2,4,6] 比值 1/6、1/3、1/2。 */
    @Test
    fun sumNormalizeRatios() {
        val result = WeightNorm2.normalize(listOf(2.0, 4.0, 6.0), mode = Weight2Mode2.SUM)
        assertEquals(1.0 / 6.0, result.entries[0].normalized, 1e-9)
        assertEquals(1.0 / 3.0, result.entries[1].normalized, 1e-9)
        assertEquals(0.5, result.entries[2].normalized, 1e-9)
    }

    /** 边界：零与正值混合，和归一 [0,3] → [0.0, 1.0]，PLAIN。 */
    @Test
    fun mixedZeroAndPositiveValid() {
        val result = WeightNorm2.normalize(listOf(0.0, 3.0), mode = Weight2Mode2.SUM)
        assertEquals(0.0, result.entries[0].normalized, 1e-12)
        assertEquals(1.0, result.entries[1].normalized, 1e-9)
        assertEquals(Weight2Mark2.PLAIN, result.mark)
    }

    /** 计数：三种模式各调用一次，分模式计数对账。 */
    @Test
    fun recorderModeCounts() {
        val recorder = Weight2Stats2Recorder()
        recorder.recordResult(WeightNorm2.normalize(listOf(1.0), mode = Weight2Mode2.SUM))
        recorder.recordResult(WeightNorm2.normalize(listOf(1.0), mode = Weight2Mode2.MAX))
        recorder.recordResult(WeightNorm2.normalize(listOf(1.0), mode = Weight2Mode2.SOFTMAX))
        val snap = recorder.snapshot()
        assertEquals(3, snap.rounds)
        assertEquals(1, snap.sumCalls)
        assertEquals(1, snap.maxCalls)
        assertEquals(1, snap.softmaxCalls)
    }

    /** 非法：负权回执内每条归一值恒 0.0，原始值保留。 */
    @Test
    fun invalidEntriesZeroed() {
        val result = WeightNorm2.normalize(listOf(-2.0, -3.0), mode = Weight2Mode2.MAX)
        assertEquals(Weight2Mark2.INVALID, result.mark)
        assertEquals(-2.0, result.entries[0].raw, 1e-12)
        assertTrue(result.entries.all { it.normalized == 0.0 })
    }

    /** 正常：累加器对账条目数与三态分桶；同输入两次可复现；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Weight2Stats2Recorder()
        recorder.recordResult(WeightNorm2.normalize(listOf(1.0, 1.0, 2.0), mode = Weight2Mode2.SUM))
        recorder.recordResult(WeightNorm2.normalize(listOf(1.0, 1.0), mode = Weight2Mode2.SOFTMAX))
        recorder.recordResult(WeightNorm2.normalize(listOf(-1.0, 1.0), mode = Weight2Mode2.SUM))
        recorder.recordResult(WeightNorm2.normalize(emptyList(), mode = Weight2Mode2.MAX))

        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(7, snap.entryCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, Weight2Stats2.Empty.entryCount)
        assertEquals(0, Weight2Stats2.Empty.invalidCount)

        val first = WeightNorm2.normalize(listOf(2.0, 4.0), mode = Weight2Mode2.MAX)
        val second = WeightNorm2.normalize(listOf(2.0, 4.0), mode = Weight2Mode2.MAX)
        assertEquals(first.entries.map { it.normalized }, second.entries.map { it.normalized })
    }
}
