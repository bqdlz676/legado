package io.legado.app.core.a2.budget2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * budget2 三包件（Cap / Estimator / BudgetStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：双上限内准入、触顶按权重淘汰标 trimmed；
 * 上限 ≤0 判 invalid 回落默认；UNKNOWN 按 8 字节上限计入并带原因；统计分母不除零。
 */
class Budget2Test {

    /** 正常：字节与条目名额都够时条目准入成功，回执余量同步回落。 */
    @Test
    void admitWithinLimits() {
        val cap = Cap(maxBytes = 1000L, maxEntries = 4)
        val result = cap.admit("a", 60L, weight = 1)
        assertTrue(result.admitted)
        assertEquals(1, cap.size())
        assertEquals(60L, cap.currentBytes())
        assertEquals(940L, result.freeBytes)
    }

    /** 边界：条目数触顶时淘汰权重最高的条目，回执 trimmed 带回被踢键。 */
    @Test
    void entryLimitEvictsHeaviestWeight() {
        val cap = Cap(maxBytes = 10000L, maxEntries = 2)
        cap.admit("a", 10L, weight = 1)
        cap.admit("b", 10L, weight = 5)
        val third = cap.admit("c", 10L, weight = 3)
        assertTrue(third.admitted)
        assertEquals(listOf("b"), third.trimmed)
        assertEquals(1L, cap.snapshot().trimmed)
    }

    /** 边界：字节触顶时淘汰存量条目腾出字节，同权重按插入序先入先出。 */
    @Test
    void byteLimitEvictsByWeightThenOrder() {
        val cap = Cap(maxBytes = 100L, maxEntries = 10)
        cap.admit("a", 60L, weight = 1)
        cap.admit("b", 50L, weight = 1)
        val third = cap.admit("c", 30L, weight = 1)
        assertTrue(third.admitted)
        assertEquals(listOf("a"), third.trimmed)
        assertEquals(80L, cap.currentBytes())
    }

    /** 边界：同键覆写先扣旧账，不把旧字节重复累计进总量。 */
    @Test
    fun overwriteReplacesOldBytes() {
        val cap = Cap(maxBytes = 1000L, maxEntries = 4)
        cap.admit("k", 50L, weight = 1)
        cap.admit("k", 30L, weight = 2)
        assertEquals(1, cap.size())
        assertEquals(30L, cap.currentBytes())
    }

    /** 非法：字节上限 ≤0 判 invalid，不准入并计 invalid。 */
    @Test
    fun invalidByteLimitRejects() {
        val cap = Cap(maxBytes = 0L, maxEntries = 4)
        assertTrue(cap.invalid)
        val result = cap.admit("x", 10L, weight = 1)
        assertFalse(result.admitted)
        assertEquals(1L, cap.snapshot().invalid)
    }

    /** 非法：条目上限 ≤0 判 invalid，回落默认档位运行但不放行。 */
    @Test
    fun invalidEntryLimitRejects() {
        val cap = Cap(maxBytes = 1000L, maxEntries = 0)
        assertTrue(cap.invalid)
        assertFalse(cap.admit("x", 10L, weight = 1).admitted)
    }

    /** 正常：基本类型按栈槽宽度累加，已知字节合计正确。 */
    @Test
    void knownTypesAccumulateBytes() {
        val estimator = Estimator()
        val result = estimator.estimate(
            listOf(
                Field("flag", FieldType.BOOLEAN),
                Field("count", FieldType.INT),
                Field("ratio", FieldType.DOUBLE),
            ),
        )
        assertEquals(13L, result.knownBytes) // 1 + 4 + 8
        assertEquals(0L, result.unknownFields)
        assertEquals(13L, result.totalBytes)
        assertNull(result.unknownReason)
    }

    /** 边界：UNKNOWN 按 8 字节上限计入，unknown 计数 +1，回执带保守口径说明。 */
    @Test
    void unknownTypeCountedAtCeiling() {
        val estimator = Estimator()
        val result = estimator.estimate(listOf(Field("text", FieldType.UNKNOWN)))
        assertEquals(0L, result.knownBytes)
        assertEquals(1L, result.unknownFields)
        assertEquals(Estimator.UNKNOWN_CEILING_BYTES, result.totalBytes)
        assertTrue(!result.unknownReason.isNullOrEmpty())
    }

    /** 正常：混合字段总字节 = 已知合计 + 未知字段数 × 上限值。 */
    @Test
    void mixedEstimateCombinesKnownAndUnknown() {
        val estimator = Estimator()
        val result = estimator.estimate(
            listOf(Field("age", FieldType.INT), Field("name", FieldType.UNKNOWN)),
        )
        assertEquals(4L, result.knownBytes)
        assertEquals(12L, result.totalBytes)
    }

    /** 统计：平均条目体积按估算次数作分母；空基线归零且不除零。 */
    @Test
    fun avgEntryBytesDividesByEstimates() {
        val estimator = Estimator()
        estimator.estimate(listOf(Field("a", FieldType.INT))) // 4
        estimator.estimate(listOf(Field("b", FieldType.LONG))) // 8
        val stats = estimator.snapshot()
        assertEquals(2L, stats.estimates)
        assertEquals(6.0, stats.avgEntryBytes, 1e-9)
        assertEquals(0.0, BudgetStats.Empty.avgEntryBytes, 1e-9)
        assertEquals(0.0, BudgetStats.Empty.unknownRatio, 1e-9)
    }

    /** 统计：Cap 侧累计淘汰与非法次数，Estimator 侧累计估算与未知次数，两路互不串账。 */
    @Test
    fun twoSidesKeepSeparateAccounts() {
        val cap = Cap(maxBytes = 100L, maxEntries = 1)
        cap.admit("a", 60L, weight = 1)
        cap.admit("b", 60L, weight = 2) // 触顶淘汰 a
        val capStats = cap.snapshot()
        assertEquals(1L, capStats.trimmed)
        assertEquals(0L, capStats.unknown)

        val estimator = Estimator()
        estimator.estimate(listOf(Field("x", FieldType.UNKNOWN)))
        val estStats = estimator.snapshot()
        assertEquals(1L, estStats.estimates)
        assertEquals(1L, estStats.unknown)
        assertEquals(0L, estStats.trimmed)
    }

    /** 边界：条目本身超过整条字节上限，淘汰光存量仍不准入，回执不带淘汰清单。 */
    @Test
    void oversizedEntryRejectedAfterEviction() {
        val cap = Cap(maxBytes = 100L, maxEntries = 10)
        val result = cap.admit("huge", 200L, weight = 1)
        assertFalse(result.admitted)
        assertTrue(result.trimmed.isEmpty())
        assertEquals(0, cap.size())
    }

    /** 边界：负体积按 0 计入，不把负字节带进余额计算。 */
    @Test
    void negativeSizeClampedToZero() {
        val cap = Cap(maxBytes = 100L, maxEntries = 4)
        val result = cap.admit("neg", -50L, weight = 1)
        assertTrue(result.admitted)
        assertEquals(0L, cap.currentBytes())
    }
}
