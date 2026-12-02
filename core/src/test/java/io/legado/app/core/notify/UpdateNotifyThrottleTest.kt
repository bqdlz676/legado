package io.legado.app.core.notify

import io.legado.app.core.notify.UpdateNotifyThrottle.DeferredBook
import io.legado.app.core.notify.UpdateNotifyThrottle.DeferReason
import io.legado.app.core.notify.UpdateNotifyThrottle.ThrottleResult
import io.legado.app.core.notify.UpdateNotifyThrottle.UpdateEvent
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [UpdateNotifyThrottle] 更新提醒节流聚合纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同书聚合取最高章、合并条数留痕；冷却窗内压后、冷却结束可发；
 * 全局上限超出压后；静默时段（含跨夜）压后；聚合窗未收口压后；空事件 / 时间非法 / 上限非法 /
 * 时段非法 / 缺书标识各落封闭边界态；同输入两次确定性一致。每条用例标注「改坏哪条生产规则
 * 会让它红」。
 */
class UpdateNotifyThrottleTest {

    /** 基准当前时间戳（毫秒）；分钟位 1333（22:13），落在默认静默段 23:00–07:00 之外。 */
    private val now: Long = 1_700_000_000_000L

    /** 成熟事件时间戳：距当前 10 分钟，超过默认聚合窗 5 分钟，可并入本次发送。 */
    private val matureTs: Long = now - 10L * 60_000L

    /** 未成熟事件时间戳：距当前 1 分钟，仍在聚合窗内，应聚合等待压后。 */
    private val freshTs: Long = now - 60_000L

    /** 默认冷却窗 30 分钟（毫秒），与生产件默认值一致。 */
    private val coolingMs: Long = UpdateNotifyThrottle.DEFAULT_COOLING_WINDOW_MS

    /** 构造一条更新事件；时间戳由调用方给出。 */
    private fun event(bookId: String, chapter: Int, timestampMillis: Long): UpdateEvent =
        UpdateEvent(bookId = bookId, chapter = chapter, timestampMillis = timestampMillis)

    /** 取正常判定态；非 Decided 态直接断言失败（断言可失败，不做 null 兜底）。 */
    private fun decide(result: ThrottleResult): ThrottleResult.Decided {
        assertEquals(true, result is ThrottleResult.Decided)
        return result as ThrottleResult.Decided
    }

