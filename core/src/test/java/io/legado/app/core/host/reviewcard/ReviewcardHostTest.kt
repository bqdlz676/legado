package io.legado.app.core.host.reviewcard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 短评卡片装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯内存状态，不读系统时钟、不触碰持久化。
 */
class ReviewcardHostTest {

    private val nowMs: Long = 1_700_000_000_000L

    @Test
    fun `fresh host starts empty`() {
        val h = ReviewcardHost()
        assertEquals(ReviewcardStage.Empty, h.stage)
        assertTrue(h.state.isEmpty())
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `plain assemble keeps full text score and minutes`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-1", "砚农", "开篇沉稳，伏笔细密。", 5, 30, nowMs))
        assertEquals(ReviewcardStage.Ready, h.stage)
        assertEquals(1, h.state.size)
        val c = h.state[0]
        assertEquals("rk-1", c.reviewKey)
        assertEquals("砚农", c.author)
        assertEquals("开篇沉稳，伏笔细密。", c.excerpt)
        assertEquals(5, c.score)
        assertEquals(30, c.readMinutes)
        assertFalse(c.truncated)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `long text is truncated with ellipsis`() {
        val h = ReviewcardHost()
        val longText = "砚".repeat(70)
        h.dispatch(ReviewcardEvent.Assemble("rk-2", "砚农", longText, 4, 12, nowMs))
        val c = h.state[0]
        assertEquals(60, c.excerpt.length)
        assertTrue(c.excerpt.endsWith("…"))
        assertTrue(c.truncated)
        assertEquals(CardMark.TRUNCATED, h.lastMark)
        assertEquals(1, h.stats.truncatedCount)
        assertEquals(ReviewcardStage.Degraded, h.stage)
    }

    @Test
    fun `text at exact limit is not truncated`() {
        val h = ReviewcardHost()
        val exact = "砚".repeat(60)
        h.dispatch(ReviewcardEvent.Assemble("rk-3", "砚农", exact, 4, 12, nowMs))
        val c = h.state[0]
        assertEquals(60, c.excerpt.length)
        assertFalse(c.truncated)
        assertEquals(0, h.stats.truncatedCount)
    }

    @Test
    fun `negative score clamps to one and invalid`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-4", "砚农", "评注尚可。", -3, 20, nowMs))
        assertEquals(1, h.state[0].score)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CardMark.INVALID, h.lastMark)
        assertEquals(ReviewcardStage.Degraded, h.stage)
    }

    @Test
    fun `score above five clamps to five and capped`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-5", "砚农", "评价甚高。", 9, 20, nowMs))
        assertEquals(5, h.state[0].score)
        assertEquals(1, h.stats.cappedCount)
        assertEquals(CardMark.CAPPED, h.lastMark)
    }

    @Test
    fun `negative minutes clamps to zero and invalid`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-6", "砚农", "速读一过。", 3, -8, nowMs))
        assertEquals(0, h.state[0].readMinutes)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `minutes over cap clamps to max minutes`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-7", "砚农", "反复品读。", 5, 5_000, nowMs))
        assertEquals(1_440, h.state[0].readMinutes)
        assertEquals(1, h.stats.cappedCount)
    }

    @Test
    fun `blank review key is rejected and sequence keeps old`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-8", "砚农", "首条短评。", 4, 10, nowMs))
        h.dispatch(ReviewcardEvent.Assemble("  ", "砚农", "次条短评。", 4, 10, nowMs))
        assertEquals(1, h.state.size)
        assertEquals(CardMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("rk-8", h.state[0].reviewKey)
    }

    @Test
    fun `blank text is rejected`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-9", "砚农", "   ", 4, 10, nowMs))
        assertTrue(h.state.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReviewcardStage.Empty, h.stage)
    }

    @Test
    fun `blank author falls back to anonymous`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-10", "  ", "无署名短评。", 3, 5, nowMs))
        assertEquals(CardItem.ANONYMOUS, h.state[0].author)
    }

    @Test
    fun `sequence preserves assembly order`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-a", "甲", "第一条。", 4, 5, nowMs))
        h.dispatch(ReviewcardEvent.Assemble("rk-b", "乙", "第二条。", 3, 6, nowMs))
        h.dispatch(ReviewcardEvent.Assemble("rk-c", "丙", "第三条。", 5, 7, nowMs))
        assertEquals(listOf("rk-a", "rk-b", "rk-c"), h.state.map { it.reviewKey })
    }

    @Test
    fun `retire removes matching card and counts retired`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-11", "砚农", "待撤回。", 4, 9, nowMs))
        h.dispatch(ReviewcardEvent.Retire("rk-11"))
        assertTrue(h.state.isEmpty())
        assertEquals(1, h.stats.retiredCount)
        assertEquals(CardMark.RETIRED, h.lastMark)
    }

    @Test
    fun `retire unknown key is rejected`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-12", "砚农", "保留在列。", 4, 9, nowMs))
        h.dispatch(ReviewcardEvent.Retire("rk-xx"))
        assertEquals(1, h.state.size)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CardMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears sequence but keeps cumulative stats`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-13", "砚农", "将被清空。", 4, 9, nowMs))
        h.dispatch(ReviewcardEvent.Reset)
        assertTrue(h.state.isEmpty())
        assertEquals(ReviewcardStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `degraded stage persists after later plain assemble`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-14", "砚农", "非法首条。", -1, 9, nowMs))
        h.dispatch(ReviewcardEvent.Assemble("rk-15", "砚农", "正常次条。", 4, 9, nowMs))
        assertEquals(ReviewcardStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-16", "砚农", "快照校验。", 4, 9, nowMs))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["cappedCount"])
        assertFalse(h.stats.snapshot().isEmpty())
    }

    @Test
    fun `lower boundary score one and minutes zero stay plain`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-17", "砚农", "下限等号。", 1, 0, nowMs))
        val c = h.state[0]
        assertEquals(1, c.score)
        assertEquals(0, c.readMinutes)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(CardMark.PLAIN, h.lastMark)
    }

    @Test
    fun `minutes at max boundary is not capped`() {
        val h = ReviewcardHost()
        h.dispatch(ReviewcardEvent.Assemble("rk-18", "砚农", "上限等号。", 4, CardItem.MAX_MIN, nowMs))
        assertEquals(CardItem.MAX_MIN, h.state[0].readMinutes)
        assertEquals(0, h.stats.cappedCount)
    }
}
