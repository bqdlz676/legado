package io.legado.app.core.host.inkzaffre

import io.legado.app.core.host.inkzaffre.InkzaffreEvent
import io.legado.app.core.host.inkzaffre.InkzaffreHost
import io.legado.app.core.host.inkzaffre.InkzaffreMark
import io.legado.app.core.host.inkzaffre.InkzaffreStage
import io.legado.app.core.host.inkzaffre.InkzaffreStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 钴蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkzaffreHostTest {

    @Test
    fun `fresh host starts empty with zero deep blue and no ashen`() {
        val h = InkzaffreHost()
        assertEquals(InkzaffreStage.Empty, h.stage)
        assertEquals(0f, h.state.deepBlue, 1e-4f)
        assertFalse(h.state.ashen)
    }

    @Test
    fun `set purity seeds condition and leaves host non empty`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        assertTrue(h.stage != InkzaffreStage.Empty)
        assertEquals(0.5f, h.state.spec.cobaltPurity, 1e-4f)
    }

    @Test
    fun `moderate purity and rounds land ready without ashen`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        h.dispatch(InkzaffreEvent.SetCalcine(4))
        // 0.5×0.8 + 4/8×0.2 = 0.4 + 0.1 = 0.5，纯度 0.5 不发灰。
        assertEquals(0.5f, h.state.deepBlue, 1e-4f)
        assertFalse(h.state.ashen)
        assertEquals(InkzaffreStage.Ready, h.stage)
    }

    @Test
    fun `deep blue blends purity and round parts at ceiling`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(1f))
        h.dispatch(InkzaffreEvent.SetCalcine(8))
        // 1×0.8 + 8/8×0.2 = 0.8 + 0.2 = 1.0，归一钳到上限。
        assertEquals(1f, h.state.deepBlue, 1e-4f)
    }

    @Test
    fun `purity below zero clamps to zero and counts clamped`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(-0.2f))
        assertEquals(0f, h.state.spec.cobaltPurity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkzaffreMark.CLAMPED, h.lastMark)
        assertEquals(InkzaffreStage.Degraded, h.stage)
    }

    @Test
    fun `purity above one clamps to one`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(1.3f))
        assertEquals(1f, h.state.spec.cobaltPurity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rounds below zero clamps to zero`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        h.dispatch(InkzaffreEvent.SetCalcine(-1))
        assertEquals(0, h.state.spec.calcineRounds)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rounds above eight clamps to eight`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        h.dispatch(InkzaffreEvent.SetCalcine(9))
        assertEquals(8, h.state.spec.calcineRounds)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `purity under quarter is flagged ashen`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.1f))
        assertTrue(h.state.ashen)
        assertEquals(1, h.stats.ashenCount)
        assertEquals(InkzaffreMark.ASHEN, h.lastMark)
        assertEquals(InkzaffreStage.Degraded, h.stage)
    }

    @Test
    fun `purity exactly quarter does not go ashen`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.25f))
        assertFalse(h.state.ashen)
        assertEquals(0, h.stats.ashenCount)
    }

    @Test
    fun `purity just under quarter goes ashen`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.249f))
        assertTrue(h.state.ashen)
    }

    @Test
    fun `repeating same purity and rounds is idempotent`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        h.dispatch(InkzaffreEvent.SetCalcine(4))
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        h.dispatch(InkzaffreEvent.SetCalcine(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkzaffreMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.deepBlue, 1e-4f)
    }

    @Test
    fun `calcine before purity is rejected and stays empty`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetCalcine(4))
        assertEquals(InkzaffreStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkzaffreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite purity enters failed and later events are rejected`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(Float.NaN))
        assertEquals(InkzaffreStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkzaffreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite purity enters failed`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(Float.POSITIVE_INFINITY))
        assertEquals(InkzaffreStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        h.dispatch(InkzaffreEvent.SetCalcine(4))
        h.dispatch(InkzaffreEvent.Reset)
        assertEquals(InkzaffreStage.Empty, h.stage)
        assertEquals(0f, h.state.deepBlue, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(1.3f))
        h.dispatch(InkzaffreEvent.SetPurity(0.5f))
        assertEquals(InkzaffreStage.Degraded, h.stage)
    }

    @Test
    fun `low purity stays ashen after a clamped round event`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(0.1f))
        // 次数钳制与发灰闸门相互独立：次数越界被钳回，发灰标记仍回读快照。
        h.dispatch(InkzaffreEvent.SetCalcine(9))
        assertEquals(8, h.state.spec.calcineRounds)
        assertTrue(h.state.ashen)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(1.3f))
        h.dispatch(InkzaffreEvent.SetCalcine(4))
        h.dispatch(InkzaffreEvent.SetCalcine(4))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkzaffreStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names purity field`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(Float.NaN))
        assertTrue(h.reason!!.contains("纯度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkzaffreHost()
        h.dispatch(InkzaffreEvent.SetPurity(Float.POSITIVE_INFINITY))
        h.dispatch(InkzaffreEvent.Reset)
        assertEquals(InkzaffreStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkzaffreMark.PLAIN, h.lastMark)
    }
}
