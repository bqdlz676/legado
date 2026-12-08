package io.legado.app.core.host.regexpick

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 候选打分单测：逐条对照派单判据，断言得分、榜单顺序与状态均为具体值。
 */
class RegexpickHostTest {

    private fun host() = RegexpickHost()

    private val sample = "春风又春风，春风拂面"

    private fun rule(id: String, pattern: String) = PickRule(id = id, pattern = pattern)

    @Test
    fun `rule with more hits wins`() {
        val h = host()
        val r = h.rank(
            listOf(rule("b", "拂面"), rule("a", "春风")),
            sample,
            100L,
        )
        assertEquals("a", r.best.id)
        assertEquals(PickMark.OK, r.mark)
        assertEquals(PickStage.Ready, h.stage())
    }

    @Test
    fun `ranked list ordered by score descending`() {
        val h = host()
        val r = h.rank(
            listOf(rule("c", "雨"), rule("a", "春风"), rule("b", "拂面")),
            sample,
            100L,
        )
        assertEquals(listOf("a", "b", "c"), r.ranked.map { it.id })
    }

    @Test
    fun `all miss lands empty`() {
        val h = host()
        val r = h.rank(listOf(rule("x", "雨")), sample, 100L)
        assertEquals(PickMark.ALL_MISS, r.mark)
        assertEquals(PickStage.Empty, h.stage())
        assertEquals(0, r.best.score)
    }

    @Test
    fun `invalid candidate excluded but valid still wins`() {
        val h = host()
        val r = h.rank(listOf(rule("bad", "[未闭合"), rule("a", "春风")), sample, 100L)
        assertEquals("a", r.best.id)
        assertEquals(PickStage.Degraded, h.stage())
    }

    @Test
    fun `all invalid candidates land failed`() {
        val h = host()
        val r = h.rank(listOf(rule("x", "["), rule("y", "(")), sample, 100L)
        assertEquals(PickMark.INVALID, r.mark)
        assertEquals(PickStage.Failed, h.stage())
        assertEquals(0, r.ranked.size)
    }

    @Test
    fun `empty sample yields empty`() {
        val h = host()
        val r = h.rank(listOf(rule("a", "春风")), "", 100L)
        assertEquals(PickMark.ALL_MISS, r.mark)
        assertEquals(PickStage.Empty, h.stage())
    }

    @Test
    fun `empty rule list yields empty`() {
        val h = host()
        val r = h.rank(emptyList(), sample, 100L)
        assertEquals(PickMark.ALL_MISS, r.mark)
        assertEquals(PickStage.Empty, h.stage())
    }

    @Test
    fun `score combines hit count and total length`() {
        val h = host()
        val r = h.rank(listOf(rule("a", "春风")), sample, 100L)
        val top = r.ranked.first()
        assertEquals(3, top.hits)
        assertEquals(6, top.totalLength)
        assertEquals(3006L, top.score)
    }

    @Test
    fun `tie score keeps id ascending`() {
        val h = host()
        val r = h.rank(listOf(rule("b", "风"), rule("a", "春")), sample, 100L)
        assertEquals("a", r.ranked.first().id)
        assertEquals("b", r.ranked[1].id)
    }

    @Test
    fun `zero hit candidate sits at bottom`() {
        val h = host()
        val r = h.rank(listOf(rule("miss", "星"), rule("hit", "春风")), sample, 100L)
        assertEquals("hit", r.ranked.first().id)
        assertEquals("miss", r.ranked.last().id)
        assertEquals(0, r.ranked.last().score)
    }

    @Test
    fun `stats accumulate rankings candidates miss invalid winners`() {
        val h = host()
        h.rank(listOf(rule("a", "春风"), rule("bad", "[")), sample, 100L)
        h.rank(listOf(rule("x", "雨")), sample, 100L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap["rankings"])
        assertEquals(3, snap["candidates"])
        assertEquals(1, snap["allMiss"])
        assertEquals(1, snap["invalid"])
        assertEquals(1, snap["winners"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.rank(listOf(rule("a", "春风")), sample, 100L)
        h.accept(PickEvent.Reset)
        assertEquals(PickStage.Empty, h.stage())
        assertEquals(0, h.state().ranked.size)
    }

    @Test
    fun `single hit score sits at lower hit boundary`() {
        val h = host()
        val r = h.rank(listOf(rule("b", "b")), "abc", 100L)
        val top = r.ranked.first()
        assertEquals(1, top.hits)
        assertEquals(1, top.totalLength)
        assertEquals(1001L, top.score)
        assertEquals(PickMark.OK, r.mark)
    }

    @Test
    fun `two valid rules both retained in ranked list`() {
        val h = host()
        val r = h.rank(listOf(rule("hit", "b"), rule("miss", "x")), "abc", 100L)
        assertEquals(2, r.ranked.size)
        assertEquals(0, r.ranked.last().score)
    }
}
