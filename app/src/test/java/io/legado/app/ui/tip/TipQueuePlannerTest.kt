package io.legado.app.ui.tip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TipQueuePlanner] 纯 JVM 单测：六类边界 + 四语义（同屏上限 / 合并计次 / 超时丢弃 / 连续抑制）。
 *
 * 参考时刻固定为 [NOW_MS]；等待条目入队时刻相对它算年龄，超时窗口固定为 [TTL_MS]。
 */
class TipQueuePlannerTest {

    private companion object {
        const val NOW_MS: Long = 2_000L
        const val TTL_MS: Long = 1_000L
    }

    private fun tip(
        id: Long,
        text: String,
        enqueuedAtMs: Long = NOW_MS,
        repeatCount: Int = 1,
    ) = QueuedTip(
        id = id,
        text = text,
        enqueuedAtMs = enqueuedAtMs,
        repeatCount = repeatCount,
    )

    private fun snapshot(
        visible: List<QueuedTip> = emptyList(),
        waiting: List<QueuedTip> = emptyList(),
        lastShown: TipLastShown = TipLastShown.None,
    ) = TipQueueSnapshot(visible = visible, waiting = waiting, lastShown = lastShown)

    private fun arrival(
        id: Long = 100L,
        text: String = "保存成功",
        nowMs: Long = NOW_MS,
        cap: Int = 2,
        ttlMs: Long = TTL_MS,
    ) = TipArrival(
        id = id,
        text = text,
        nowMs = nowMs,
        visibleCap = cap,
        ttlMs = ttlMs,
    )

