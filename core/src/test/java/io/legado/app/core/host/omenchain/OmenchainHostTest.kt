package io.legado.app.core.host.omenchain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 征应链单测：正例（异象配征应、顺序保留）/ 边界（空序列、连续征应）/
 * 非法（源缺失、复位、未知角色）三类齐，断言均为具体值。
 */
class OmenchainHostTest {

    private fun hostWith(vararg segments: ChainSegment): OmenchainHost {
        val h = OmenchainHost()
        h.dispatch(OmenchainEvent.ChainReady(segments.toList(), 1796619104000L))
        return h
    }

    private fun omen(text: String) = ChainSegment(text, OmenchainHost.ROLE_OMEN)

    private fun response(text: String) = ChainSegment(text, OmenchainHost.ROLE_RESPONSE)

    @Test
    fun `complete pair settles ready with empty missing`() {
        val h = hostWith(omen("彗星见"), response("占者曰凶"))
        assertEquals(ChainStage.Ready, h.stage)
        assertEquals(1, h.state.linkCount)
        assertEquals(1, h.state.completeCount)
        assertEquals("", h.state.links.first().missing)
    }

    @Test
    fun `omen without response marks missing response`() {
        val h = hostWith(omen("流星昼陨"))
        assertEquals(ChainStage.Degraded, h.stage)
        assertEquals(OmenchainHost.MISS_RESPONSE, h.state.links.first().missing)
        assertEquals(-1, h.state.links.first().responseIndex)
    }

    @Test
    fun `response without omen marks missing omen`() {
        val h = hostWith(response("民间大饥"))
        assertEquals(ChainStage.Degraded, h.stage)
        assertEquals(OmenchainHost.MISS_OMEN, h.state.links.first().missing)
        assertEquals(-1, h.state.links.first().omenIndex)
    }

    @Test
    fun `two complete pairs keep order`() {
        val h = hostWith(
            omen("日食"),
            response("天子避殿"),
            omen("月食"),
            response("公卿素服"),
        )
        assertEquals(ChainStage.Ready, h.stage)
        assertEquals(2, h.state.completeCount)
        assertEquals("日食", h.state.links[0].omenText)
        assertEquals("公卿素服", h.state.links[1].responseText)
    }

    @Test
    fun `two omens before one response drops first omen response`() {
        val h = hostWith(omen("妖星见"), omen("白虹贯日"), response("大赦天下"))
        assertEquals(ChainStage.Degraded, h.stage)
        assertEquals(2, h.state.linkCount)
        assertEquals(OmenchainHost.MISS_RESPONSE, h.state.links[0].missing)
        assertEquals("白虹贯日", h.state.links[1].omenText)
    }

    @Test
    fun `empty segment list settles empty`() {
        val h = OmenchainHost()
        h.dispatch(OmenchainEvent.ChainReady(emptyList(), 1L))
        assertEquals(ChainStage.Empty, h.stage)
        assertTrue(h.state.links.isEmpty())
    }

    @Test
    fun `chain missing fails with reason`() {
        val h = hostWith(omen("彗星"))
        h.dispatch(OmenchainEvent.ChainMissing("序列断了"))
        assertEquals(ChainStage.Failed, h.stage)
        assertEquals("序列断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears links back to empty`() {
        val h = hostWith(omen("彗星"), response("有祸"))
        h.dispatch(OmenchainEvent.Reset)
        assertEquals(ChainStage.Empty, h.stage)
        assertTrue(h.state.links.isEmpty())
        assertEquals(0, h.state.linkCount)
    }

    @Test
    fun `complete link records both segment indices`() {
        val h = hostWith(response("先记一笔"), omen("星陨"), response("岐山崩"))
        val complete = h.state.links.first { it.missing.isEmpty() }
        assertEquals(1, complete.omenIndex)
        assertEquals(2, complete.responseIndex)
    }

    @Test
    fun `consecutive responses second one lacks omen`() {
        val h = hostWith(response("风雨大作"), response("米价腾贵"))
        assertEquals(ChainStage.Degraded, h.stage)
        assertEquals(2, h.state.linkCount)
        assertEquals(OmenchainHost.MISS_OMEN, h.state.links[1].missing)
    }

    @Test
    fun `unknown role increments unknown count`() {
        val h = hostWith(omen("彗星"), ChainSegment("角色不明", "旁支"), response("占曰大水"))
        assertEquals(ChainStage.Ready, h.stage)
        assertEquals(1, h.stats.unknownCount)
        assertEquals(1, h.state.completeCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(omen("彗星"), response("大水"), omen("流星"))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["missingCount"])
        assertEquals(2, snap["linkCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
        assertFalse(snap.values.any { it < 0 })
        val empty = OmenchainStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `built at retains now ms`() {
        val h = hostWith(omen("彗星"), response("大水"))
        h.dispatch(OmenchainEvent.ChainReady(listOf(omen("彗星")), 4242L))
        assertEquals(4242L, h.state.builtAt)
    }

    @Test
    fun `last mark and reason track stage`() {
        val ready = hostWith(omen("彗星"), response("大水"))
        assertEquals(ChainMark.PLAIN, ready.lastMark)
        assertEquals("", ready.reason)

        val degraded = hostWith(omen("流星"))
        assertEquals(ChainMark.DEGRADED, degraded.lastMark)

        val failed = hostWith(omen("彗星"))
        failed.dispatch(OmenchainEvent.ChainMissing("序列断了"))
        assertEquals(ChainMark.INVALID, failed.lastMark)
        assertEquals("序列断了", failed.reason)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = hostWith(omen("彗星"), response("大水"))
        h.dispatch(OmenchainEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
    }
}
