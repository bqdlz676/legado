package io.legado.app.core.host.mapparchment

import io.legado.app.core.host.mapparchment.InkAge
import io.legado.app.core.host.mapparchment.ParchmentEvent
import io.legado.app.core.host.mapparchment.ParchmentMark
import io.legado.app.core.host.mapparchment.ParchmentSpec
import io.legado.app.core.host.mapparchment.ParchmentStage
import io.legado.app.core.host.mapparchment.MapParchmentHost
import io.legado.app.core.host.mapparchment.MapParchmentStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 羊皮纸地图状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 浮点断言统一带 1e-4f 容差，禁裸 == 比 Float。
 */
class MapParchmentHostTest {

    private val eps = 1e-4f

    private fun host() = MapParchmentHost()

    private fun spec(age: InkAge, vignette: Float = 0.2f) =
        ParchmentSpec(0xFFE8DCC0.toInt(), 0xFF1B1B1B.toInt(), age, vignette)

    private fun readyHost(age: InkAge = InkAge.FRESH): MapParchmentHost {
        val h = MapParchmentHost()
        h.dispatch(ParchmentEvent.SetSpec(spec(age)))
        return h
    }

    @Test
    fun `initial state is empty sentinel`() {
        val h = host()
        assertEquals(ParchmentStage.Empty, h.stage)
        assertTrue(h.state.labelsVisible)
    }

    @Test
    fun `fresh aged faded resolve canonical ink colors`() {
        val fresh = readyHost(InkAge.FRESH)
        assertEquals(0xFF1B1B1B.toInt(), fresh.state.spec.inkArgb)
        val aged = readyHost(InkAge.AGED)
        assertEquals(0xFF4A3B2A.toInt(), aged.state.spec.inkArgb)
        val faded = readyHost(InkAge.FADED)
        assertEquals(0xFF7A6A55.toInt(), faded.state.spec.inkArgb)
    }

    @Test
    fun `spec retains paper argb and age`() {
        val h = readyHost(InkAge.AGED)
        assertEquals(0xFFE8DCC0.toInt(), h.state.spec.paperArgb)
        assertEquals(InkAge.AGED, h.state.spec.age)
    }

    @Test
    fun `vignette clamps both bounds and counts clamped`() {
        val h = host()
        h.dispatch(ParchmentEvent.SetSpec(spec(InkAge.FRESH, 0.9f)))
        assertEquals(0.6f, h.state.spec.vignette, eps)
        h.dispatch(ParchmentEvent.SetSpec(spec(InkAge.FRESH, -0.1f)))
        assertEquals(0f, h.state.spec.vignette, eps)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ParchmentMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `scale clamps both bounds and counts clamped`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.SetScale(5.0f))
        assertEquals(4.0f, h.state.mapScale, eps)
        h.dispatch(ParchmentEvent.SetScale(0.1f))
        assertEquals(0.3f, h.state.mapScale, eps)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `scale below threshold auto hides labels and counts auto hidden`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.SetScale(0.5f))
        assertFalse(h.state.labelsVisible)
        assertEquals(1, h.stats.autoHiddenCount)
        assertEquals(ParchmentMark.AUTOHIDDEN, h.lastMark)
        assertEquals(ParchmentStage.Degraded, h.stage)
    }

    @Test
    fun `toggle labels flips when not hidden`() {
        val h = readyHost()
        assertTrue(h.state.labelsVisible)
        h.dispatch(ParchmentEvent.ToggleLabels)
        assertFalse(h.state.labelsVisible)
        h.dispatch(ParchmentEvent.ToggleLabels)
        assertTrue(h.state.labelsVisible)
        // successCount 累计所有成功事件：readyHost 的 SetSpec 基线 1（L135）+ 两次 ToggleLabels 各 1（L187）= 3。
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `toggle labels ignored under auto hidden and counts ignored`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.SetScale(0.4f))
        h.dispatch(ParchmentEvent.ToggleLabels)
        assertFalse(h.state.labelsVisible)
        assertEquals(1, h.stats.ignoredCount)
        assertEquals(ParchmentMark.IGNORED, h.lastMark)
    }

    @Test
    fun `restoring scale above threshold brings labels back`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.SetScale(0.4f))
        h.dispatch(ParchmentEvent.SetScale(1.0f))
        assertTrue(h.state.labelsVisible)
        assertEquals(0, h.stats.ignoredCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.SetScale(2.0f))
        h.dispatch(ParchmentEvent.Reset)
        assertEquals(ParchmentStage.Empty, h.stage)
        assertEquals(1f, h.state.mapScale, eps)
    }

    @Test
    fun `non finite scale fails with reason`() {
        val h = host()
        h.dispatch(ParchmentEvent.SetScale(Float.NaN))
        assertEquals(ParchmentStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `happy path keeps invalid count zero`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.SetScale(1.2f))
        h.dispatch(ParchmentEvent.ToggleLabels)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(ParchmentStage.Ready, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.SetScale(0.4f))
        h.dispatch(ParchmentEvent.ToggleLabels)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["autoHiddenCount"])
        assertEquals(1, snap["ignoredCount"])
        val emptySnap = MapParchmentStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed stage rejects later events`() {
        val h = host()
        h.dispatch(ParchmentEvent.SetScale(Float.POSITIVE_INFINITY))
        h.dispatch(ParchmentEvent.ToggleLabels)
        assertEquals(ParchmentStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non finite vignette fails with reason`() {
        val h = host()
        h.dispatch(ParchmentEvent.SetSpec(spec(InkAge.FRESH, Float.NaN)))
        assertEquals(ParchmentStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset keeps accumulated success tally`() {
        val h = readyHost()
        h.dispatch(ParchmentEvent.Reset)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `toggle labels rejected under empty stage`() {
        val h = host()
        h.dispatch(ParchmentEvent.ToggleLabels)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ParchmentMark.REJECTED, h.lastMark)
    }

    @Test
    fun `vignette clamp degrades stage`() {
        val h = host()
        h.dispatch(ParchmentEvent.SetSpec(spec(InkAge.FRESH, 0.9f)))
        assertEquals(ParchmentStage.Degraded, h.stage)
    }

    @Test
    fun `snapshot exposes stable seven keys`() {
        val snap = host().stats.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("rejectedCount"))
        assertTrue(snap.containsKey("autoHiddenCount"))
    }
}
