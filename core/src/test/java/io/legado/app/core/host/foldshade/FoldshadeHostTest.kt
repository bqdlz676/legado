package io.legado.app.core.host.foldshade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折面明暗单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FoldshadeHostTest {

    @Test
    fun `fresh host starts empty with zero brightness`() {
        val h = FoldshadeHost()
        assertEquals(FoldshadeStage.Empty, h.stage)
        assertEquals(0, h.state.faceBright)
        assertEquals(0, h.state.backBright)
        assertFalse(h.state.highlight)
    }

    @Test
    fun `set side and light lands ready with brightness in range`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(3, 1001L))
        assertEquals(FoldshadeStage.Ready, h.stage)
        assertTrue(h.state.faceBright in 0..1000)
        assertTrue(h.state.backBright in 0..1000)
    }

    @Test
    fun `corner light with enough side lights highlight`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(24, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(7, 1001L))
        assertTrue(h.state.highlight)
        assertEquals(972, h.state.faceBright)
        assertEquals(534, h.state.backBright)
    }

    @Test
    fun `opposite light never highlights`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(100, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(3, 1001L))
        assertFalse(h.state.highlight)
        assertEquals(420, h.state.faceBright)
        assertEquals(231, h.state.backBright)
    }

    @Test
    fun `back brightness is fifty five percent of face`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(7, 1001L))
        assertEquals(940, h.state.faceBright)
        assertEquals(517, h.state.backBright)
    }

    @Test
    fun `zero side lands empty and counts empty`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(0, 1000L))
        assertEquals(FoldshadeStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.state.faceBright)
    }

    @Test
    fun `negative side enters failed and later events rejected`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(-3, 1000L))
        assertEquals(FoldshadeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(FoldshadeEvent.SetLight(2, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FoldshadeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `direction above seven enters failed`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(8, 1001L))
        assertEquals(FoldshadeStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FoldshadeMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative direction enters failed`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(-1, 1001L))
        assertEquals(FoldshadeStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `overlong side clamps and degrades`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(1500, 1000L))
        assertEquals(1000, h.state.side)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FoldshadeStage.Degraded, h.stage)
        assertEquals(FoldshadeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `larger side yields darker face`() {
        val a = FoldshadeHost()
        a.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        a.dispatch(FoldshadeEvent.SetLight(3, 1001L))
        val b = FoldshadeHost()
        b.dispatch(FoldshadeEvent.SetSide(100, 1000L))
        b.dispatch(FoldshadeEvent.SetLight(3, 1001L))
        assertTrue(a.state.faceBright > b.state.faceBright)
        assertEquals(540, a.state.faceBright)
        assertEquals(420, b.state.faceBright)
    }

    @Test
    fun `corner light lifts face brightness`() {
        val a = FoldshadeHost()
        a.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        a.dispatch(FoldshadeEvent.SetLight(7, 1001L))
        val b = FoldshadeHost()
        b.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        b.dispatch(FoldshadeEvent.SetLight(3, 1001L))
        assertTrue(a.state.faceBright > b.state.faceBright)
    }

    @Test
    fun `set light before side known is rejected as empty`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetLight(2, 1001L))
        assertEquals(FoldshadeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `repeated side is idempotent`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        h.dispatch(FoldshadeEvent.SetSide(40, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FoldshadeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(7, 1001L))
        h.dispatch(FoldshadeEvent.Reset)
        assertEquals(FoldshadeStage.Empty, h.stage)
        assertEquals(0, h.state.faceBright)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `huge side clamps brightness at floor zero`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(1000, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(3, 1001L))
        assertEquals(0, h.state.faceBright)
        assertEquals(0, h.state.backBright)
        assertFalse(h.state.highlight)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(1500, 1000L))
        h.dispatch(FoldshadeEvent.SetSide(1500, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FoldshadeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `环向中段差值高光阈值边界小边亮度封顶回查`() {
        val mid = FoldshadeHost()
        mid.dispatch(FoldshadeEvent.SetSide(40, 1L))
        mid.dispatch(FoldshadeEvent.SetLight(5, 2L))
        assertEquals(740, mid.state.faceBright)
        val mirror = FoldshadeHost()
        mirror.dispatch(FoldshadeEvent.SetSide(40, 1L))
        mirror.dispatch(FoldshadeEvent.SetLight(1, 2L))
        assertEquals(740, mirror.state.faceBright)

        val below = FoldshadeHost()
        below.dispatch(FoldshadeEvent.SetSide(23, 1L))
        below.dispatch(FoldshadeEvent.SetLight(7, 2L))
        assertFalse(below.state.highlight)
        val atThreshold = FoldshadeHost()
        atThreshold.dispatch(FoldshadeEvent.SetSide(24, 1L))
        atThreshold.dispatch(FoldshadeEvent.SetLight(7, 2L))
        assertTrue(atThreshold.state.highlight)

        val cap = FoldshadeHost()
        cap.dispatch(FoldshadeEvent.SetSide(1, 1L))
        cap.dispatch(FoldshadeEvent.SetLight(7, 2L))
        assertEquals(1000, cap.state.faceBright)
        assertEquals(550, cap.state.backBright)
    }

    @Test
    fun `综合批次分桶计数复位保留统计与时刻回带`() {
        val h = FoldshadeHost()
        h.dispatch(FoldshadeEvent.SetSide(40, 1000L))
        h.dispatch(FoldshadeEvent.SetLight(7, 1001L))
        h.dispatch(FoldshadeEvent.SetSide(40, 1002L))
        h.dispatch(FoldshadeEvent.SetLight(7, 1003L))
        h.dispatch(FoldshadeEvent.SetSide(1500, 1004L))
        h.dispatch(FoldshadeEvent.SetSide(0, 1005L))
        h.dispatch(FoldshadeEvent.SetLight(2, 1006L))
        h.dispatch(FoldshadeEvent.SetSide(-3, 1007L))
        val s = h.stats
        assertEquals(8, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(2, s.emptyCount)
        assertEquals(2, s.idempotentCount)
        assertEquals(3, s.successCount)
        assertEquals(1, s.failedCount)
        // SetLight 在 side 未知时 reject 不回带（Host.kt:149-153）；负 side fail 不回带（:107-109）；末次合法打点=1005
        assertEquals(1005L, s.lastSeenMs)

        h.dispatch(FoldshadeEvent.Reset)
        assertEquals(8, h.stats.eventTotal)
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(FoldshadeStage.Empty, h.stage)
    }
}
