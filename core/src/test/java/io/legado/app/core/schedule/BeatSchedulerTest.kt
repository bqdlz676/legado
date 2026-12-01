package io.legado.app.core.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BeatScheduler] 节拍器单测（纯 JVM，时刻由参数注入，不起线程不 sleep）。
 *
 * 断言回源生产件 KDoc：到点触发、一次性移出、重复节拍按间隔重排、同刻全触发、
 * 结果按到点时刻 + id 排序；每条标注改坏推演。
 */
class BeatSchedulerTest {

    private fun beat(id: String, dueAt: Long, repeat: Long = 0L, payload: String = "p-$id") =
        ScheduledBeat(id = id, dueAt = dueAt, payload = payload, repeatIntervalMs = repeat)

    @Test
    fun `空待发表双槽位均为空`() {
        // 红点：空表兜底造出空节拍条目，isEmpty 断言会红。
        val outcome = BeatScheduler.tick(emptyList(), now = 1_000L)
        assertTrue(outcome.fired.isEmpty())
        assertTrue(outcome.remaining.isEmpty())
    }

    @Test
    fun `到点节拍触发未来节拍留在剩余表`() {
        // 红点：到点判定方向写反（未来触发 / 到点留下），fired / remaining 断言会红。
        val pending = listOf(beat("a", dueAt = 1_000L), beat("b", dueAt = 2_000L))
        val outcome = BeatScheduler.tick(pending, now = 1_000L)
        assertEquals(listOf("a"), outcome.fired.map { it.id })
        assertEquals(listOf("b"), outcome.remaining.map { it.id })
    }

    @Test
    fun `同刻多个节拍全部触发`() {
        // 红点：同刻只放行第一条，fired 数量断言会红。
        val pending = listOf(beat("c", 1_000L), beat("a", 1_000L), beat("b", 1_000L))
        val outcome = BeatScheduler.tick(pending, now = 1_000L)
        assertEquals(3, outcome.fired.size)
    }

    @Test
    fun `一次性节拍触发后移出队列不残留`() {
        // 红点：一次性事件触发后仍留在剩余表，残留断言会红。
        val outcome = BeatScheduler.tick(listOf(beat("a", 1_000L)), now = 1_000L)
        assertEquals(listOf("a"), outcome.fired.map { it.id })
        assertTrue(outcome.remaining.isEmpty())
    }

    @Test
    fun `重复节拍触发后按原间隔重排回剩余表`() {
        // 红点：重复事件未重排、或重排时刻加错间隔，remaining 时刻断言会红。
        val outcome = BeatScheduler.tick(listOf(beat("a", 1_000L, repeat = 500L)), now = 1_000L)
        assertEquals(listOf("a"), outcome.fired.map { it.id })
        assertEquals(1, outcome.remaining.size)
        assertEquals(1_500L, outcome.remaining.first().dueAt)
        assertEquals(500L, outcome.remaining.first().repeatIntervalMs)
    }

    @Test
    fun `结果按到点时刻升序同刻按 id 升序`() {
        // 红点：排序口径漏掉 id 兜底，同刻顺序断言会红（反例必失败用例）。
        val pending = listOf(beat("b", 2_000L), beat("a", 1_000L), beat("c", 1_000L))
        val outcome = BeatScheduler.tick(pending, now = 2_000L)
        assertEquals(listOf("a", "c", "b"), outcome.fired.map { it.id })
    }

    @Test
    fun `边界负重复间隔按一次性处理触发后移出`() {
        // 红点：负间隔被当成重复节拍重排（dueAt 回退），remaining 空断言会红。
        val outcome = BeatScheduler.tick(listOf(beat("a", 1_000L, repeat = -50L)), now = 1_000L)
        assertTrue(outcome.remaining.isEmpty())
    }
}
