package io.legado.app.core.host.omenread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象识别单测：正例（命中偏移 / 类别 / 可信度）/ 边界（空段、无词、词在段尾）/
 * 非法（词表缺失、复位）三类齐，断言均为具体值。
 */
class OmenreadHostTest {

    private fun analyze(text: String, nowMs: Long = 1796619104000L): OmenreadHost {
        val h = OmenreadHost()
        h.dispatch(OmenreadEvent.Analyze(text, nowMs))
        return h
    }

    @Test
    fun `single hit keeps offset category and base score`() {
        val h = analyze("夜见彗星于东")
        assertEquals(ReadStage.Ready, h.stage)
        assertEquals(1, h.state.hitCount)
        val hit = h.state.hits.first()
        assertEquals("彗星", hit.lemma)
        assertEquals("彗孛", hit.category)
        assertEquals(2, hit.startOffset)
        assertEquals(4, hit.endOffset)
        assertEquals(90, hit.confidence)
    }

    @Test
    fun `two hits keep document order`() {
        val h = analyze("流星起东南，云气蔽天")
        assertEquals(2, h.state.hitCount)
        assertEquals(0, h.state.hits[0].startOffset)
        assertEquals("流星", h.state.hits[0].lemma)
        assertEquals(6, h.state.hits[1].startOffset)
        assertEquals("云气", h.state.hits[1].lemma)
    }

    @Test
    fun `context char after hit adds bonus to confidence`() {
        val h = analyze("彗星见")
        assertEquals(95, h.state.hits.first().confidence)
    }

    @Test
    fun `overlapping hit drops later one and degrades`() {
        val h = analyze("妖星孛于夜")
        assertEquals(ReadStage.Degraded, h.stage)
        assertEquals(1, h.state.hitCount)
        assertEquals("妖星", h.state.hits.first().lemma)
        assertEquals(1, h.stats.overlapDroppedCount)
    }

    @Test
    fun `empty paragraph settles empty`() {
        val h = analyze("")
        assertEquals(ReadStage.Empty, h.stage)
        assertTrue(h.state.hits.isEmpty())
        assertEquals("段落为空", h.reason)
    }

    @Test
    fun `paragraph without omen word settles empty`() {
        val h = analyze("清风徐来水波不兴")
        assertEquals(ReadStage.Empty, h.stage)
        assertEquals(0, h.state.hitCount)
    }

    @Test
    fun `keyword at text tail keeps tail offset`() {
        val h = analyze("观流星")
        val hit = h.state.hits.first()
        assertEquals(1, hit.startOffset)
        assertEquals(3, hit.endOffset)
    }

    @Test
    fun `lexicon missing fails with reason`() {
        val h = OmenreadHost()
        h.dispatch(OmenreadEvent.LexiconMissing("词表断了"))
        assertEquals(ReadStage.Failed, h.stage)
        assertEquals("词表断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears hits back to empty`() {
        val h = analyze("彗星见，流星出")
        h.dispatch(OmenreadEvent.Reset)
        assertEquals(ReadStage.Empty, h.stage)
        assertTrue(h.state.hits.isEmpty())
        assertEquals(0, h.state.hitCount)
    }

    @Test
    fun `high base score plus bonus clamps at one hundred`() {
        val h = analyze("日食见")
        assertEquals(100, h.state.hits.first().confidence)
    }

    @Test
    fun `scored count keeps only confident hits`() {
        val h = analyze("云气旁起，彗星见")
        assertEquals(2, h.state.hitCount)
        assertEquals(1, h.state.scoredCount)
    }

    @Test
    fun `analyzed at retains now ms`() {
        val h = analyze("彗星", 4242L)
        assertEquals(4242L, h.state.analyzedAt)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = analyze("彗星见")
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["hitCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
        assertFalse(snap.values.any { it < 0 })
        val empty = OmenreadStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `last mark and reason track stage`() {
        val ready = analyze("彗星")
        assertEquals(ReadMark.PLAIN, ready.lastMark)
        assertEquals("", ready.reason)

        val degraded = analyze("妖星孛于夜")
        assertEquals(ReadMark.DEGRADED, degraded.lastMark)

        val failed = OmenreadHost()
        failed.dispatch(OmenreadEvent.LexiconMissing("词表断了"))
        assertEquals(ReadMark.INVALID, failed.lastMark)
        assertEquals("词表断了", failed.reason)
    }

    @Test
    fun `event total accumulates and zero branches stay zero`() {
        val h = analyze("彗星")
        h.dispatch(OmenreadEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["unknownCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
    }
}
