package io.legado.app.core.host.dictwordcard

import io.legado.app.core.host.dictwordcard.DictWordCardEvent
import io.legado.app.core.host.dictwordcard.DictWordCardHost
import io.legado.app.core.host.dictwordcard.DictWordCardMark
import io.legado.app.core.host.dictwordcard.DictWordCardStage
import io.legado.app.core.host.dictwordcard.DictWordCardStats
import io.legado.app.core.host.dictwordcard.WordCard
import io.legado.app.core.host.dictwordcard.WordSense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 词条卡片状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DictWordCardHostTest {

    private fun makeCard(phonetic: String?, senses: List<WordSense>): WordCard =
        WordCard(word = "run", phonetic = phonetic, senses = senses, source = "test")

    @Test
    fun `fresh host starts empty with empty phonetic display`() {
        val h = DictWordCardHost()
        assertEquals(DictWordCardStage.Empty, h.stage)
        assertNull(h.state.card)
        assertEquals("", h.phoneticDisplay())
    }

    @Test
    fun `load ready card keeps card and lands ready`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard("rʌn", listOf(WordSense("n.", "跑")))))
        assertEquals(DictWordCardStage.Ready, h.stage)
        assertEquals("run", h.state.card?.word)
    }

    @Test
    fun `null phonetic counts null phonetic and displays empty string`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard(null, listOf(WordSense("n.", "跑")))))
        assertEquals(1, h.stats.nullPhoneticCount)
        assertEquals("", h.phoneticDisplay())
        assertEquals(DictWordCardMark.NULL_PHONETIC, h.lastMark)
    }

    @Test
    fun `senses sorted by pos alphabetically`() {
        val h = DictWordCardHost()
        h.dispatch(
            DictWordCardEvent.Load(
                makeCard("rʌn", listOf(WordSense("v.", "奔跑"), WordSense("n.", "赛程")))
            )
        )
        assertEquals(listOf("n.", "v."), h.state.card?.senses?.map { it.pos })
        assertEquals(1, h.stats.orderedCount)
        assertEquals(DictWordCardMark.ORDERED, h.lastMark)
    }

    @Test
    fun `same pos keeps original input order`() {
        val h = DictWordCardHost()
        h.dispatch(
            DictWordCardEvent.Load(
                makeCard("rʌn", listOf(WordSense("n.", "义甲"), WordSense("n.", "义乙")))
            )
        )
        assertEquals(listOf("义甲", "义乙"), h.state.card?.senses?.map { it.meaning })
    }

    @Test
    fun `blank meaning senses are dropped and counted`() {
        val h = DictWordCardHost()
        h.dispatch(
            DictWordCardEvent.Load(
                makeCard(
                    "rʌn",
                    listOf(WordSense("n.", "奔跑"), WordSense("v.", "   "), WordSense("adj.", ""))
                )
            )
        )
        assertEquals(1, h.state.card?.senses?.size)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(DictWordCardMark.DROPPED, h.lastMark)
    }

    @Test
    fun `toggle star on null card is rejected`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.ToggleStar)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(DictWordCardMark.REJECTED, h.lastMark)
        assertFalse(h.state.star)
    }

    @Test
    fun `toggle star toggles when card present`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard("rʌn", listOf(WordSense("n.", "跑")))))
        h.dispatch(DictWordCardEvent.ToggleStar)
        assertTrue(h.state.star)
        h.dispatch(DictWordCardEvent.ToggleStar)
        assertFalse(h.state.star)
    }

    @Test
    fun `toggle expand is noop when senses at most two`() {
        val h = DictWordCardHost()
        h.dispatch(
            DictWordCardEvent.Load(
                makeCard("rʌn", listOf(WordSense("n.", "跑"), WordSense("v.", "经营")))
            )
        )
        h.dispatch(DictWordCardEvent.ToggleExpand)
        assertEquals(1, h.stats.noopCount)
        assertEquals(DictWordCardMark.NOOP, h.lastMark)
        assertFalse(h.state.expanded)
    }

    @Test
    fun `toggle expand toggles when senses above two`() {
        val h = DictWordCardHost()
        h.dispatch(
            DictWordCardEvent.Load(
                makeCard(
                    "rʌn",
                    listOf(WordSense("n.", "跑"), WordSense("v.", "经营"), WordSense("adj.", "连续的"))
                )
            )
        )
        h.dispatch(DictWordCardEvent.ToggleExpand)
        assertTrue(h.state.expanded)
        h.dispatch(DictWordCardEvent.ToggleExpand)
        assertFalse(h.state.expanded)
    }

    @Test
    fun `clear removes card and resets flags`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard("rʌn", listOf(WordSense("n.", "跑")))))
        h.dispatch(DictWordCardEvent.ToggleStar)
        h.dispatch(DictWordCardEvent.Clear)
        assertNull(h.state.card)
        assertFalse(h.state.expanded)
        assertFalse(h.state.star)
        assertEquals(DictWordCardStage.Empty, h.stage)
    }

    @Test
    fun `reset removes card but keeps accumulated stats`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard(null, listOf(WordSense("n.", "跑")))))
        h.dispatch(DictWordCardEvent.Reset)
        assertNull(h.state.card)
        assertEquals(1, h.stats.nullPhoneticCount)
        assertEquals(DictWordCardStage.Empty, h.stage)
    }

    @Test
    fun `card with dropped or null phonetic lands degraded`() {
        val h = DictWordCardHost()
        h.dispatch(
            DictWordCardEvent.Load(
                makeCard(null, listOf(WordSense("n.", "跑"), WordSense("v.", "")))
            )
        )
        assertEquals(DictWordCardStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys and empty companion is all zero`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard("rʌn", listOf(WordSense("n.", "跑")))))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        val empty = DictWordCardStats.Empty.snapshot()
        assertEquals(0, empty["eventTotal"])
        assertEquals(0, empty["rejectedCount"])
        assertEquals(0, empty["droppedCount"])
        assertEquals(0, empty["nullPhoneticCount"])
        assertEquals(0, empty["noopCount"])
        assertEquals(0, empty["orderedCount"])
    }

    @Test
    fun `toggle expand on null card is rejected`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.ToggleExpand)
        assertEquals(DictWordCardMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertFalse(h.state.expanded)
    }

    @Test
    fun `event total counts every dispatch`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard("rʌn", listOf(WordSense("n.", "跑")))))
        h.dispatch(DictWordCardEvent.ToggleStar)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot carries all six stat keys`() {
        val h = DictWordCardHost()
        h.dispatch(DictWordCardEvent.Load(makeCard("rʌn", listOf(WordSense("n.", "跑")))))
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "droppedCount", "nullPhoneticCount", "noopCount", "orderedCount"),
            snap.keys,
        )
    }
}
