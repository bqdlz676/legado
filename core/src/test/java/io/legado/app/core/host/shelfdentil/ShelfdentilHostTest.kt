package io.legado.app.core.host.shelfdentil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架齿饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfdentilHostTest {

    @Test
    fun `fresh host starts empty with zero rhythm and no chip`() {
        val h = ShelfdentilHost()
        assertEquals(ShelfdentilStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `set dentils seeds condition and lands ready`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        assertEquals(ShelfdentilStage.Ready, h.stage)
        assertEquals(32, h.state.spec.dentilCount)
    }

    @Test
    fun `standard dentils and gap compute half rhythm without chip`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(15f))
        // 32/64×0.5 + (1 - 15/30)×0.5 = 0.25 + 0.25 = 0.5，不判崩齿。
        assertEquals(0.5f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.chipped)
        assertEquals(ShelfdentilStage.Ready, h.stage)
    }

    @Test
    fun `dentils below four clamp to four and count clamped`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(1))
        assertEquals(4, h.state.spec.dentilCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfdentilMark.CLAMPED, h.lastMark)
        assertEquals(ShelfdentilStage.Degraded, h.stage)
    }

    @Test
    fun `dentils above sixty four clamp to sixty four`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(100))
        assertEquals(64, h.state.spec.dentilCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `gap below two clamps to two and above thirty clamps to thirty`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(1f))
        assertEquals(2f, h.state.spec.gapMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfdentilEvent.SetGap(40f))
        assertEquals(30f, h.state.spec.gapMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low rhythm marks chipped and degrades`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(4))
        h.dispatch(ShelfdentilEvent.SetGap(30f))
        // 4/64×0.5 + (1 - 30/30)×0.5 = 0.03125，低于 0.25 判崩齿。
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(ShelfdentilMark.CHIPPED, h.lastMark)
        assertEquals(ShelfdentilStage.Degraded, h.stage)
    }

    @Test
    fun `rhythm exactly quarter does not chip`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(30f))
        // 32/64×0.5 + (1 - 30/30)×0.5 = 0.25，严格小于 0.25 才崩齿，临界值不判。
        assertEquals(0.25f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `high rhythm does not chip`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(64))
        h.dispatch(ShelfdentilEvent.SetGap(2f))
        // 64/64×0.5 + (1 - 2/30)×0.5 ≈ 0.9667，不判崩齿。
        assertFalse(h.state.chipped)
        assertEquals(ShelfdentilMark.PLAIN, h.lastMark)
    }

    @Test
    fun `rhythm never exceeds one even at full count and tightest gap`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(64))
        h.dispatch(ShelfdentilEvent.SetGap(2f))
        assertTrue(h.state.rhythm <= 1f)
        assertTrue(h.state.rhythm > 0.9f)
    }

    @Test
    fun `repeating same dentils and gap is idempotent`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(15f))
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(15f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfdentilMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.rhythm, 1e-4f)
    }

    @Test
    fun `set gap before dentils is rejected and stays empty`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetGap(15f))
        assertEquals(ShelfdentilStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfdentilMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap enters failed and later events are rejected`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetGap(Float.POSITIVE_INFINITY))
        assertEquals(ShelfdentilStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfdentilMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan gap enters failed`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(Float.NaN))
        assertEquals(ShelfdentilStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(15f))
        h.dispatch(ShelfdentilEvent.Reset)
        assertEquals(ShelfdentilStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(1))
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        assertEquals(ShelfdentilStage.Degraded, h.stage)
        assertEquals(32, h.state.spec.dentilCount)
    }

    @Test
    fun `clamped dentils alone does not flag chip while rhythm stays high`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(100))
        h.dispatch(ShelfdentilEvent.SetGap(2f))
        assertEquals(64, h.state.spec.dentilCount)
        assertFalse(h.state.chipped)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(1))
        h.dispatch(ShelfdentilEvent.SetDentils(1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfdentilStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：齿数等于下限 4 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `dentils equal lower bound clamps neither`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(4))
        assertEquals(4, h.state.spec.dentilCount)
        assertEquals(ShelfdentilMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：间距等于上限 30mm 不钳制，不计 clamped。
    @Test
    fun `gap equal upper bound clamps neither`() {
        val h = ShelfdentilHost()
        h.dispatch(ShelfdentilEvent.SetDentils(32))
        h.dispatch(ShelfdentilEvent.SetGap(30f))
        assertEquals(30f, h.state.spec.gapMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
