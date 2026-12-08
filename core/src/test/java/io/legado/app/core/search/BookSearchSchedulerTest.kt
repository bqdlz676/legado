package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookSearchScheduler] 分批执行调度与中断续搜裁决单测（纯 JVM，只用 org.junit，不引平台 / ui 类型）。
 *
 * 覆盖：总章数 0 / 1、游标越界、批次 0 / 超总章、上限 0、三千章、正向序列、回绕标记、不漏章、
 * 首屏阈值、命中收敛、切走挂起 / 后台续跑、断点字段、指纹不一致、改词清零、内存减半、熔断、
 * 游标推进、完成态、负命中、回绕段续搜、确定性；断言落到批次章节序列、批数、游标、断点字段。
 */
class BookSearchSchedulerTest {

    /** 构造默认请求；默认 10 章、起点第 2 章、每批 3 章、上限 50、阈值 8。 */
    private fun req(
        total: Int = 10,
        current: Int = 2,
        cursor: Int = 2,
        batch: Int = 3,
        hits: Int = 0,
        hitLimit: Int = 50,
        allowBackground: Boolean = true,
        signal: InterruptionSignal = InterruptionSignal.NONE,
        lastBatchStart: Int? = null,
        fingerprint: String = "fp-a",
        savedFingerprint: String? = null,
        origin: Int? = null,
        resumedWrapped: Boolean = false,
        threshold: Int = 8,
        streak: Int = 0,
    ) = SearchScheduleRequest(
        totalChapters = total,
        currentChapter = current,
        cursor = cursor,
        batchSize = batch,
        hitCount = hits,
        hitLimit = hitLimit,
        allowBackground = allowBackground,
        interruption = signal,
        lastBatchStart = lastBatchStart,
        queryFingerprint = fingerprint,
        savedFingerprint = savedFingerprint,
        originChapter = origin,
        resumedWrapped = resumedWrapped,
        firstScreenThreshold = threshold,
        batchesPerTurn = 1,
        interruptStreak = streak,
    )

    /** 取 Normal / Completed 产出面；非这两态直接红，避免空断言。 */
    private fun outcome(v: SearchScheduleVerdict): ScheduleOutcome = when (v) {
        is SearchScheduleVerdict.Normal -> v.outcome
        is SearchScheduleVerdict.Completed -> v.outcome
        else -> error("非预期裁决态：$v")
    }