    @Test
    fun `冷却窗内同书压后原因冷却中`() {
        // 红点：冷却判定被跳过，或冷却窗口径放宽，本用例 send 空 / 原因断言会红。
        val events = listOf(event("book-a", 12, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            lastSentAt = mapOf("book-a" to now - 5L * 60_000L),
        )
        val decided = decide(result)
        assertEquals(0, decided.send.size)
        assertEquals(1, decided.deferred.size)
        assertEquals(DeferReason.COOLING, decided.deferred[0].reason)
        assertEquals("book-a", decided.deferred[0].summary.bookId)
    }

    @Test
    fun `冷却结束后同书可立即发送`() {
        // 红点：冷却窗被拉长到把 40 分钟前的发送仍判冷却，本用例 send 非空断言会红。
        val events = listOf(event("book-a", 12, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            lastSentAt = mapOf("book-a" to now - 40L * 60_000L),
        )
        val decided = decide(result)
        assertEquals(1, decided.send.size)
        assertEquals(0, decided.deferred.size)
        assertEquals("book-a", decided.send[0].bookId)
        assertEquals(12, decided.send[0].latestChapter)
    }

    @Test
    fun `超出全局每小时上限的书压后原因超上限`() {
        // 红点：上限不生效，三本书全进 send，本用例 send=2 / 压后原因断言会红。
        val events = listOf(
            event("book-a", 1, matureTs),
            event("book-b", 2, matureTs),
            event("book-c", 3, matureTs),
        )
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            hourlyCap = 2,
            alreadySentInLastHour = 0,
        )
        val decided = decide(result)
        assertEquals(2, decided.send.size)
        assertEquals(1, decided.deferred.size)
        assertEquals(DeferReason.OVER_CAP, decided.deferred[0].reason)
        assertEquals("book-c", decided.deferred[0].summary.bookId)
    }

    @Test
    fun `静默时段内压后原因静默时段`() {
        // 红点：静默判定失效，静默段内的书进 send，本用例 send 空 / 原因断言会红。
        val events = listOf(event("book-a", 12, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            quietStartMinute = 1300,
            quietEndMinute = 1400,
        )
        val decided = decide(result)
        assertEquals(0, decided.send.size)
        assertEquals(1, decided.deferred.size)
        assertEquals(DeferReason.QUIET_HOURS, decided.deferred[0].reason)
    }

    @Test
    fun `跨夜静默段命中边界正确压后`() {
        // 红点：跨夜按同夜区间判定，1333 ≥ 起 这一支被漏掉，本用例静默压后断言会红。
        val events = listOf(event("book-a", 12, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            quietStartMinute = 1300,
            quietEndMinute = 100,
        )
        val decided = decide(result)
        assertEquals(0, decided.send.size)
        assertEquals(DeferReason.QUIET_HOURS, decided.deferred[0].reason)
    }

    @Test
    fun `跨夜静默段之外可正常发送`() {
        // 红点：跨夜判定把段外时间也误判静默，本用例 send 非空断言会红。
        val events = listOf(event("book-a", 12, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            quietStartMinute = 1400,
            quietEndMinute = 100,
        )
        val decided = decide(result)
        assertEquals(1, decided.send.size)
        assertEquals(0, decided.deferred.size)
    }

    @Test
    fun `同书聚合取最高章序号`() {
        // 红点：聚合取首章 / 末章而非最大值，本用例 latestChapter 断言会红。
        val events = listOf(
            event("book-a", 3, matureTs),
            event("book-a", 7, matureTs + 60_000L),
            event("book-a", 5, matureTs + 120_000L),
        )
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        val decided = decide(result)
        assertEquals(1, decided.send.size)
        assertEquals(7, decided.send[0].latestChapter)
    }

    @Test
    fun `聚合合并条数等于原始事件条数`() {
        // 红点：合并条数漏计 / 重复计数，本用例 mergedCount 断言会红。
        val events = listOf(
            event("book-a", 3, matureTs),
            event("book-a", 7, matureTs + 60_000L),
            event("book-a", 5, matureTs + 120_000L),
        )
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        val decided = decide(result)
        assertEquals(3, decided.send[0].mergedCount)
    }

    @Test
    fun `空事件列表落无事件态`() {
        // 红点：空列表被兜底成空 Decided 态，本用例 NoEvents 断言会红。
        val result = UpdateNotifyThrottle.throttle(events = emptyList(), nowMillis = now)
        assertEquals(true, result is ThrottleResult.NoEvents)
        assertEquals(null, result.send)
        assertEquals(null, result.deferred)
    }

    @Test
    fun `时间戳非正落时间非法态并留痕坏事件`() {
        // 红点：非正时间戳被当成有效事件参与聚合，本用例 TimeInvalid 与留痕断言会红。
        val events = listOf(event("book-a", 1, -1L))
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        assertEquals(true, result is ThrottleResult.TimeInvalid)
        val bad = result as ThrottleResult.TimeInvalid
        assertEquals(1, bad.badEvents.size)
        assertEquals("book-a", bad.badEvents[0].bookId)
    }

    @Test
    fun `事件乱序后早于前落时间非法态`() {
        // 红点：乱序被静默重排后继续聚合，本用例 TimeInvalid 断言会红。
        val events = listOf(
            event("book-a", 1, matureTs + 200_000L),
            event("book-b", 2, matureTs),
        )
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        assertEquals(true, result is ThrottleResult.TimeInvalid)
        val bad = result as ThrottleResult.TimeInvalid
        assertEquals(1, bad.badEvents.size)
        assertEquals("book-b", bad.badEvents[0].bookId)
    }

    @Test
    fun `上限非正落上限非法态`() {
        // 红点：≤0 上限被兜底成默认值继续判定，本用例 CapInvalid 断言会红。
        val events = listOf(event("book-a", 1, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            hourlyCap = 0,
        )
        assertEquals(true, result is ThrottleResult.CapInvalid)
        val bad = result as ThrottleResult.CapInvalid
        assertEquals(0, bad.cap)
    }

    @Test
    fun `静默时段起止相等落时段非法态`() {
        // 红点：起 == 止 被当成全天静默或合法段继续判定，本用例 QuietHoursInvalid 断言会红。
        val events = listOf(event("book-a", 1, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            quietStartMinute = 300,
            quietEndMinute = 300,
        )
        assertEquals(true, result is ThrottleResult.QuietHoursInvalid)
        val bad = result as ThrottleResult.QuietHoursInvalid
        assertEquals(300, bad.startMinute)
        assertEquals(300, bad.endMinute)
    }

    @Test
    fun `空白书id落缺书标识态`() {
        // 红点：空白 id 被兜底成空串参与聚合，本用例 MissingBookId 断言会红。
        val events = listOf(event("   ", 1, matureTs))
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        assertEquals(true, result is ThrottleResult.MissingBookId)
    }

    @Test
    fun `多本书同批合并为多条可发清单`() {
        // 红点：多书被压成一条或顺序漂移，本用例 send 条数 / 逐条 id 断言会红。
        val events = listOf(
            event("book-c", 3, matureTs),
            event("book-a", 1, matureTs),
            event("book-b", 2, matureTs),
        )
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        val decided = decide(result)
        assertEquals(3, decided.send.size)
        assertEquals(listOf("book-a", "book-b", "book-c"), decided.send.map { it.bookId })
        assertEquals(0, decided.deferred.size)
    }

    @Test
    fun `聚合窗未收口压后原因聚合等待`() {
        // 红点：成熟度判定失效，刚到的事件立即进 send，本用例 AGGREGATION_WAIT 断言会红。
        val events = listOf(event("book-a", 12, freshTs))
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        val decided = decide(result)
        assertEquals(0, decided.send.size)
        assertEquals(1, decided.deferred.size)
        assertEquals(DeferReason.AGGREGATION_WAIT, decided.deferred[0].reason)
    }

    @Test
    fun `冷却结束后多本微批合并成一批发送`() {
        // 红点：冷却结束的多本书被逐条拆散或仍压后，本用例 send 条数断言会红。
        val events = listOf(
            event("book-a", 1, matureTs),
            event("book-b", 2, matureTs),
        )
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            lastSentAt = mapOf(
                "book-a" to now - 40L * 60_000L,
                "book-b" to now - 40L * 60_000L,
            ),
        )
        val decided = decide(result)
        assertEquals(2, decided.send.size)
        assertEquals(0, decided.deferred.size)
    }

    @Test
    fun `同刻并发事件不算乱序可正常判定`() {
        // 红点：同时间戳被误判乱序，本用例 Decided 态断言会红。
        val events = listOf(
            event("book-a", 1, matureTs),
            event("book-b", 2, matureTs),
        )
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        val decided = decide(result)
        assertEquals(2, decided.send.size)
    }

    @Test
    fun `同一入参两次判定逐字段一致`() {
        // 红点：判定混入随机态 / 可变全局状态，两次结果漂移，本用例相等断言会红。
        val events = listOf(
            event("book-a", 3, matureTs),
            event("book-a", 7, matureTs + 60_000L),
            event("book-b", 2, matureTs),
        )
        val first = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            lastSentAt = mapOf("book-b" to now - 5L * 60_000L),
        )
        val second = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            lastSentAt = mapOf("book-b" to now - 5L * 60_000L),
        )
        val firstDecided = decide(first)
        val secondDecided = decide(second)
        assertEquals(firstDecided.send, secondDecided.send)
        assertEquals(firstDecided.deferred, secondDecided.deferred)
        assertEquals(1, firstDecided.send.size)
        assertEquals("book-a", firstDecided.send[0].bookId)
        assertEquals(2, firstDecided.send[0].mergedCount)
        assertEquals(DeferReason.COOLING, firstDecided.deferred[0].reason)
    }

    @Test
    fun `本小时已发占满上限时新事件全部压后`() {
        // 红点：余量计算把已发条数漏算，已发满仍放行新通知，本用例 send 空断言会红。
        val events = listOf(event("book-a", 1, matureTs))
        val result = UpdateNotifyThrottle.throttle(
            events = events,
            nowMillis = now,
            hourlyCap = 3,
            alreadySentInLastHour = 3,
        )
        val decided = decide(result)
        assertEquals(0, decided.send.size)
        assertEquals(1, decided.deferred.size)
        assertEquals(DeferReason.OVER_CAP, decided.deferred[0].reason)
    }

    @Test
    fun `压后条目摘要保留最高章与合并条数`() {
        // 红点：压后条目只留原因丢摘要，本用例章序号 / 条数断言会红。
        val events = listOf(
            event("book-a", 4, freshTs),
            event("book-a", 9, freshTs),
        )
        val result = UpdateNotifyThrottle.throttle(events = events, nowMillis = now)
        val decided = decide(result)
        assertEquals(1, decided.deferred.size)
        val deferred: DeferredBook = decided.deferred[0]
        assertEquals(9, deferred.summary.latestChapter)
        assertEquals(2, deferred.summary.mergedCount)
        assertEquals(DeferReason.AGGREGATION_WAIT, deferred.reason)
    }
}
