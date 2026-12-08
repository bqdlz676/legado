package io.legado.app.core.importsdeepen

import io.legado.app.core.importsdeepen.progress.ProgressReport
import io.legado.app.core.importsdeepen.progress.ProgressTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressTracker] 批量进度单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：四计数累加、失败按原因分组、空批次给「无内容」、进度分位单调不回退、
 * 跳过不进失败分组、空原因归「未知原因」、时间戳由入参带回。
 */
class ProgressTest {

    /** 空批次：总数 0，消息固定「无内容」，分位 0.0。 */
    @Test
    fun emptyBatch_messageNoContent() {
        val tracker = ProgressTracker()
        tracker.begin(0, 1000L)
        val r = tracker.snapshot(1000L)
        assertTrue(r.isEmptyBatch)
        assertEquals(ProgressReport.EMPTY_MESSAGE, r.message)
        assertEquals(0.0, r.progress, 1e-9)
    }

    /** 成功入账：success 与 done 同步累加。 */
    @Test
    fun recordSuccess_counts() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordSuccess(1000L)
        val r = tracker.snapshot(1000L)
        assertEquals(1, r.count.success)
        assertEquals(1, r.count.done)
    }

    /** 跳过入账：skipped 累加，不计失败。 */
    @Test
    fun recordSkip_counts() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordSkip("重复文件", 1000L)
        val r = tracker.snapshot(1000L)
        assertEquals(1, r.count.skipped)
        assertEquals(0, r.count.failed)
    }

    /** 失败入账：failed 累加。 */
    @Test
    fun recordFail_counts() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordFail("解析失败", 1000L)
        val r = tracker.snapshot(1000L)
        assertEquals(1, r.count.failed)
    }

    /** 同原因失败两次：分组键计数累加到 2。 */
    @Test
    fun sameReason_groupedTwice() {
        val tracker = ProgressTracker()
        tracker.begin(4, 1000L)
        tracker.recordFail("解析失败", 1000L)
        tracker.recordFail("解析失败", 1001L)
        val r = tracker.snapshot(1001L)
        assertEquals(2, r.failureGroups["解析失败"])
    }

    /** 两条不同原因：分组键各占一路。 */
    @Test
    fun twoReasons_twoGroups() {
        val tracker = ProgressTracker()
        tracker.begin(4, 1000L)
        tracker.recordFail("解析失败", 1000L)
        tracker.recordFail("编码损坏", 1001L)
        val r = tracker.snapshot(1001L)
        assertEquals(2, r.failureGroups.size)
        assertTrue(r.failureGroups.containsKey("编码损坏"))
    }

    /** 进度分位：2 条成 1 条，分位 0.5。 */
    @Test
    fun progress_fraction() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordSuccess(1000L)
        val r = tracker.snapshot(1000L)
        assertEquals(0.5, r.progress, 1e-9)
    }

    /** 满额：两条全部成功，分位封顶 1.0。 */
    @Test
    fun progress_full_batch_caps_at_one() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordSuccess(1000L)
        tracker.recordSuccess(1001L)
        val r = tracker.snapshot(1001L)
        assertEquals(1.0, r.progress, 1e-9)
        assertEquals(2, r.count.done)
    }

    /** 单调不回退：先出一次快照，再入账后快照分位不低于前一次。 */
    @Test
    fun progress_monotonic() {
        val tracker = ProgressTracker()
        tracker.begin(4, 1000L)
        tracker.recordSuccess(1000L)
        val first = tracker.snapshot(1000L)
        tracker.recordFail("解析失败", 1001L)
        val second = tracker.snapshot(1001L)
        assertTrue(second.progress >= first.progress)
    }

    /** 空 / 纯空白原因：归一到「未知原因」分组键。 */
    @Test
    fun blankReason_unknownGroup() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordFail("   ", 1000L)
        val r = tracker.snapshot(1000L)
        assertTrue(r.failureGroups.containsKey("未知原因"))
    }

    /** 待处理：总数 3、已处理 1，pending 为 2。 */
    @Test
    fun pending_remaining() {
        val tracker = ProgressTracker()
        tracker.begin(3, 1000L)
        tracker.recordSuccess(1000L)
        val r = tracker.snapshot(1000L)
        assertEquals(2, r.count.pending)
    }

    /** 跳过原因不进失败分组。 */
    @Test
    fun skipReason_notInFailureGroups() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordSkip("重复文件", 1000L)
        val r = tracker.snapshot(1000L)
        assertFalse(r.failureGroups.containsKey("重复文件"))
        assertTrue(r.failureGroups.isEmpty())
    }

    /** 快照时间戳由入参原样带回，内核不读系统钟。 */
    @Test
    fun updatedAtMs_echoesInput() {
        val tracker = ProgressTracker()
        tracker.begin(1, 5000L)
        val r = tracker.snapshot(5000L)
        assertEquals(5000L, r.updatedAtMs)
    }

    /** 非空批次消息带三路计数。 */
    @Test
    fun nonEmpty_messageCarriesCounts() {
        val tracker = ProgressTracker()
        tracker.begin(2, 1000L)
        tracker.recordSuccess(1000L)
        val r = tracker.snapshot(1000L)
        assertFalse(r.isEmptyBatch)
        assertTrue(r.message.contains("成功 1"))
    }
}