    @Test
    fun `总章数为 0 返回 InsufficientData`() {
        val v = BookSearchScheduler.plan(req(total = 0))
        assertEquals(true, v is SearchScheduleVerdict.InsufficientData)
        assertTrue((v as SearchScheduleVerdict.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `单章书首轮排出唯一章并落完成态`() {
        val v = BookSearchScheduler.plan(req(total = 1, current = 0, cursor = 0, batch = 5))
        assertEquals(true, v is SearchScheduleVerdict.Completed)
        val o = outcome(v)
        assertEquals(listOf(0), o.batches.flatMap { it.chapters })
        assertEquals(true, o.completedAll)
        assertEquals(0, o.remainingBatches)
        assertNull(o.breakpoint)
    }

    @Test
    fun `续搜游标越界 返回 Rejected`() {
        val v = BookSearchScheduler.plan(req(cursor = 10, savedFingerprint = "fp-a"))
        assertEquals(true, v is SearchScheduleVerdict.Rejected)
        assertTrue((v as SearchScheduleVerdict.Rejected).reason.isNotBlank())
    }

    @Test
    fun `每批章数为 0 返回 InsufficientData`() {
        val v = BookSearchScheduler.plan(req(batch = 0))
        assertEquals(true, v is SearchScheduleVerdict.InsufficientData)
    }

    @Test
    fun `批次大于总章数夹持到总章并留痕`() {
        val v = BookSearchScheduler.plan(req(total = 10, current = 0, cursor = 0, batch = 100))
        assertEquals(true, v is SearchScheduleVerdict.Completed)
        val o = outcome(v)
        assertEquals(true, o.batchClamped)
        assertEquals(10, o.batches.flatMap { it.chapters }.size)
    }

    @Test
    fun `命中上限为 0 返回 InsufficientData`() {
        val v = BookSearchScheduler.plan(req(hitLimit = 0))
        assertEquals(true, v is SearchScheduleVerdict.InsufficientData)
    }

    @Test
    fun `三千章书批次序列有序且剩余批次估算正确`() {
        val v = BookSearchScheduler.plan(req(total = 3000, current = 0, cursor = 0, batch = 20))
        val o = outcome(v)
        assertEquals(0, o.batches.first().start)
        assertEquals(19, o.batches.first().end)
        assertEquals((0 until 20).toList(), o.batches.first().chapters)
        assertEquals(149, o.remainingBatches)
    }

    @Test
    fun `正向批次起止章号有序`() {
        val v = BookSearchScheduler.plan(req())
        val o = outcome(v)
        val batch = o.batches.first()
        assertEquals(2, batch.start)
        assertEquals(4, batch.end)
        assertEquals(listOf(2, 3, 4), batch.chapters)
        assertEquals(BatchPriority.FORWARD, batch.priority)
    }

    @Test
    fun `回绕段显式标记 WRAP`() {
        val v = BookSearchScheduler.plan(req(cursor = 8, batch = 5))
        val o = outcome(v)
        assertEquals(2, o.batches.size)
        assertEquals(BatchPriority.FORWARD, o.batches[0].priority)
        assertEquals(listOf(8, 9), o.batches[0].chapters)
        assertEquals(BatchPriority.WRAP, o.batches[1].priority)
        assertEquals(listOf(0, 1), o.batches[1].chapters)
        assertEquals(true, o.wrapped)
    }

    @Test
    fun `全新起搜序列覆盖全部章不漏章`() {
        val v = BookSearchScheduler.plan(req(batch = 10))
        val o = outcome(v)
        assertEquals(true, o.completedAll)
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 8, 9, 0, 1), o.batches.flatMap { it.chapters })
    }

    @Test
    fun `首屏阈值未达成 不上屏部分结果`() {
        val o = outcome(BookSearchScheduler.plan(req(hits = 0, threshold = 8)))
        assertEquals(false, o.thresholdMet)
        assertEquals(false, o.showPartialNow)
    }

    @Test
    fun `命中达阈值 阈值达成且先出部分结果`() {
        val o = outcome(BookSearchScheduler.plan(req(hits = 8, threshold = 8)))
        assertEquals(true, o.thresholdMet)
        assertEquals(true, o.showPartialNow)
    }

    @Test
    fun `命中达上限 标已收敛未全量`() {
        val v = BookSearchScheduler.plan(req(hits = 50, hitLimit = 50))
        val o = outcome(v)
        assertEquals(true, o.converged)
        assertEquals(false, o.completedAll)
        assertEquals(0, o.batches.size)
        assertEquals(0, o.batchCount)
    }

    @Test
    fun `用户切走且不允许后台 挂起交断点`() {
        val v = BookSearchScheduler.plan(
            req(signal = InterruptionSignal.USER_LEFT, allowBackground = false, hits = 3),
        )
        assertEquals(true, v is SearchScheduleVerdict.InterruptedResumable)
        val interrupted = v as SearchScheduleVerdict.InterruptedResumable
        assertEquals(2, interrupted.breakpoint.nextChapter)
        assertEquals(3, interrupted.breakpoint.collectedHits)
        assertEquals("fp-a", interrupted.breakpoint.queryFingerprint)
        assertEquals(true, interrupted.outcome.showPartialNow)
    }

    @Test
    fun `用户切走但允许后台 照常排批`() {
        val v = BookSearchScheduler.plan(
            req(signal = InterruptionSignal.USER_LEFT, allowBackground = true),
        )
        val o = outcome(v)
        assertEquals(1, o.batchCount)
    }

    @Test
    fun `断点指纹为空 不可续 Rejected`() {
        val v = BookSearchScheduler.plan(
            req(signal = InterruptionSignal.USER_LEFT, allowBackground = false, fingerprint = ""),
        )
        assertEquals(true, v is SearchScheduleVerdict.Rejected)
    }

    @Test
    fun `断点指纹不一致 旧游标作废新游标回当前章`() {
        val v = BookSearchScheduler.plan(
            req(cursor = 7, savedFingerprint = "old", fingerprint = "new", hits = 5),
        )
        val o = outcome(v)
        assertEquals(true, o.oldCursorInvalidated)
        assertEquals(2, o.nextCursor)
        val bp = o.breakpoint
        assertNotNull("断点", bp)
        assertEquals("new", bp!!.queryFingerprint)
        assertEquals(0, bp!!.collectedHits)
    }

    @Test
    fun `关键词变更信号 旧游标作废且命中清零`() {
        val v = BookSearchScheduler.plan(
            req(signal = InterruptionSignal.QUERY_CHANGED, cursor = 7, hits = 5),
        )
        val o = outcome(v)
        assertEquals(true, o.oldCursorInvalidated)
        assertEquals(2, o.nextCursor)
        val bp = o.breakpoint
        assertNotNull("断点", bp)
        assertEquals(0, bp!!.collectedHits)
    }

    @Test
    fun `内存告急 批次减半并留痕`() {
        val v = BookSearchScheduler.plan(
            req(total = 30, batch = 20, signal = InterruptionSignal.MEMORY_LOW),
        )
        val o = outcome(v)
        assertEquals(true, o.batchSizeHalved)
        assertEquals(10, o.batches.first().chapters.size)
    }

    @Test
    fun `连续中断十次 熔断 Rejected`() {
        val v = BookSearchScheduler.plan(req(streak = 10))
        assertEquals(true, v is SearchScheduleVerdict.Rejected)
    }

    @Test
    fun `续搜游标推进到下一章`() {
        val o = outcome(BookSearchScheduler.plan(req(batch = 3)))
        assertEquals(5, o.nextCursor)
        val bp = o.breakpoint
        assertNotNull("断点", bp)
        assertEquals(5, bp!!.nextChapter)
    }

    @Test
    fun `全量完成态 剩余批次为零且断点清空`() {
        val v = BookSearchScheduler.plan(req(origin = 2, resumedWrapped = true, cursor = 2))
        assertEquals(true, v is SearchScheduleVerdict.Completed)
        val o = outcome(v)
        assertEquals(true, o.completedAll)
        assertEquals(0, o.remainingBatches)
        assertNull(o.breakpoint)
    }

    @Test
    fun `负命中条数 返回 Rejected`() {
        val v = BookSearchScheduler.plan(req(hits = -1))
        assertEquals(true, v is SearchScheduleVerdict.Rejected)
    }

    @Test
    fun `回绕段续搜批次优先级 WRAP`() {
        val v = BookSearchScheduler.plan(
            req(origin = 5, cursor = 2, resumedWrapped = true, batch = 3),
        )
        val o = outcome(v)
        assertEquals(listOf(2, 3, 4), o.batches.first().chapters)
        assertEquals(BatchPriority.WRAP, o.batches.first().priority)
    }

    @Test
    fun `同输入两次裁决 产出逐字段一致`() {
        val request = req(total = 20, current = 4, cursor = 4, batch = 5, hits = 2)
        val first = BookSearchScheduler.plan(request)
        val second = BookSearchScheduler.plan(request)
        assertEquals(outcome(first), outcome(second))
    }
}
