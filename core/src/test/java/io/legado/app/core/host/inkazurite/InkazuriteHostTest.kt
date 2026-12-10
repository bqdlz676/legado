package io.legado.app.core.host.inkazurite

import io.legado.app.core.host.inkazurite.InkazuriteEvent
import io.legado.app.core.host.inkazurite.InkazuriteHost
import io.legado.app.core.host.inkazurite.InkazuriteMark
import io.legado.app.core.host.inkazurite.InkazuriteStage
import io.legado.app.core.host.inkazurite.InkazuriteStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石青墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkazuriteHostTest {

    @Test
    fun `fresh host starts empty with zero blueness and no efflorescence`() {
        val h = InkazuriteHost()
        assertEquals(InkazuriteStage.Empty, h.stage)
        assertEquals(0f, h.state.blueness, 1e-4f)
        assertFalse(h.state.efflorescent)
    }

    @Test
    fun `set powder seeds condition and leaves host non empty`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        assertTrue(h.stage != InkazuriteStage.Empty)
        assertEquals(40f, h.state.spec.azuritePowderG, 1e-4f)
    }

    @Test
    fun `plentiful powder and full wash land ready without efflorescence`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(80f))
        h.dispatch(InkazuriteEvent.SetWash(9))
        // 80/80×0.5 + 9/9×0.5 = 0.5 + 0.5 = 1.0，漂洗 9 > 2 不判返碱。
        assertEquals(1.0f, h.state.blueness, 1e-4f)
        assertFalse(h.state.efflorescent)
        assertEquals(InkazuriteStage.Ready, h.stage)
    }

    @Test
    fun `blueness blends powder and wash parts`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        h.dispatch(InkazuriteEvent.SetWash(4))
        // 40/80×0.5 + 4/9×0.5 = 0.25 + 0.2222 = 0.4722。
        assertEquals(0.4722f, h.state.blueness, 1e-4f)
    }

    @Test
    fun `powder below zero clamps to zero and counts clamped`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(-5f))
        assertEquals(0f, h.state.spec.azuritePowderG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkazuriteMark.CLAMPED, h.lastMark)
        assertEquals(InkazuriteStage.Degraded, h.stage)
    }

    @Test
    fun `powder above eighty clamps to eighty`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(90f))
        assertEquals(80f, h.state.spec.azuritePowderG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wash below zero clamps to zero`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        h.dispatch(InkazuriteEvent.SetWash(-1))
        assertEquals(0, h.state.spec.washTimes)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkazuriteMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `wash above nine clamps to nine`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        h.dispatch(InkazuriteEvent.SetWash(12))
        assertEquals(9, h.state.spec.washTimes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `low wash and heavy powder are flagged efflorescent`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(50f))
        h.dispatch(InkazuriteEvent.SetWash(1))
        // 漂洗 1 ≤ 2 且粉重 50 > 40，判返碱。
        assertTrue(h.state.efflorescent)
        assertEquals(1, h.stats.efflorescentCount)
        assertEquals(InkazuriteMark.EFFLORESCENT, h.lastMark)
        assertEquals(InkazuriteStage.Degraded, h.stage)
    }

    @Test
    fun `powder exactly forty does not effloresce`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        h.dispatch(InkazuriteEvent.SetWash(1))
        // 粉重 40 不满足 > 40，不判返碱。
        assertFalse(h.state.efflorescent)
        assertEquals(0, h.stats.efflorescentCount)
    }

    @Test
    fun `wash three does not effloresce even with heavy powder`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(50f))
        h.dispatch(InkazuriteEvent.SetWash(3))
        // 漂洗 3 不满足 ≤ 2，不判返碱。
        assertFalse(h.state.efflorescent)
        assertEquals(0, h.stats.efflorescentCount)
    }

    @Test
    fun `repeating same powder and wash is idempotent`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        h.dispatch(InkazuriteEvent.SetWash(4))
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        h.dispatch(InkazuriteEvent.SetWash(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkazuriteMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.4722f, h.state.blueness, 1e-4f)
    }

    @Test
    fun `wash before powder is rejected and stays empty`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetWash(4))
        assertEquals(InkazuriteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkazuriteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite powder enters failed and later events are rejected`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(Float.NaN))
        assertEquals(InkazuriteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkazuriteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite powder enters failed`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(Float.POSITIVE_INFINITY))
        assertEquals(InkazuriteStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        h.dispatch(InkazuriteEvent.SetWash(4))
        h.dispatch(InkazuriteEvent.Reset)
        assertEquals(InkazuriteStage.Empty, h.stage)
        assertEquals(0f, h.state.blueness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(90f))
        h.dispatch(InkazuriteEvent.SetPowder(40f))
        assertEquals(InkazuriteStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(90f))
        h.dispatch(InkazuriteEvent.SetWash(1))
        h.dispatch(InkazuriteEvent.SetWash(1))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["efflorescentCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkazuriteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names powder field`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(Float.NaN))
        assertTrue(h.reason!!.contains("粉重"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(Float.POSITIVE_INFINITY))
        h.dispatch(InkazuriteEvent.Reset)
        assertEquals(InkazuriteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkazuriteMark.PLAIN, h.lastMark)
    }

    @Test
    fun `wash exactly two with heavy powder effloresces`() {
        val h = InkazuriteHost()
        h.dispatch(InkazuriteEvent.SetPowder(50f))
        h.dispatch(InkazuriteEvent.SetWash(2))
        // 漂洗 2 满足 ≤ 2，粉重 50 > 40，闸门等号成立判返碱。
        assertTrue(h.state.efflorescent)
        assertEquals(1, h.stats.efflorescentCount)
    }
}
