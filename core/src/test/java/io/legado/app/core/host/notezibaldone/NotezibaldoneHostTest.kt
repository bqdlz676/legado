package io.legado.app.core.host.notezibaldone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** notezibaldone 归档纯 JVM 单测；断言均为具体值，时钟由事件入参携带。 */
class NotezibaldoneHostTest {

    private fun pile(id: String, topic: String, vararg kw: String) =
        PileSpec(id = id, topic = topic, keywords = kw.toList())

    private fun note(id: String, text: String, atMs: Long = 100L) =
        BaldoneNote(id = id, text = text, atMs = atMs)

    private fun seededHost(): NotezibaldoneHost {
        val host = NotezibaldoneHost()
        host.accept(
            BaldoneEvent.DataReady(
                listOf(pile("p1", "山水", "山", "水"), pile("p2", "兵法", "兵法", "阵")),
            ),
        )
        return host
    }

    @Test
    fun `single keyword hit lands on matching pile`() {
        val host = seededHost()
        val result = host.accept(BaldoneEvent.Classify(note("n1", "山水清幽见远山")))
        assertEquals(BaldoneMark.Ok, result.mark)
        assertEquals("p1", result.state.assignment.pileId)
        assertEquals(2, result.state.assignment.score)
        assertFalse(result.state.assignment.tieResolved)
        assertEquals(BaldoneStage.Ready, result.state.stage)
    }

    @Test
    fun `higher keyword count wins`() {
        val host = seededHost()
        val result = host.accept(BaldoneEvent.Classify(note("n1", "山水之间偶论兵法")))
        assertEquals("p1", result.state.assignment.pileId)
        assertEquals(2, result.state.assignment.score)
    }

    @Test
    fun `tie broken by most recently used`() {
        val host = NotezibaldoneHost()
        host.accept(BaldoneEvent.DataReady(listOf(pile("a", "秋", "秋"), pile("b", "冬", "秋"))))
        host.accept(BaldoneEvent.Touch("b", 500L))
        host.accept(BaldoneEvent.Touch("a", 100L))
        val result = host.accept(BaldoneEvent.Classify(note("n1", "秋风起")))
        assertEquals(BaldoneMark.Tie, result.mark)
        assertEquals("b", result.state.assignment.pileId)
        assertTrue(result.state.assignment.tieResolved)
    }

    @Test
    fun `tie without usage falls back to source order`() {
        val host = NotezibaldoneHost()
        host.accept(BaldoneEvent.DataReady(listOf(pile("a", "秋", "秋"), pile("b", "冬", "秋"))))
        val result = host.accept(BaldoneEvent.Classify(note("n1", "秋风起")))
        assertEquals("a", result.state.assignment.pileId)
        assertTrue(result.state.assignment.tieResolved)
    }

    @Test
    fun `zero hit degrades to most recently used pile`() {
        val host = seededHost()
        host.accept(BaldoneEvent.Touch("p2", 300L))
        val result = host.accept(BaldoneEvent.Classify(note("n1", "日月星辰无关辞")))
        assertEquals(BaldoneMark.ZeroHit, result.mark)
        assertEquals(BaldoneStage.Degraded, result.state.stage)
        assertEquals("p2", result.state.assignment.pileId)
        assertEquals(0, result.state.assignment.score)
    }

    @Test
    fun `blank note text is invalid failed`() {
        val host = seededHost()
        val blank = host.accept(BaldoneEvent.Classify(note("n1", "   ")))
        assertEquals(BaldoneMark.Invalid, blank.mark)
        assertEquals(BaldoneStage.Failed, blank.state.stage)
        assertEquals("", blank.state.assignment.pileId)
    }

    @Test
    fun `empty source classify returns empty source`() {
        val host = NotezibaldoneHost()
        host.accept(BaldoneEvent.DataReady(emptyList()))
        val result = host.accept(BaldoneEvent.Classify(note("n1", "山水")))
        assertEquals(BaldoneMark.EmptySource, result.mark)
        assertEquals(BaldoneStage.Empty, result.state.stage)
        assertEquals("", result.state.assignment.pileId)
    }

    @Test
    fun `match is case insensitive`() {
        val host = NotezibaldoneHost()
        host.accept(BaldoneEvent.DataReady(listOf(pile("e", "月相", "Moon"))))
        val result = host.accept(BaldoneEvent.Classify(note("n1", "a moonlight note")))
        assertEquals("e", result.state.assignment.pileId)
        assertEquals(1, result.state.assignment.score)
    }

    @Test
    fun `duplicate keyword counted once`() {
        val host = NotezibaldoneHost()
        host.accept(BaldoneEvent.DataReady(listOf(pile("a", "山", "山", "山"))))
        val result = host.accept(BaldoneEvent.Classify(note("n1", "山外青山")))
        assertEquals(1, result.state.assignment.score)
    }

    @Test
    fun `snapshot is immutable against later classify`() {
        val host = seededHost()
        val snap = host.state()
        assertEquals(2, snap.piles.size)
        host.accept(BaldoneEvent.DataReady(listOf(pile("x", "杂", "杂"))))
        assertEquals(2, snap.piles.size)
        assertEquals(1, host.state().piles.size)
    }

    @Test
    fun `stats bucket counts`() {
        val host = seededHost()
        host.accept(BaldoneEvent.Classify(note("n1", "山水")))
        host.accept(BaldoneEvent.DataReady(listOf(pile("a", "秋", "秋"), pile("b", "冬", "秋"))))
        host.accept(BaldoneEvent.Classify(note("n2", "秋风")))
        host.accept(BaldoneEvent.Classify(note("n3", "无关")))
        host.accept(BaldoneEvent.Classify(note("n4", "  ")))
        val s = host.stats().snapshot()
        assertEquals(3, s["classified"])
        // why：n3「无关」双堆零命中、候选并列 2 件，按 candidates.size>1 同样记 tie（NotezibaldoneHost.kt L60、L63-65），故 tieResolved=2；旧值为旧主件行为。
        assertEquals(2, s["tieResolved"])
        assertEquals(1, s["zeroHit"])
        assertEquals(1, s["invalid"])
    }

    @Test
    fun `reset returns to empty`() {
        val host = seededHost()
        host.accept(BaldoneEvent.Classify(note("n1", "山水")))
        host.accept(BaldoneEvent.Reset)
        assertEquals(BaldoneStage.Empty, host.state().stage)
        assertTrue(host.state().piles.isEmpty())
    }
}
