package io.legado.app.core.host.fishscale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鱼纹压印·鱼数排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FishscaleHostTest {

    private fun host() = FishscaleHost()

    private fun layout(h: FishscaleHost, count: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(ScaleEvent.Layout(fishCount = count, boardWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(ScaleReason.READY, h.state.reason)
        assertEquals(ScaleStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `loose layout resolves ready`() {
        val h = host()
        layout(h, 4, 100)
        assertTrue(h.state.resolved)
        assertFalse(h.state.needReduce)
        assertEquals(25, h.state.slot)
        assertEquals(18, h.state.fishWidth)
        assertEquals(7, h.state.spacing)
        assertEquals(7, h.state.advisedCount)
        assertEquals(ScaleReason.READY, h.state.reason)
        assertEquals("fishscale-ready", h.state.messageKey)
        assertEquals("fishscale-advice-none", h.state.adviceKey)
        assertEquals(ScaleMark.READY, h.lastMark)
        assertEquals(ScaleStage.Ready, h.stage)
    }

    @Test
    fun `crowded layout needs reduce fish`() {
        val h = host()
        layout(h, 10, 100)
        assertFalse(h.state.resolved)
        assertTrue(h.state.needReduce)
        assertEquals(10, h.state.slot)
        assertEquals(7, h.state.fishWidth)
        assertEquals(3, h.state.spacing)
        assertEquals(7, h.state.advisedCount)
        assertEquals(ScaleReason.CROWDED, h.state.reason)
        assertEquals("fishscale-crowded", h.state.messageKey)
        assertEquals("fishscale-advice-reduce-fish", h.state.adviceKey)
        assertEquals(ScaleMark.CROWDED, h.lastMark)
        assertEquals(ScaleStage.Degraded, h.stage)
    }

    @Test
    fun `single fish keeps full slot and ready`() {
        val h = host()
        layout(h, 1, 40)
        assertEquals(40, h.state.slot)
        assertEquals(30, h.state.fishWidth)
        assertEquals(10, h.state.spacing)
        assertFalse(h.state.needReduce)
        assertEquals(ScaleStage.Ready, h.stage)
    }

    @Test
    fun `spacing equal to four stays ready at boundary`() {
        val h = host()
        layout(h, 3, 45)
        assertEquals(15, h.state.slot)
        assertEquals(11, h.state.fishWidth)
        assertEquals(4, h.state.spacing)
        assertFalse(h.state.needReduce)
        assertEquals(ScaleStage.Ready, h.stage)
    }

    @Test
    fun `spacing below four turns crowded`() {
        val h = host()
        layout(h, 3, 36)
        assertEquals(12, h.state.slot)
        assertEquals(9, h.state.fishWidth)
        assertEquals(3, h.state.spacing)
        assertTrue(h.state.needReduce)
        assertEquals(ScaleStage.Degraded, h.stage)
    }

    @Test
    fun `zero fish reports empty key`() {
        val h = host()
        layout(h, 0, 30)
        assertFalse(h.state.resolved)
        assertEquals(ScaleReason.NO_FISH, h.state.reason)
        assertEquals("fishscale-no-fish", h.state.messageKey)
        assertEquals("fishscale-advice-add-fish", h.state.adviceKey)
        assertEquals(2, h.state.advisedCount)
        assertEquals(ScaleMark.NO_FISH, h.lastMark)
        assertEquals(ScaleStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero board width fails`() {
        val h = host()
        layout(h, 3, 0)
        assertEquals(ScaleMark.INVALID, h.lastMark)
        assertEquals("fishscale-invalid-input", h.lastHint)
        assertEquals(ScaleStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative fish count fails`() {
        val h = host()
        layout(h, -1, 40)
        assertEquals(ScaleStage.Failed, h.stage)
        assertEquals(ScaleMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative board width fails`() {
        val h = host()
        layout(h, 3, -1)
        assertEquals(ScaleStage.Failed, h.stage)
        assertEquals(ScaleMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        layout(h, 4, 100)
        h.dispatch(ScaleEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(ScaleStage.Empty, h.stage)
        assertEquals(ScaleMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        layout(h, 4, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdCount"])
    }

    @Test
    fun `crowd counters accumulate across layouts`() {
        val h = host()
        layout(h, 10, 100)
        layout(h, 3, 36)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.crowdCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed layout keeps previous valid resolution`() {
        val h = host()
        layout(h, 4, 100)
        layout(h, -2, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.fishCount)
        assertEquals(ScaleStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        layout(h, 4, 100)
        layout(h, 10, 100)
        h.dispatch(ScaleEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `advised count zero when board narrower than slot minimum`() {
        val h = host()
        layout(h, 2, 13)
        assertEquals(0, h.state.advisedCount)
        assertEquals(ScaleStage.Degraded, h.stage)
    }

    @Test
    fun `综合批次六计数与快照键集合`() {
        val h = host()
        layout(h, 4, 100)
        layout(h, 0, 30)
        layout(h, 10, 100)
        layout(h, 3, 36)
        layout(h, -1, 40)
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.emptyCount)
        assertEquals(2, s.degradedCount)
        assertEquals(2, s.crowdCount)
        assertEquals(1, s.invalidCount)
        val snap = s.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("crowdCount"))
        assertTrue(snap.containsKey("degradedCount"))
    }

    @Test
    fun `复位保留累计统计失败事件不冲抵前态计数`() {
        val h = host()
        layout(h, 4, 100)
        h.dispatch(ScaleEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.emptyCount)

        val h2 = host()
        layout(h2, 4, 100)
        layout(h2, -2, 1)
        assertEquals(1, h2.stats.readyCount)
        assertEquals(1, h2.stats.invalidCount)
        assertEquals(2, h2.stats.eventTotal)
    }
}
