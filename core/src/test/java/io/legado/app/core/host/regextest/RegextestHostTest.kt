package io.legado.app.core.host.regextest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 规则试跑单测：逐条对照派单判据，断言均为具体值——改坏命中统计即变红。
 */
class RegextestHostTest {

    private fun host() = RegextestHost()

    @Test
    fun `single hit counts one and keeps span`() {
        val h = host()
        val r = h.run("春风", "春风拂面", 100L)
        assertEquals(1, r.hitCount)
        assertEquals(TestSpan(0, 2), r.firstSpan)
        assertFalse(r.wholeMatch)
        assertEquals(TestMark.OK, r.mark)
        assertEquals(TestStage.Ready, h.stage())
    }

    @Test
    fun `multiple hits counted non overlapping`() {
        val h = host()
        val r = h.run("春风", "春风春风春风", 100L)
        assertEquals(3, r.hitCount)
        assertEquals(TestSpan(0, 2), r.firstSpan)
    }

    @Test
    fun `whole sample matched marked degraded`() {
        val h = host()
        val r = h.run("\\w+", "abc123", 100L)
        assertTrue(r.wholeMatch)
        assertEquals(TestMark.WHOLE, r.mark)
        assertEquals(TestStage.Degraded, h.stage())
    }

    @Test
    fun `partial hit is not whole match`() {
        val h = host()
        val r = h.run("abc", "Xabc", 100L)
        assertFalse(r.wholeMatch)
        assertEquals(TestMark.OK, r.mark)
    }

    @Test
    fun `no hit lands empty stage`() {
        val h = host()
        val r = h.run("雨", "春风拂面", 100L)
        assertEquals(0, r.hitCount)
        assertEquals(TestSpan(0, 0), r.firstSpan)
        assertEquals(TestMark.NO_HIT, r.mark)
        assertEquals(TestStage.Empty, h.stage())
    }

    @Test
    fun `empty sample yields empty`() {
        val h = host()
        val r = h.run("春风", "", 100L)
        assertEquals(TestMark.EMPTY, r.mark)
        assertEquals(TestStage.Empty, h.stage())
    }

    @Test
    fun `empty pattern yields empty`() {
        val h = host()
        val r = h.run("", "春风拂面", 100L)
        assertEquals(TestMark.EMPTY, r.mark)
        assertEquals(0, r.hitCount)
    }

    @Test
    fun `syntax error lands failed`() {
        val h = host()
        val r = h.run("[未闭合分组", "春风拂面", 100L)
        assertEquals(TestMark.FAILED, r.mark)
        assertEquals(TestStage.Failed, h.stage())
        assertEquals(0, r.hitCount)
    }

    @Test
    fun `first hit span points to earliest occurrence`() {
        val h = host()
        val r = h.run("ab", "ab春ab", 100L)
        assertEquals(2, r.hitCount)
        assertEquals(TestSpan(0, 2), r.firstSpan)
    }

    @Test
    fun `chinese match span measures characters`() {
        val h = host()
        val r = h.run("月朗", "风清月朗", 100L)
        assertEquals(TestSpan(2, 4), r.firstSpan)
    }

    @Test
    fun `digits match whole sample`() {
        val h = host()
        val r = h.run("\\d+", "123", 100L)
        assertTrue(r.wholeMatch)
        assertEquals(1, r.hitCount)
    }

    @Test
    fun `stats accumulate hit nohit and failed`() {
        val h = host()
        h.run("春风", "春风拂面", 100L)
        h.run("雨", "春风拂面", 100L)
        h.run("[", "春风拂面", 100L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap["runs"])
        assertEquals(1, snap["hits"])
        assertEquals(1, snap["noHit"])
        assertEquals(1, snap["failed"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.run("春风", "春风拂面", 100L)
        h.accept(TestEvent.Reset)
        assertEquals(TestStage.Empty, h.stage())
        assertEquals(0, h.state().hitCount)
    }
}
