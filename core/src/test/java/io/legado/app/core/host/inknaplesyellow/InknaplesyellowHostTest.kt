package io.legado.app.core.host.inknaplesyellow

import io.legado.app.core.host.inknaplesyellow.InknaplesyellowEvent
import io.legado.app.core.host.inknaplesyellow.InknaplesyellowHost
import io.legado.app.core.host.inknaplesyellow.InknaplesyellowMark
import io.legado.app.core.host.inknaplesyellow.InknaplesyellowStage
import io.legado.app.core.host.inknaplesyellow.InknaplesyellowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拿浦黄墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InknaplesyellowHostTest {

    @Test
    fun `fresh host starts empty with zero brightness and no blackening`() {
        val h = InknaplesyellowHost()
        assertEquals(InknaplesyellowStage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-4f)
        assertFalse(h.state.blackened)
    }

    @Test
    fun `set purity seeds condition and leaves host non empty`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        assertTrue(h.stage != InknaplesyellowStage.Empty)
        assertEquals(0.5f, h.state.spec.purity, 1e-4f)
    }

    @Test
    fun `full purity and light tin land ready without blackening`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(1f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.1f))
        // 1×0.7 + 0.1/0.4×0.3 = 0.7 + 0.075 = 0.775；含锡 0.1 不大于 0.25，不发黑。
        assertEquals(0.775f, h.state.brightness, 1e-4f)
        assertFalse(h.state.blackened)
        assertEquals(InknaplesyellowStage.Ready, h.stage)
    }

    @Test
    fun `brightness blends purity and tin parts`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.2f))
        // 0.5×0.7 + 0.2/0.4×0.3 = 0.35 + 0.15 = 0.5。
        assertEquals(0.5f, h.state.brightness, 1e-4f)
    }

    @Test
    fun `purity below zero clamps to zero and counts clamped`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(-0.2f))
        assertEquals(0f, h.state.spec.purity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InknaplesyellowMark.CLAMPED, h.lastMark)
        assertEquals(InknaplesyellowStage.Degraded, h.stage)
    }

    @Test
    fun `purity above one clamps to one`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(1.5f))
        assertEquals(1f, h.state.spec.purity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tin below zero clamps to zero`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(-0.1f))
        assertEquals(0f, h.state.spec.tinRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InknaplesyellowMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tin above four tenths clamps to four tenths`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.5f))
        assertEquals(0.4f, h.state.spec.tinRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy tin is flagged blackened`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(1f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.3f))
        // 1×0.7 + 0.3/0.4×0.3 = 0.7 + 0.225 = 0.925。
        assertEquals(0.925f, h.state.brightness, 1e-4f)
        assertTrue(h.state.blackened)
        assertEquals(1, h.stats.blackenedCount)
        assertEquals(InknaplesyellowMark.BLACKENED, h.lastMark)
        assertEquals(InknaplesyellowStage.Degraded, h.stage)
    }

    @Test
    fun `tin at quarter threshold is not blackened`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(1f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.25f))
        assertFalse(h.state.blackened)
        assertEquals(0, h.stats.blackenedCount)
    }

    @Test
    fun `repeating same purity and tin is idempotent`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.2f))
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.2f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InknaplesyellowMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.brightness, 1e-4f)
    }

    @Test
    fun `tin before purity is rejected and stays empty`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetTin(0.2f))
        assertEquals(InknaplesyellowStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InknaplesyellowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite purity fails and later actions are rejected`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(Float.POSITIVE_INFINITY))
        assertEquals(InknaplesyellowStage.Failed, h.stage)
        assertEquals(InknaplesyellowMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
        h.dispatch(InknaplesyellowEvent.SetTin(0.2f))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.2f))
        h.dispatch(InknaplesyellowEvent.Reset)
        assertEquals(InknaplesyellowStage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(1.5f))
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        assertEquals(InknaplesyellowStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(1.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.3f))
        h.dispatch(InknaplesyellowEvent.SetTin(0.3f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["blackenedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InknaplesyellowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names purity field`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(Float.NaN))
        assertTrue(h.reason!!.contains("纯度"))
    }

    @Test
    fun `failed reason names tin field`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(0.5f))
        h.dispatch(InknaplesyellowEvent.SetTin(Float.NaN))
        assertTrue(h.reason!!.contains("含锡"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InknaplesyellowHost()
        h.dispatch(InknaplesyellowEvent.SetPurity(Float.POSITIVE_INFINITY))
        h.dispatch(InknaplesyellowEvent.Reset)
        assertEquals(InknaplesyellowStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InknaplesyellowMark.PLAIN, h.lastMark)
    }
}
