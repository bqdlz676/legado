package io.legado.app.core.host.inkverdigris

import io.legado.app.core.host.inkverdigris.InkverdigrisEvent
import io.legado.app.core.host.inkverdigris.InkverdigrisHost
import io.legado.app.core.host.inkverdigris.InkverdigrisMark
import io.legado.app.core.host.inkverdigris.InkverdigrisStage
import io.legado.app.core.host.inkverdigris.InkverdigrisStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨铜绿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkverdigrisHostTest {

    private fun host(): InkverdigrisHost = InkverdigrisHost()

    @Test
    fun `dust below minimum clamped to zero`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(-5f))
        assertEquals(0f, h.state.spec.copperDustG, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkverdigrisMark.CLAMPED, h.lastMark)
        // 铜尘已设置且越界 clamp 置 degraded（InkverdigrisHost.kt L136-145），非 Empty；refreshStage 落 Degraded。
        assertEquals(InkverdigrisStage.Degraded, h.stage)
    }

    @Test
    fun `dust above maximum clamped to forty grams`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(60f))
        assertEquals(40f, h.state.spec.copperDustG, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `humidity before dust rejected`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetHumidity(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkverdigrisMark.REJECTED, h.lastMark)
        assertEquals(InkverdigrisStage.Empty, h.stage)
    }

    @Test
    fun `humidity above maximum clamped to one`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(20f))
        h.dispatch(InkverdigrisEvent.SetHumidity(1.5f))
        assertEquals(1f, h.state.spec.alkaliHumidity, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `humidity below minimum clamped to zero`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(20f))
        h.dispatch(InkverdigrisEvent.SetHumidity(-0.2f))
        assertEquals(0f, h.state.spec.alkaliHumidity, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth reaches one at full dust and humidity`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(40f))
        h.dispatch(InkverdigrisEvent.SetHumidity(1f))
        assertEquals(1f, h.state.verdigrisDepth, 0f)
    }

    @Test
    fun `depth stays zero at empty dust and humidity`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(0f))
        h.dispatch(InkverdigrisEvent.SetHumidity(0f))
        assertEquals(0f, h.state.verdigrisDepth, 0f)
    }

    @Test
    fun `pitted true when depth above eighty five`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(40f))
        h.dispatch(InkverdigrisEvent.SetHumidity(1f))
        assertTrue(h.state.pitted)
        assertEquals(1, h.stats.pittedCount)
        assertEquals(InkverdigrisMark.PITTED, h.lastMark)
        assertEquals(InkverdigrisStage.Degraded, h.stage)
    }

    @Test
    fun `pitted false at moderate depth`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(20f))
        h.dispatch(InkverdigrisEvent.SetHumidity(0.5f))
        assertFalse(h.state.pitted)
        assertEquals(0, h.stats.pittedCount)
        assertEquals(0.5f, h.state.verdigrisDepth, 1e-6f)
    }

    @Test
    fun `pitted boundary equal depth does not trigger`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(40f))
        h.dispatch(InkverdigrisEvent.SetHumidity(0.7f))
        assertFalse(h.state.pitted)
        assertEquals(0.85f, h.state.verdigrisDepth, 1e-6f)
    }

    @Test
    fun `repeated same dust and humidity counted idempotent`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(20f))
        h.dispatch(InkverdigrisEvent.SetHumidity(0.5f))
        h.dispatch(InkverdigrisEvent.SetHumidity(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkverdigrisMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset clears verdigris and returns empty`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(40f))
        h.dispatch(InkverdigrisEvent.SetHumidity(1f))
        h.dispatch(InkverdigrisEvent.Reset)
        assertEquals(InkverdigrisStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.copperDustG, 0f)
        assertEquals(0f, h.state.spec.alkaliHumidity, 0f)
        assertFalse(h.state.pitted)
    }

    @Test
    fun `ready stage for compliant spec`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(20f))
        h.dispatch(InkverdigrisEvent.SetHumidity(0.5f))
        assertEquals(InkverdigrisStage.Ready, h.stage)
    }

    @Test
    fun `degraded stage persists after clamped input`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(60f))
        h.dispatch(InkverdigrisEvent.SetHumidity(0.5f))
        assertEquals(InkverdigrisStage.Degraded, h.stage)
    }

    @Test
    fun `non finite dust fails`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(Float.POSITIVE_INFINITY))
        assertEquals(InkverdigrisStage.Failed, h.stage)
        assertNotNull(h.reason)
        assertEquals(InkverdigrisMark.INVALID, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(60f))
        h.dispatch(InkverdigrisEvent.SetHumidity(1f))
        h.dispatch(InkverdigrisEvent.SetHumidity(1f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["pittedCount"])
        assertEquals(1, snap["idempotentCount"])
        val empty = InkverdigrisStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `failed reason names dust field`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(Float.NaN))
        assertTrue(h.reason!!.contains("铜尘量"))
    }

    @Test
    fun `failed reason names humidity field`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(20f))
        h.dispatch(InkverdigrisEvent.SetHumidity(Float.NaN))
        assertTrue(h.reason!!.contains("碱湿度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetDust(Float.POSITIVE_INFINITY))
        h.dispatch(InkverdigrisEvent.Reset)
        assertEquals(InkverdigrisStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkverdigrisMark.PLAIN, h.lastMark)
    }
}
