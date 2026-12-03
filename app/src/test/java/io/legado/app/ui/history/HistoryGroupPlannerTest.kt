package io.legado.app.ui.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB301 · 阅读历史时间分组与空组省略判定纯函数单测（纯 JVM，只用 org.junit，不触 Android /
 * Compose 运行时）。
 *
 * 夹具口径：当前时刻本地自然日序号 10002（周三，自然周周一序号 10000），偏移默认 0；
 * 1970-01-01 为周四，周一序号 0 时周四偏移 3，周序号算法与主件同一套。
 *
 * 覆盖：四桶归位与固定顺序、桶内降序、空桶省略、空历史、全在同一桶、负时刻、未来时刻、
 * 偏移越界上下界、边界偏移 accepted、今天 / 昨天 / 周一 00:00 周界归属、前一周日 00:00 归更早、
 * 时区偏移推移日界、同输入确定性、偏移校验先于时刻校验、重复时刻保留、时刻等于当前时刻 accepted、
 * 中文标签一致。
 */
class HistoryGroupPlannerTest {

    private val dayMs: Long = HistoryGroupPlanner.DAY_MS
    private val hourMs: Long = 3_600_000L
    private val currentDay: Long = 10_002L
    private val currentMs: Long = currentDay * dayMs + 12L * hourMs

    private fun atDay(day: Long, hour: Long): Long = day * dayMs + hour * hourMs

    private fun plan(
        entries: List<Long>,
        now: Long = currentMs,
        offsetMinutes: Int = 0,
    ): HistoryGroupPlan = HistoryGroupPlanner.plan(entries, now, offsetMinutes)

    private fun asGrouped(state: HistoryGroupPlan): HistoryGroupPlan.Grouped {
        assertTrue("期望已分组态，实际 $state", state is HistoryGroupPlan.Grouped)
        return state as HistoryGroupPlan.Grouped
    }

    private fun asRejected(state: HistoryGroupPlan): HistoryGroupPlan.Rejected {
        assertTrue("期望拒绝态，实际 $state", state is HistoryGroupPlan.Rejected)
        return state as HistoryGroupPlan.Rejected
    }

    private fun bucketOf(state: HistoryGroupPlan.Grouped, kind: HistoryBucketKind): HistoryGroupBucket? =
        state.buckets.firstOrNull { it.kind == kind }

    // ---------- 主路径：四桶归位 ----------

    @Test
    fun `entries spread across four buckets grouped in fixed order`() {
        val entries = listOf(
            atDay(10_002L, 5L),
            atDay(10_001L, 3L),
            atDay(10_000L, 2L),
            atDay(9_999L, 4L),
        )
        val result = asGrouped(plan(entries))

        assertEquals(
            listOf(HistoryBucketKind.TODAY, HistoryBucketKind.YESTERDAY,
                HistoryBucketKind.THIS_WEEK, HistoryBucketKind.OLDER),
            result.buckets.map { it.kind },
        )
    }

