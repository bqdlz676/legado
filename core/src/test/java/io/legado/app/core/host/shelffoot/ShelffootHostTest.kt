package io.legado.app.core.host.shelffoot

import io.legado.app.core.host.shelffoot.ShelffootEvent
import io.legado.app.core.host.shelffoot.ShelffootHost
import io.legado.app.core.host.shelffoot.ShelffootMark
import io.legado.app.core.host.shelffoot.ShelffootStage
import io.legado.app.core.host.shelffoot.ShelffootStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架地脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelffootHostTest {

    @Test
    fun `fresh host starts empty with zero margin and not leveling`() {
        val h = ShelffootHost()
        assertEquals(ShelffootStage.Empty, h.stage)
        assertEquals(0f, h.state.levelMargin, 1e-4f)
        assertFalse(h.state.needsLeveling)
    }

    @Test
    fun `set pad seeds condition and lands ready`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(30f))
        assertEquals(ShelffootStage.Ready, h.stage)
        assertEquals(1f, h.state.levelMargin, 1e-4f)
        assertFalse(h.state.needsLeveling)
    }

    @Test
    fun `pad below zero clamps to zero and counts clamped`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(-4f))
        assertEquals(0f, h.state.spec.padThicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelffootMark.CLAMPED, h.lastMark)
        assertEquals(ShelffootStage.Degraded, h.stage)
    }

    @Test
    fun `pad above thirty clamps to thirty`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(48f))
        assertEquals(30f, h.state.spec.padThicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `slope above five clamps to five`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(15f))
        h.dispatch(ShelffootEvent.SetSlope(9f))
        assertEquals(5f, h.state.spec.floorSlopeDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative slope clamps to zero and counts clamped`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(15f))
        h.dispatch(ShelffootEvent.SetSlope(-2f))
        assertEquals(0f, h.state.spec.floorSlopeDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelffootMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `thin pad on steep slope levels and counts leveling`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(0f))
        h.dispatch(ShelffootEvent.SetSlope(5f))
        assertTrue(h.state.needsLeveling)
        assertEquals(0f, h.state.levelMargin, 1e-4f)
        assertEquals(1, h.stats.needsLevelingCount)
        assertEquals(ShelffootMark.NEEDS_LEVELING, h.lastMark)
        assertEquals(ShelffootStage.Degraded, h.stage)
    }

    @Test
    fun `margin exactly three tenths does not level`() {
        val h = ShelffootHost()
        // 18/30 × 0.5 + 0 = 0.30，恰等于阈值，严格小于才需调平。
        h.dispatch(ShelffootEvent.SetPad(18f))
        h.dispatch(ShelffootEvent.SetSlope(5f))
        assertFalse(h.state.needsLeveling)
        assertEquals(0.3f, h.state.levelMargin, 1e-4f)
    }

    @Test
    fun `margin below three tenths levels`() {
        val h = ShelffootHost()
        // 17/30 × 0.5 ≈ 0.2833，越线一侧。
        h.dispatch(ShelffootEvent.SetPad(17f))
        h.dispatch(ShelffootEvent.SetSlope(5f))
        assertTrue(h.state.needsLeveling)
    }

    @Test
    fun `medium pad on flat floor keeps high margin`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(15f))
        h.dispatch(ShelffootEvent.SetSlope(0f))
        assertFalse(h.state.needsLeveling)
        assertEquals(0.75f, h.state.levelMargin, 1e-3f)
    }

    @Test
    fun `repeating same pad and slope is idempotent`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(15f))
        h.dispatch(ShelffootEvent.SetSlope(0f))
        h.dispatch(ShelffootEvent.SetSlope(0f))
        h.dispatch(ShelffootEvent.SetPad(15f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelffootMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set slope before pad is rejected and stays empty`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetSlope(2f))
        assertEquals(ShelffootStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffootMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite pad enters failed and later events are rejected`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(Float.POSITIVE_INFINITY))
        assertEquals(ShelffootStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelffootEvent.SetSlope(1f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffootMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite slope enters failed`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(15f))
        h.dispatch(ShelffootEvent.SetSlope(Float.NaN))
        assertEquals(ShelffootStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(15f))
        h.dispatch(ShelffootEvent.SetSlope(0f))
        h.dispatch(ShelffootEvent.Reset)
        assertEquals(ShelffootStage.Empty, h.stage)
        assertEquals(0f, h.state.levelMargin, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(48f))
        h.dispatch(ShelffootEvent.SetPad(48f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 第二条 48>30 仍越界钳制（主件 ShelffootHost.kt:128）；斜度未设不命中幂等（idempotent 需 rawSlope!=null），clampedCount=2、idempotentCount=0。
        assertEquals(2, snap["clampedCount"])
        assertEquals(0, snap["idempotentCount"])
        val emptySnap = ShelffootStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：脚垫厚度等于下限 0mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `pad equal lower bound clamps neither`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(0f))
        assertEquals(0f, h.state.spec.padThicknessMm, 1e-4f)
        assertEquals(ShelffootMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：地面坡度等于上限 5° 不钳制，不计 clamped。
    @Test
    fun `slope equal upper bound clamps neither`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(15f))
        h.dispatch(ShelffootEvent.SetSlope(5f))
        assertEquals(5f, h.state.spec.floorSlopeDeg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated pad event does not re-count leveling`() {
        val h = ShelffootHost()
        h.dispatch(ShelffootEvent.SetPad(0f))
        h.dispatch(ShelffootEvent.SetSlope(5f))
        assertTrue(h.state.needsLeveling)
        assertEquals(1, h.stats.needsLevelingCount)
        h.dispatch(ShelffootEvent.SetPad(1f))
        assertTrue(h.state.needsLeveling)
        assertEquals(1, h.stats.needsLevelingCount)
    }
}
