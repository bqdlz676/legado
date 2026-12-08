package io.legado.app.core.host.transpair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 句对对齐单测：逐条对照派单判据，断言均为具体值——改坏切句与配对口径即变红。
 */
class TranspairHostTest {

    private fun host() = TranspairHost()

    @Test
    fun `equal sentence counts align ready`() {
        val h = host()
        val r = h.align("第一句。第二句。", "译文一。译文二。", 1000L)
        assertEquals(PairMark.OK, r.mark)
        assertEquals(2, r.report.pairedCount)
        assertEquals(2, r.report.sourceCount)
        assertEquals(2, r.report.targetCount)
        assertEquals(PairStage.Ready, h.stage())
    }

    @Test
    fun `pair keeps source and target sentence text`() {
        val h = host()
        val r = h.align("第一句。第二句。", "译文一。译文二。", 1000L)
        assertEquals("第一句。", r.report.pairs[0].source)
        assertEquals("译文一。", r.report.pairs[0].target)
        assertEquals("第二句。", r.report.pairs[1].source)
    }

    @Test
    fun `source longer leaves unpaired source list`() {
        val h = host()
        val r = h.align("第一句。第二句。", "译文一。", 1000L)
        assertEquals(PairMark.UNEQUAL, r.mark)
        assertEquals(1, r.report.pairedCount)
        assertEquals(1, r.report.unpairedSource.size)
        assertEquals(0, r.report.unpairedTarget.size)
        assertEquals("第二句。", r.report.unpairedSource[0])
        assertEquals(PairStage.Degraded, h.stage())
    }

    @Test
    fun `target longer leaves unpaired target list`() {
        val h = host()
        val r = h.align("第一句。", "译文一。译文二。", 1000L)
        assertEquals(0, r.report.unpairedSource.size)
        assertEquals(1, r.report.unpairedTarget.size)
        assertEquals("译文二。", r.report.unpairedTarget[0])
    }

    @Test
    fun `english exclamation and question mark split`() {
        val h = host()
        val r = h.align("Hello! World?", "你好！世界？", 1000L)
        assertEquals(2, r.report.sourceCount)
        assertEquals(2, r.report.targetCount)
    }

    @Test
    fun `newline splits sentences`() {
        val h = host()
        val r = h.align("甲\n乙", "译甲\n译乙", 1000L)
        assertEquals(2, r.report.sourceCount)
        assertEquals(2, r.report.targetCount)
    }

    @Test
    fun `bare punctuation yields empty report`() {
        val h = host()
        val r = h.align("。。。", "！！！", 1000L)
        assertEquals(PairMark.EMPTY, r.mark)
        assertEquals(0, r.report.sourceCount)
        assertEquals(PairStage.Empty, h.stage())
    }

    @Test
    fun `empty strings land in empty stage`() {
        val h = host()
        val r = h.align("", "", 1000L)
        assertEquals(PairMark.EMPTY, r.mark)
        assertEquals(PairStage.Empty, h.stage())
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        val r = h.align("第一句。", "译文一。", -1L)
        assertEquals(PairMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
        assertEquals(0, r.report.pairedCount)
        assertEquals(PairStage.Failed, h.stage())
    }

    @Test
    fun `trailing sentence without punctuation retained`() {
        val h = host()
        val r = h.align("甲段无标点", "译文无标点", 1000L)
        assertEquals(1, r.report.sourceCount)
        assertEquals("甲段无标点", r.report.pairs[0].source)
    }

    @Test
    fun `pair indexes follow sentence order`() {
        val h = host()
        val r = h.align("甲。乙。丙。", "译甲。译乙。译丙。", 1000L)
        assertEquals(0, r.report.pairs[0].sourceIndex)
        assertEquals(1, r.report.pairs[1].sourceIndex)
        assertEquals(2, r.report.pairs[2].targetIndex)
    }

    @Test
    fun `semicolon splits sentences`() {
        val h = host()
        val r = h.align("甲；乙", "译甲；译乙", 1000L)
        assertEquals(2, r.report.sourceCount)
    }

    @Test
    fun `stats record ready unequal empty and invalid`() {
        val h = host()
        h.align("甲。", "译甲。", 1000L)
        h.align("甲。乙。", "译甲。", 1000L)
        h.align("", "", 1000L)
        h.align("甲。", "译甲。", -5L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(4L, snap["aligns"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["unequal"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.align("甲。", "译甲。", 1000L)
        h.accept(PairEvent.Reset)
        assertEquals(PairStage.Empty, h.stage())
        assertEquals(0, h.state().report.pairedCount)
    }
}