    @Test
    fun `today entry lands in today bucket`() {
        val result = asGrouped(plan(listOf(atDay(10_002L, 5L))))
        val bucket = bucketOf(result, HistoryBucketKind.TODAY)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(10_002L, 5L)), bucket!!.timestamps)
    }

    @Test
    fun `yesterday entry lands in yesterday bucket`() {
        val result = asGrouped(plan(listOf(atDay(10_001L, 3L))))
        val bucket = bucketOf(result, HistoryBucketKind.YESTERDAY)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(10_001L, 3L)), bucket!!.timestamps)
    }

    @Test
    fun `monday entry lands in this week bucket`() {
        val result = asGrouped(plan(listOf(atDay(10_000L, 2L))))
        val bucket = bucketOf(result, HistoryBucketKind.THIS_WEEK)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(10_000L, 2L)), bucket!!.timestamps)
    }

    @Test
    fun `previous sunday entry lands in older bucket`() {
        val result = asGrouped(plan(listOf(atDay(9_999L, 4L))))
        val bucket = bucketOf(result, HistoryBucketKind.OLDER)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(9_999L, 4L)), bucket!!.timestamps)
    }

    @Test
    fun `within bucket timestamps sorted descending`() {
        val older = listOf(
            atDay(9_999L, 1L),
            atDay(9_998L, 6L),
            atDay(9_999L, 9L),
        )
        val result = asGrouped(plan(older))
        val bucket = bucketOf(result, HistoryBucketKind.OLDER)

        assertTrue(bucket != null)
        assertEquals(
            listOf(atDay(9_999L, 9L), atDay(9_999L, 1L), atDay(9_998L, 6L)),
            bucket!!.timestamps,
        )
    }

    @Test
    fun `empty bucket omitted when no entry belongs to it`() {
        val result = asGrouped(plan(listOf(atDay(10_002L, 5L))))

        assertEquals(1, result.buckets.size)
        assertEquals(HistoryBucketKind.TODAY, result.buckets.first().kind)
        assertTrue(bucketOf(result, HistoryBucketKind.YESTERDAY) == null)
        assertTrue(bucketOf(result, HistoryBucketKind.THIS_WEEK) == null)
        assertTrue(bucketOf(result, HistoryBucketKind.OLDER) == null)
    }

    @Test
    fun `empty entry list yields empty plan`() {
        val state = plan(emptyList())

        assertEquals(HistoryGroupReasonCode.EMPTY, state.reasonCode)
        assertTrue(state is HistoryGroupPlan.Empty)
    }

    @Test
    fun `all entries in same bucket keeps single bucket`() {
        val entries = listOf(
            atDay(10_002L, 9L),
            atDay(10_002L, 3L),
            atDay(10_002L, 7L),
        )
        val result = asGrouped(plan(entries))

        assertEquals(1, result.buckets.size)
        assertEquals(HistoryBucketKind.TODAY, result.buckets.first().kind)
        assertEquals(3, result.buckets.first().timestamps.size)
    }

    // ---------- 拒绝边界 ----------

    @Test
    fun `negative timestamp rejected`() {
        val rejected = asRejected(plan(listOf(-1L, atDay(10_002L, 5L))))

        assertEquals(HistoryRejectReason.NEGATIVE_TIMESTAMP, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `future timestamp rejected`() {
        val future = currentMs + hourMs
        val rejected = asRejected(plan(listOf(future)))

        assertEquals(HistoryRejectReason.FUTURE_TIMESTAMP, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `offset below lower bound rejected`() {
        val rejected = asRejected(plan(listOf(atDay(10_002L, 5L)), offsetMinutes = -721))

        assertEquals(HistoryRejectReason.OFFSET_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `offset above upper bound rejected`() {
        val rejected = asRejected(plan(listOf(atDay(10_002L, 5L)), offsetMinutes = 841))

        assertEquals(HistoryRejectReason.OFFSET_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `boundary offsets minus 720 and plus 840 accepted`() {
        val lower = asGrouped(plan(listOf(atDay(10_002L, 5L)), offsetMinutes = -720))
        val upper = asGrouped(plan(listOf(atDay(10_002L, 5L)), offsetMinutes = 840))

        assertTrue(lower.buckets.isNotEmpty())
        assertTrue(upper.buckets.isNotEmpty())
    }

    @Test
    fun `invalid offset checked before timestamp shape`() {
        val rejected = asRejected(plan(listOf(-1L), offsetMinutes = -721))

        assertEquals(HistoryRejectReason.OFFSET_OUT_OF_RANGE, rejected.reason)
        assertTrue(rejected.reason != HistoryRejectReason.NEGATIVE_TIMESTAMP)
    }

    // ---------- 周界 / 日界阈值 ----------

    @Test
    fun `entry exactly at today midnight belongs to today`() {
        val result = asGrouped(plan(listOf(atDay(10_002L, 0L))))
        val bucket = bucketOf(result, HistoryBucketKind.TODAY)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(10_002L, 0L)), bucket!!.timestamps)
    }

    @Test
    fun `entry exactly at yesterday midnight belongs to yesterday`() {
        val result = asGrouped(plan(listOf(atDay(10_001L, 0L))))
        val bucket = bucketOf(result, HistoryBucketKind.YESTERDAY)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(10_001L, 0L)), bucket!!.timestamps)
    }

    @Test
    fun `entry exactly at monday midnight belongs to this week`() {
        val result = asGrouped(plan(listOf(atDay(10_000L, 0L))))
        val bucket = bucketOf(result, HistoryBucketKind.THIS_WEEK)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(10_000L, 0L)), bucket!!.timestamps)
    }

    @Test
    fun `entry exactly at previous sunday midnight belongs to older`() {
        val result = asGrouped(plan(listOf(atDay(9_999L, 0L))))
        val bucket = bucketOf(result, HistoryBucketKind.OLDER)

        assertTrue(bucket != null)
        assertEquals(listOf(atDay(9_999L, 0L)), bucket!!.timestamps)
    }

    @Test
    fun `offset shifts local day boundary`() {
        val lateNight = atDay(10_002L, 0L) - hourMs

        val zeroOffset = asGrouped(plan(listOf(lateNight), offsetMinutes = 0))
        val plusEight = asGrouped(plan(listOf(lateNight), offsetMinutes = 480))

        assertEquals(HistoryBucketKind.YESTERDAY, zeroOffset.buckets.first().kind)
        assertEquals(HistoryBucketKind.TODAY, plusEight.buckets.first().kind)
    }

    // ---------- 不变量与确定性 ----------

    @Test
    fun `same input replays identically`() {
        val entries = listOf(
            atDay(10_002L, 5L),
            atDay(10_001L, 3L),
            atDay(10_000L, 2L),
            atDay(9_999L, 4L),
        )
        val first = asGrouped(plan(entries))
        val second = asGrouped(plan(entries))

        assertEquals(first.buckets.map { it.timestamps }, second.buckets.map { it.timestamps })
        assertEquals(first.buckets.map { it.kind }, second.buckets.map { it.kind })
    }

    @Test
    fun `duplicate timestamps kept in same bucket`() {
        val stamp = atDay(10_002L, 5L)
        val result = asGrouped(plan(listOf(stamp, stamp)))
        val bucket = bucketOf(result, HistoryBucketKind.TODAY)

        assertTrue(bucket != null)
        assertEquals(listOf(stamp, stamp), bucket!!.timestamps)
    }

    @Test
    fun `timestamp exactly equal current is accepted`() {
        val result = asGrouped(plan(listOf(currentMs)))
        val bucket = bucketOf(result, HistoryBucketKind.TODAY)

        assertTrue(bucket != null)
        assertEquals(listOf(currentMs), bucket!!.timestamps)
    }

    @Test
    fun `bucket labels match chinese strings`() {
        val entries = listOf(
            atDay(10_002L, 5L),
            atDay(10_001L, 3L),
            atDay(10_000L, 2L),
            atDay(9_999L, 4L),
        )
        val result = asGrouped(plan(entries))

        assertEquals(
            listOf(HistoryGroupLabels.TODAY, HistoryGroupLabels.YESTERDAY,
                HistoryGroupLabels.THIS_WEEK, HistoryGroupLabels.OLDER),
            result.buckets.map { it.label },
        )
    }
}
