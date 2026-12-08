package io.legado.app.core.host.jumpcalc

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 跳转计算单测：逐条对照派单判据，断言章节号与章内偏移均为具体值——
 * 改坏均分公式或钳位口径即变红。
 */
class JumpcalcHostTest {

    private fun host() = JumpcalcHost()

    @Test
    fun `slider zero lands first chapter offset zero`() {
        val h = host()
        val s = h.compute(0, 10, 1L)
        assertEquals(1, s.targetChapter)
        assertEquals(0, s.chapterOffset)
        assertEquals(CalcStage.Ready, h.stage())
    }

    @Test
    fun `slider thousand lands last chapter offset capped`() {
        val h = host()
        val s = h.compute(1000, 10, 1L)
        assertEquals(10, s.targetChapter)
        assertEquals(999, s.chapterOffset)
    }

    @Test
    fun `middle slider lands chapter six segment start`() {
        val h = host()
        val s = h.compute(500, 10, 1L)
        assertEquals(6, s.targetChapter)
        assertEquals(0, s.chapterOffset)
    }

    @Test
    fun `slider five fifty carries within chapter offset`() {
        val h = host()
        val s = h.compute(550, 10, 1L)
        assertEquals(6, s.targetChapter)
        assertEquals(500, s.chapterOffset)
    }

    @Test
    fun `single chapter keeps slider as offset`() {
        val h = host()
        val s = h.compute(300, 1, 1L)
        assertEquals(1, s.targetChapter)
        assertEquals(300, s.chapterOffset)
    }

    @Test
    fun `negative slider clamped to zero and degraded`() {
        val h = host()
        val s = h.compute(-5, 10, 1L)
        assertEquals(0, s.slider)
        assertEquals(1, s.targetChapter)
        assertEquals(CalcStage.Degraded, h.stage())
        assertEquals(1L, h.stats().snapshot()["clamped"])
    }

    @Test
    fun `slider over thousand clamped to thousand`() {
        val h = host()
        val s = h.compute(1200, 10, 1L)
        assertEquals(1000, s.slider)
        assertEquals(CalcStage.Degraded, h.stage())
    }

    @Test
    fun `zero chapters rejected as failed`() {
        val h = host()
        val s = h.compute(300, 0, 1L)
        assertEquals("total chapters invalid", s.reason)
        assertEquals(CalcStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative chapters rejected as failed`() {
        val h = host()
        h.compute(300, -2, 1L)
        assertEquals(CalcStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.compute(200, 5, 1L)
        h.accept(CalcEvent.Reset)
        assertEquals(CalcStage.Empty, h.stage())
    }

    @Test
    fun `stats count computed and record stamp`() {
        val h = host()
        h.compute(100, 5, 1700000000001L)
        h.compute(200, 5, 1700000000002L)
        val snap = h.stats().snapshot()
        assertEquals(2L, snap["computed"])
        assertEquals(1700000000002L, snap["lastStamp"])
    }

    @Test
    fun `slider one hundred lands second chapter segment start`() {
        val h = host()
        val s = h.compute(100, 10, 1L)
        assertEquals(2, s.targetChapter)
        assertEquals(0, s.chapterOffset)
    }

    @Test
    fun `arbitrary slider chapter and offset stay in range`() {
        val h = host()
        val s = h.compute(777, 10, 1L)
        assertEquals(8, s.targetChapter)
        assertEquals(770, s.chapterOffset)
    }
}
