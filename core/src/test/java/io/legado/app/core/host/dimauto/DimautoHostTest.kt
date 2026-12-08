package io.legado.app.core.host.dimauto

import io.legado.app.core.host.dimauto.AutoGrade
import io.legado.app.core.host.dimauto.DimautoEvent
import io.legado.app.core.host.dimauto.DimautoHost
import io.legado.app.core.host.dimauto.DimautoMark
import io.legado.app.core.host.dimauto.DimautoStage
import io.legado.app.core.host.dimauto.DimautoStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时段自动定档单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 时刻口径：日出 06:00、日落 18:00；浮点断言带 1e-4f 容差。
 */
class DimautoHostTest {

    private val eps = 1e-4f
    private val sunrise = 21_600_000L
    private val sunset = 64_800_000L
    private val noon = 43_200_000L
    private val nightPm = 82_800_000L
    private val nightAm = 7_200_000L

    private fun host() = DimautoHost()

    private fun dayAt(h: DimautoHost, brightness: Float) {
        h.dispatch(DimautoEvent.SetClock(noon, sunrise, sunset))
        h.dispatch(DimautoEvent.SetBrightness(brightness))
    }

    private fun nightAt(h: DimautoHost, whenMs: Long, brightness: Float) {
        h.dispatch(DimautoEvent.SetClock(whenMs, sunrise, sunset))
        h.dispatch(DimautoEvent.SetBrightness(brightness))
    }

    @Test
    fun `initial state is empty sentinel`() {
        val h = host()
        assertEquals(DimautoStage.Empty, h.stage)
        assertEquals(AutoGrade.DIM, h.state.grade)
        assertTrue(h.state.isNight)
        assertEquals(0f, h.state.brightness, eps)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `day high brightness lands bright`() {
        val h = host()
        dayAt(h, 0.90f)
        assertEquals(AutoGrade.BRIGHT, h.state.grade)
        assertFalse(h.state.isNight)
        assertEquals(DimautoMark.DAY, h.lastMark)
    }

    @Test
    fun `day mid brightness lands normal`() {
        val h = host()
        dayAt(h, 0.50f)
        assertEquals(AutoGrade.NORMAL, h.state.grade)
        assertFalse(h.state.isNight)
    }

    @Test
    fun `day low brightness lands dim`() {
        val h = host()
        dayAt(h, 0.20f)
        assertEquals(AutoGrade.DIM, h.state.grade)
    }

    @Test
    fun `night low brightness lands dark`() {
        val h = host()
        nightAt(h, nightPm, 0.10f)
        assertEquals(AutoGrade.DARK, h.state.grade)
        assertTrue(h.state.isNight)
        assertEquals(DimautoMark.NIGHT, h.lastMark)
    }

    @Test
    fun `night mid brightness lands dim`() {
        val h = host()
        nightAt(h, nightPm, 0.40f)
        assertEquals(AutoGrade.DIM, h.state.grade)
    }

    @Test
    fun `night high brightness lands normal`() {
        val h = host()
        nightAt(h, nightPm, 0.80f)
        assertEquals(AutoGrade.NORMAL, h.state.grade)
    }

    @Test
    fun `cross night pm to am stays night and counts continuity`() {
        val h = host()
        nightAt(h, nightPm, 0.40f)
        nightAt(h, nightAm, 0.40f)
        assertTrue(h.state.isNight)
        assertEquals(AutoGrade.DIM, h.state.grade)
        assertEquals(1, h.stats.continuityCount)
        assertEquals(DimautoMark.CONTINUITY, h.lastMark)
    }

    @Test
    fun `brightness above upper bound clamps to one`() {
        val h = host()
        dayAt(h, 1.40f)
        assertEquals(1f, h.state.brightness, eps)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(DimautoMark.CLAMPED, h.lastMark)
        assertEquals(DimautoStage.Degraded, h.stage)
    }

    @Test
    fun `brightness below lower bound clamps to zero`() {
        val h = host()
        dayAt(h, -0.30f)
        assertEquals(0f, h.state.brightness, eps)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sunrise not before sunset fails`() {
        val h = host()
        h.dispatch(DimautoEvent.SetClock(noon, sunset, sunrise))
        assertEquals(DimautoStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non finite brightness fails with reason`() {
        val h = host()
        h.dispatch(DimautoEvent.SetBrightness(Float.NaN))
        assertEquals(DimautoStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `negative now ms fails`() {
        val h = host()
        h.dispatch(DimautoEvent.SetClock(-1L, sunrise, sunset))
        assertEquals(DimautoStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stage rejects later events`() {
        val h = host()
        h.dispatch(DimautoEvent.SetClock(noon, sunset, sunrise))
        h.dispatch(DimautoEvent.SetBrightness(0.5f))
        assertEquals(DimautoStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        nightAt(h, nightPm, 0.60f)
        h.dispatch(DimautoEvent.Reset)
        assertEquals(DimautoStage.Empty, h.stage)
        assertEquals(AutoGrade.DIM, h.state.grade)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        nightAt(h, nightPm, 1.40f)
        nightAt(h, nightAm, 0.40f)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["continuityCount"])
        val emptySnap = DimautoStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `accepted events increment success count`() {
        val h = host()
        dayAt(h, 0.50f)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `snapshot carries all six stat keys`() {
        val h = host()
        dayAt(h, 0.50f)
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "invalidCount", "clampedCount", "continuityCount", "successCount"),
            snap.keys,
        )
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        nightAt(h, nightPm, 1.40f)
        h.dispatch(DimautoEvent.Reset)
        assertEquals(1, h.stats.clampedCount)
    }
}