    @Test
    fun `empty queue pops immediately under cap`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival())
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertEquals(1, popped.visible.size)
        assertEquals("保存成功", popped.visible.first().text)
        assertTrue(popped.waiting.isEmpty())
        assertTrue(popped.staleDropped.isEmpty())
        assertEquals(1, popped.tip.repeatCount)
    }

    @Test
    fun `cap zero queues without showing`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival(cap = 0))
        assertTrue("应为 Queued，实得 $result", result is TipDecision.Queued)
        val queued = result as TipDecision.Queued
        assertTrue(queued.capZero)
        assertTrue(queued.visible.isEmpty())
        assertEquals(1, queued.waiting.size)
        assertEquals("保存成功", queued.waiting.first().text)
    }

    @Test
    fun `blank text rejects with BLANK_TEXT`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival(text = ""))
        assertTrue("应为 Rejected，实得 $result", result is TipDecision.Rejected)
        val rejected = result as TipDecision.Rejected
        assertEquals(TipRejectReason.BLANK_TEXT, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `whitespace only text rejects with BLANK_TEXT`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival(text = "  　"))
        assertTrue("应为 Rejected，实得 $result", result is TipDecision.Rejected)
        assertEquals(TipRejectReason.BLANK_TEXT, (result as TipDecision.Rejected).reason)
    }

    @Test
    fun `stale waiting entry dropped before decision`() {
        val old = tip(id = 1L, text = "旧提示", enqueuedAtMs = 0L)
        val result = TipQueuePlanner.plan(snapshot(waiting = listOf(old)), arrival())
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertEquals(1, popped.staleDropped.size)
        assertEquals(old.id, popped.staleDropped.first().id)
        assertTrue(popped.waiting.isEmpty())
    }

    @Test
    fun `repeated text with existing count merges and increments`() {
        val existing = tip(id = 2L, text = "保存成功", repeatCount = 2)
        val result = TipQueuePlanner.plan(snapshot(waiting = listOf(existing)), arrival())
        assertTrue("应为 Merged，实得 $result", result is TipDecision.Merged)
        val merged = result as TipDecision.Merged
        assertEquals(TipMatchLocation.WAITING, merged.location)
        assertEquals(3, merged.repeatCount)
        assertEquals(existing.id, merged.matchedId)
        assertEquals(1, merged.waiting.size)
        assertEquals(3, merged.waiting.first().repeatCount)
    }

    @Test
    fun `negative ttl rejects with NEGATIVE_TTL_MS`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival(ttlMs = -1L))
        assertTrue("应为 Rejected，实得 $result", result is TipDecision.Rejected)
        assertEquals(TipRejectReason.NEGATIVE_TTL_MS, (result as TipDecision.Rejected).reason)
    }

    @Test
    fun `visible full queues new tip to waiting`() {
        val visible = listOf(tip(1L, "提示甲"), tip(2L, "提示乙"))
        val result = TipQueuePlanner.plan(snapshot(visible = visible), arrival(text = "提示丙"))
        assertTrue("应为 Queued，实得 $result", result is TipDecision.Queued)
        val queued = result as TipDecision.Queued
        assertTrue(queued.capZero.not())
        assertEquals(2, queued.visible.size)
        assertEquals(1, queued.waiting.size)
        assertEquals("提示丙", queued.waiting.first().text)
    }

    @Test
    fun `visible below cap pops and appends to tail`() {
        val visible = listOf(tip(1L, "提示甲"))
        val result = TipQueuePlanner.plan(snapshot(visible = visible), arrival(text = "提示乙", cap = 2))
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertEquals(2, popped.visible.size)
        assertEquals("提示甲", popped.visible.first().text)
        assertEquals("提示乙", popped.visible.last().text)
    }

    @Test
    fun `consecutive same as last shown suppressed`() {
        val lastShown = TipLastShown.Shown(text = "保存成功", repeatCount = 1)
        val result = TipQueuePlanner.plan(snapshot(lastShown = lastShown), arrival())
        assertTrue("应为 SuppressedConsecutive，实得 $result", result is TipDecision.SuppressedConsecutive)
        val suppressed = result as TipDecision.SuppressedConsecutive
        assertEquals("保存成功", suppressed.text)
        assertTrue(suppressed.reason.isNotBlank())
        assertTrue(suppressed.waiting.isEmpty())
    }

    @Test
    fun `merge into visible increments visible count`() {
        val visible = listOf(tip(1L, "保存成功", repeatCount = 1))
        val result = TipQueuePlanner.plan(snapshot(visible = visible), arrival())
        assertTrue("应为 Merged，实得 $result", result is TipDecision.Merged)
        val merged = result as TipDecision.Merged
        assertEquals(TipMatchLocation.VISIBLE, merged.location)
        assertEquals(2, merged.repeatCount)
        assertEquals(1, merged.visible.size)
        assertEquals(2, merged.visible.first().repeatCount)
    }

    @Test
    fun `entry aged exactly at ttl is kept`() {
        val boundary = tip(1L, "压线提示", enqueuedAtMs = NOW_MS - TTL_MS)
        val result = TipQueuePlanner.plan(snapshot(waiting = listOf(boundary)), arrival())
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertTrue(popped.staleDropped.isEmpty())
        assertEquals(1, popped.waiting.size)
    }

    @Test
    fun `beyond ttl dropped while fresh kept`() {
        val old = tip(1L, "过期提示", enqueuedAtMs = 0L)
        val fresh = tip(2L, "新鲜提示", enqueuedAtMs = 1_500L)
        val result = TipQueuePlanner.plan(snapshot(waiting = listOf(old, fresh)), arrival())
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertEquals(1, popped.staleDropped.size)
        assertEquals(old.id, popped.staleDropped.first().id)
        assertEquals(1, popped.waiting.size)
        assertEquals(fresh.id, popped.waiting.first().id)
    }

    @Test
    fun `negative cap rejects with INVALID_CAP`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival(cap = -1))
        assertTrue("应为 Rejected，实得 $result", result is TipDecision.Rejected)
        assertEquals(TipRejectReason.INVALID_CAP, (result as TipDecision.Rejected).reason)
    }

    @Test
    fun `negative clock rejects with NEGATIVE_CLOCK_MS`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival(nowMs = -5L))
        assertTrue("应为 Rejected，实得 $result", result is TipDecision.Rejected)
        assertEquals(TipRejectReason.NEGATIVE_CLOCK_MS, (result as TipDecision.Rejected).reason)
    }

    @Test
    fun `merge does not duplicate waiting entry`() {
        val existing = tip(3L, "保存成功", repeatCount = 1)
        val result = TipQueuePlanner.plan(snapshot(waiting = listOf(existing)), arrival())
        val merged = result as TipDecision.Merged
        assertEquals(1, merged.waiting.size)
        assertEquals(existing.id, merged.waiting.first().id)
    }

    @Test
    fun `same input twice yields equal decision`() {
        val state = snapshot(waiting = listOf(tip(1L, "等待中", enqueuedAtMs = 1_200L)))
        val first = TipQueuePlanner.plan(state, arrival(text = "新提示"))
        val second = TipQueuePlanner.plan(state, arrival(text = "新提示"))
        assertEquals(first, second)
    }

    @Test
    fun `zero ttl keeps only age zero entry`() {
        val fresh = tip(1L, "零龄提示", enqueuedAtMs = NOW_MS)
        val aged = tip(2L, "超龄提示", enqueuedAtMs = NOW_MS - 1L)
        val result = TipQueuePlanner.plan(snapshot(waiting = listOf(fresh, aged)), arrival(ttlMs = 0L))
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertEquals(1, popped.staleDropped.size)
        assertEquals(aged.id, popped.staleDropped.first().id)
        assertEquals(1, popped.waiting.size)
        assertEquals(fresh.id, popped.waiting.first().id)
    }

    @Test
    fun `suppression does not bump existing count`() {
        val lastShown = TipLastShown.Shown(text = "保存成功", repeatCount = 4)
        val result = TipQueuePlanner.plan(snapshot(lastShown = lastShown), arrival())
        val suppressed = result as TipDecision.SuppressedConsecutive
        assertEquals("保存成功", suppressed.text)
        assertTrue(suppressed.visible.isEmpty())
        assertTrue(suppressed.waiting.isEmpty())
    }

    @Test
    fun `merge into waiting when visible full`() {
        val visible = listOf(tip(1L, "甲"), tip(2L, "乙"))
        val waiting = listOf(tip(3L, "保存成功", repeatCount = 1))
        val result = TipQueuePlanner.plan(snapshot(visible = visible, waiting = waiting), arrival())
        assertTrue("应为 Merged，实得 $result", result is TipDecision.Merged)
        val merged = result as TipDecision.Merged
        assertEquals(TipMatchLocation.WAITING, merged.location)
        assertEquals(2, merged.repeatCount)
        assertEquals(1, merged.waiting.size)
    }

    @Test
    fun `future dated waiting entry not treated stale`() {
        val future = tip(1L, "未来提示", enqueuedAtMs = NOW_MS + 5_000L)
        val result = TipQueuePlanner.plan(snapshot(waiting = listOf(future)), arrival())
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertTrue(popped.staleDropped.isEmpty())
        assertEquals(1, popped.waiting.size)
    }

    @Test
    fun `rejected detail carries actual offending value`() {
        val result = TipQueuePlanner.plan(snapshot(), arrival(cap = -7))
        val rejected = result as TipDecision.Rejected
        assertTrue(rejected.detail.contains("-7"))
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `different text after suppressed one pops`() {
        val lastShown = TipLastShown.Shown(text = "保存成功", repeatCount = 1)
        val result = TipQueuePlanner.plan(snapshot(lastShown = lastShown), arrival(text = "加载失败"))
        assertTrue("应为 Popped，实得 $result", result is TipDecision.Popped)
        val popped = result as TipDecision.Popped
        assertEquals("加载失败", popped.tip.text)
        assertEquals(1, popped.visible.size)
    }
}
