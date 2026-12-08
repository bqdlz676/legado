package io.legado.app.core.host.dotblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三态空态归类单测：逐条对照派单判据，断言三类空态的文案键、建议与优先级均为具体值——
 * 改坏归类顺序或键名即变红。
 */
class DotblankHostTest {

    private fun host() = DotblankHost()

    @Test
    fun `ready signals have empty copy`() {
        val h = host()
        val s = h.classify(30, 10, 30, 1L)
        assertEquals(BlankKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `zero pitch returns no pitch state`() {
        val h = host()
        val s = h.classify(0, 10, 30, 1L)
        assertEquals(BlankKind.NoPitch, s.kind)
        assertEquals("dotblank.no.pitch", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `zero diameter returns bad diameter state`() {
        val h = host()
        val s = h.classify(30, 0, 30, 1L)
        assertEquals(BlankKind.BadDiameter, s.kind)
        assertEquals("dotblank.bad.diameter", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `zero depth returns no depth state`() {
        val h = host()
        val s = h.classify(30, 10, 0, 1L)
        assertEquals(BlankKind.NoDepth, s.kind)
        assertEquals("dotblank.no.depth", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `pitch wins over diameter and depth`() {
        val h = host()
        val s = h.classify(0, 0, 0, 1L)
        assertEquals(BlankKind.NoPitch, s.kind)
        assertEquals("dotblank.no.pitch", s.copyKey)
    }

    @Test
    fun `bad diameter wins over no depth`() {
        val h = host()
        val s = h.classify(30, 0, 0, 1L)
        assertEquals(BlankKind.BadDiameter, s.kind)
        assertEquals("dotblank.bad.diameter", s.copyKey)
    }

    @Test
    fun `negative pitch rejected`() {
        val h = host()
        val s = h.classify(-1, 10, 30, 1L)
        assertEquals("blank parameter invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative diameter rejected`() {
        val h = host()
        val s = h.classify(30, -2, 30, 1L)
        assertEquals("blank parameter invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `negative depth rejected`() {
        val h = host()
        val s = h.classify(30, 10, -3, 1L)
        assertEquals("blank parameter invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `no pitch suggestion concrete`() {
        val h = host()
        val s = h.classify(0, 10, 30, 1L)
        assertEquals("点距为 0：补定点距后再生成点阵", s.suggestion)
    }

    @Test
    fun `bad diameter suggestion concrete`() {
        val h = host()
        val s = h.classify(30, 0, 30, 1L)
        assertEquals("点径非法：补正点径后再压印", s.suggestion)
    }

    @Test
    fun `no depth suggestion concrete`() {
        val h = host()
        val s = h.classify(30, 10, 0, 1L)
        assertEquals("压深为 0：补足压深后再判断凹陷", s.suggestion)
    }

    @Test
    fun `invalid wins over empty`() {
        val h = host()
        val s = h.classify(-1, 0, 0, 1L)
        assertEquals("blank parameter invalid", s.reason)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.classify(30, 10, 30, 1L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `ready again after bad input`() {
        val h = host()
        h.classify(-1, 10, 30, 1L)
        val s = h.classify(30, 10, 30, 1L)
        assertEquals(BlankKind.None, s.kind)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.classify(30, 10, 30, 1700000000001L)
        h.classify(0, 10, 30, 1700000000002L)
        h.classify(30, 0, 30, 1700000000003L)
        h.classify(30, 10, 0, 1700000000004L)
        h.classify(-1, 10, 30, 1700000000005L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（DotblankStats:32）
        assertEquals(5L, snap["gauges"])
        assertEquals(1L, snap["noPitch"])
        assertEquals(1L, snap["badDiameter"])
        assertEquals(1L, snap["noDepth"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1700000000005L, snap["lastStamp"])
    }

    @Test
    fun `snapshot carries all six stat keys and fresh baseline zero`() {
        val h = host()
        h.classify(30, 10, 30, 1L)
        val snap = h.stats().snapshot()
        assertEquals(
            setOf("gauges", "noPitch", "badDiameter", "noDepth", "invalid", "lastStamp"),
            snap.keys,
        )
        val fresh = host().stats().snapshot()
        assertTrue(fresh.values.all { it == 0L })
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.classify(-1, 10, 30, 1L)
        h.accept(BlankEvent.Reset)
        assertEquals(1, h.stats().invalid)
        assertEquals(1, h.stats().gauges)
    }
}
