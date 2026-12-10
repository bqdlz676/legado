package io.legado.app.core.host.claritysortweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序包测试（JUnit4）。
 * 覆盖两套方案、TopK 截断、贡献分解、非法入参、同票兜底、幂等与空态。
 */
class ClaritysortweightHostTest {

    private val host = ClaritysortweightHost()

    @Test
    fun higherClarityRanksFirstUnderBalanced() {
        val items = listOf(
            WeightItem("a", 70.0, 10.0),
            WeightItem("b", 90.0, 10.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("b", result.topK[0].id)
    }

    @Test
    fun fewerHoursRaisesHourScore() {
        val items = listOf(
            WeightItem("slow", 80.0, 20.0),
            WeightItem("fast", 80.0, 5.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("fast", result.topK[0].id)
    }

    @Test
    fun clarityFirstSchemeKeepsClarityPriority() {
        val items = listOf(
            WeightItem("low", 60.0, 2.0),
            WeightItem("high", 95.0, 18.0)
        )
        val result = host.rank(items, WeightScheme.CLARITY_FIRST, 2)
        assertEquals("high", result.topK[0].id)
        assertEquals("通透优先", result.schemeLabel)
    }

    @Test
    fun topKIsTruncatedToRequestedSize() {
        val items = listOf(
            WeightItem("a", 90.0, 5.0),
            WeightItem("b", 80.0, 5.0),
            WeightItem("c", 70.0, 5.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, result.servedK)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun kLargerThanValidReturnsAllValid() {
        val items = listOf(WeightItem("a", 80.0, 5.0))
        val result = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(1, result.servedK)
        assertEquals(1, result.topK.size)
    }

    @Test
    fun nonPositiveKIsRejected() {
        val items = listOf(WeightItem("a", 80.0, 5.0))
        val result = host.rank(items, WeightScheme.BALANCED, 0)
        assertEquals(WeightCode.ERR_K.code, result.code)
        assertTrue(!result.valid)
    }

    @Test
    fun emptyListIsRejected() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.ERR_EMPTY.code, result.code)
    }

    @Test
    fun clarityNaNIsRejectedWithReason() {
        val items = listOf(WeightItem("a", Double.NaN, 5.0))
        val result = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(1, result.rejected.size)
        assertEquals(RejectReason.CLARITY_NAN.code, result.rejected[0].reasonCode)
    }

    @Test
    fun clarityAboveMaxIsRejected() {
        val items = listOf(WeightItem("a", 120.0, 5.0))
        val result = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(RejectReason.CLARITY_HIGH.code, result.rejected[0].reasonCode)
    }

    @Test
    fun negativeHoursIsRejected() {
        val items = listOf(WeightItem("a", 80.0, -3.0))
        val result = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(RejectReason.HOURS_NEG.code, result.rejected[0].reasonCode)
    }

    @Test
    fun contributionSharesSumToOne() {
        val items = listOf(
            WeightItem("a", 90.0, 8.0),
            WeightItem("b", 60.0, 12.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        for (item in result.topK) {
            assertEquals(1.0, item.clarityShare + item.hourShare, 1e-9)
        }
    }

    @Test
    fun tieBreaksByIdAscending() {
        val items = listOf(
            WeightItem("b", 80.0, 10.0),
            WeightItem("a", 80.0, 10.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", result.topK[0].id)
        assertEquals("b", result.topK[1].id)
    }

    @Test
    fun allZeroHoursGivesFullHourScore() {
        val items = listOf(
            WeightItem("a", 80.0, 0.0),
            WeightItem("b", 70.0, 0.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", result.topK[0].id)
    }

    @Test
    fun repeatedRankingIsIdempotent() {
        val items = listOf(
            WeightItem("a", 85.0, 6.0),
            WeightItem("b", 75.0, 9.0)
        )
        val first = host.rank(items, WeightScheme.BALANCED, 2)
        val second = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(first.topK.map { it.id }, second.topK.map { it.id })
    }

    @Test
    fun rejectedItemsKeepOriginalOrder() {
        val items = listOf(
            WeightItem("x", Double.NaN, 1.0),
            WeightItem("y", 120.0, 1.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals("x", result.rejected[0].id)
        assertEquals("y", result.rejected[1].id)
    }

    @Test
    fun leadingSegmentReturnsKnownLabel() {
        val items = listOf(WeightItem("a", 95.0, 2.0))
        val result = host.rank(items, WeightScheme.CLARITY_FIRST, 1)
        val segment = host.leadingSegment(result.topK[0])
        assertTrue(segment == "通透段" || segment == "工时段")
    }

    @Test
    fun snapshotContainsFixedKeys() {
        host.rank(listOf(WeightItem("a", 80.0, 5.0)), WeightScheme.BALANCED, 1)
        val snap = host.snapshot.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("balancedCount"))
        assertTrue(snap.containsKey("rejectedItemTotal"))
        assertTrue(snap.containsKey("tieBreakCount"))
    }

    @Test
    fun allInvalidLandEmptyErrorWithRejectedKept() {
        val items = listOf(
            WeightItem("x", Double.NaN, 1.0),
            WeightItem("y", 120.0, 1.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.ERR_EMPTY.code, result.code)
        assertEquals(2, result.rejected.size)
        assertTrue(!result.valid)
    }

    @Test
    fun clarityLowAndHoursNaNRejectedWithReasons() {
        val low = host.rank(listOf(WeightItem("a", -1.0, 5.0)), WeightScheme.BALANCED, 3)
        assertEquals(RejectReason.CLARITY_LOW.code, low.rejected[0].reasonCode)
        val nanHours = host.rank(listOf(WeightItem("b", 80.0, Double.NaN)), WeightScheme.BALANCED, 3)
        assertEquals(RejectReason.HOURS_NAN.code, nanHours.rejected[0].reasonCode)
    }

    @Test
    fun sharesBalancedAndHourLeadingSegment() {
        val result = host.rank(listOf(WeightItem("a", 0.0, 5.0)), WeightScheme.BALANCED, 1)
        val top = result.topK[0]
        assertTrue(host.sharesBalanced(top))
        assertEquals("工时段", host.leadingSegment(top))
    }

    @Test
    fun statsTallySchemeClampEmptyAndRejectedItems() {
        val h = ClaritysortweightHost()
        h.rank(listOf(WeightItem("a", 80.0, 5.0)), WeightScheme.BALANCED, 1)
        h.rank(listOf(WeightItem("b", 80.0, 5.0)), WeightScheme.CLARITY_FIRST, 2)
        h.rank(listOf(WeightItem("c", 80.0, 5.0)), WeightScheme.BALANCED, 10)
        h.rank(emptyList(), WeightScheme.BALANCED, 3)
        h.rank(listOf(WeightItem("d", 120.0, 1.0)), WeightScheme.BALANCED, 3)
        val snap = h.snapshot.snapshot()
        assertEquals(5, snap["eventTotal"])
        assertEquals(3, snap["validCount"])
        assertEquals(2, snap["rejectedCount"])
        // 依生产件 KDoc：方案分桶按有效事件所走方案计数；#1 与 #3 均走 BALANCED（钳制只单列 kClampCount），balancedCount=2。
        assertEquals(2, snap["balancedCount"])
        assertEquals(1, snap["clarityFirstCount"])
        assertEquals(1, snap["kClampCount"])
        assertEquals(1, snap["emptyInputCount"])
        assertEquals(1, snap["rejectedItemTotal"])
        assertEquals(0, snap["segmentCallCount"])
    }

    @Test
    fun emptyStatsSnapshotAllZero() {
        val snap = ClaritysortweightStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
    }

    @Test
    fun describeValidAndRejectedMessages() {
        val ok = host.rank(listOf(WeightItem("a", 80.0, 5.0)), WeightScheme.BALANCED, 1)
        assertTrue(host.describe(ok).contains("Top1"))
        val bad = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(host.describe(bad).startsWith("拒入"))
    }
}
