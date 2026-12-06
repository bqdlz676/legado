package io.legado.app.ui2.reader.turn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页调度单测：首尾夹取、跳章不带动画、连点合并、相邻判定、守卫合法性。
 */
class TurnSchedulerTest {

    private val scheduler = TurnScheduler()
    private val guard = TurnGuard()

    // —— 动画档位 ——

    @Test
    fun `adjacent next page animates`() {
        val request = scheduler.request(to = 1, current = 0, total = 10)
        assertTrue(request.animated)
        assertEquals(TurnScheduler.TURN_DURATION_MS, request.durationMs)
    }

    @Test
    fun `adjacent prev page animates`() {
        val request = scheduler.request(to = 2, current = 3, total = 10)
        assertTrue(request.animated)
        assertEquals(2, request.to)
    }

    @Test
    fun `same page does not animate`() {
        val request = scheduler.request(to = 4, current = 4, total = 10)
        assertFalse(request.animated)
        assertEquals(0, request.durationMs)
    }

    @Test
    fun `chapter jump does not animate`() {
        val request = scheduler.request(to = 9, current = 1, total = 10)
        assertFalse(request.animated)
        assertEquals(0, request.durationMs)
    }

    // —— 越界夹取 ——

    @Test
    fun `target below zero clamps to first page`() {
        val request = scheduler.request(to = -5, current = 2, total = 10)
        assertEquals(0, request.to)
        assertEquals(2, request.from)
    }

    @Test
    fun `target beyond last clamps to last page`() {
        val request = scheduler.request(to = 99, current = 2, total = 10)
        assertEquals(9, request.to)
    }

    @Test
    fun `empty catalog clamps both to zero`() {
        val request = scheduler.request(to = 3, current = 2, total = 0)
        assertEquals(0, request.from)
        assertEquals(0, request.to)
        assertFalse(request.animated)
    }

    @Test
    fun `negative total clamps both to zero`() {
        val request = scheduler.request(to = 3, current = 2, total = -4)
        assertEquals(0, request.from)
        assertEquals(0, request.to)
    }

    // —— 连点合并 ——

    @Test
    fun `coalesce empty list returns null`() {
        assertNull(scheduler.coalesce(emptyList()))
    }

    @Test
    fun `coalesce single request keeps it`() {
        val single = scheduler.request(to = 1, current = 0, total = 10)
        assertEquals(single, scheduler.coalesce(listOf(single)))
    }

    @Test
    fun `coalesce burst keeps only last request`() {
        val first = scheduler.request(to = 1, current = 0, total = 10)
        val second = scheduler.request(to = 2, current = 1, total = 10)
        val third = scheduler.request(to = 3, current = 2, total = 10)
        assertEquals(third, scheduler.coalesce(listOf(first, second, third)))
    }

    // —— 守卫 ——

    @Test
    fun `guard allows in range different page`() {
        assertTrue(guard.canTurn(total = 10, current = 2, to = 5))
    }

    @Test
    fun `guard rejects upper out of range`() {
        assertFalse(guard.canTurn(total = 10, current = 2, to = 10))
    }

    @Test
    fun `guard rejects lower out of range`() {
        assertFalse(guard.canTurn(total = 10, current = 2, to = -1))
    }

    @Test
    fun `guard rejects same page`() {
        assertFalse(guard.canTurn(total = 10, current = 4, to = 4))
    }

    @Test
    fun `guard rejects empty catalog`() {
        assertFalse(guard.canTurn(total = 0, current = 0, to = 1))
    }

    @Test
    fun `same page comparison`() {
        assertTrue(guard.isSamePage(7, 7))
        assertFalse(guard.isSamePage(7, 8))
    }

    // —— 方向 ——

    @Test
    fun `direction derives from page delta`() {
        assertEquals(TurnDirection.Prev, TurnDirection.of(-3))
        assertEquals(TurnDirection.Next, TurnDirection.of(1))
        assertEquals(TurnDirection.None, TurnDirection.of(0))
    }
}
