package io.legado.app.core.host.shelfcrossette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷草托纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcrossetteHostTest {

    private fun host() = ShelfcrossetteHost()

    private fun curls(h: ShelfcrossetteHost, n: Int) {
        h.dispatch(ShelfcrossetteEvent.SetCurls(n))
    }

    private fun outrigger(h: ShelfcrossetteHost, v: Float) {
        h.dispatch(ShelfcrossetteEvent.SetOutrigger(v))
    }

    @Test
    fun `initial state empty with zero spread`() {
        val h = host()
        assertFalse(h.state.snapped)
        assertEquals(0f, h.state.spread, 1e-6f)
        assertEquals(1, h.state.spec.curlTurns)
        assertEquals(5f, h.state.spec.outriggerMm, 1e-6f)
        assertEquals(ShelfcrossetteStage.Empty, h.stage)
    }

    @Test
    fun `set curls ready with plain mark`() {
        val h = host()
        curls(h, 4)
        assertEquals(4, h.state.spec.curlTurns)
        assertEquals(ShelfcrossetteMark.PLAIN, h.lastMark)
        assertEquals(ShelfcrossetteStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.26388889f, h.state.spread, 1e-6f)
    }

    @Test
    fun `set outrigger after curls ready`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 60f)
        assertEquals(60f, h.state.spec.outriggerMm, 1e-6f)
        assertEquals(ShelfcrossetteMark.PLAIN, h.lastMark)
        assertEquals(ShelfcrossetteStage.Ready, h.stage)
        assertEquals(0.41666667f, h.state.spread, 1e-6f)
    }

    @Test
    fun `curls below min clamped to one`() {
        val h = host()
        curls(h, 0)
        assertEquals(1, h.state.spec.curlTurns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcrossetteMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcrossetteStage.Degraded, h.stage)
    }

    @Test
    fun `curls above max clamped to eight`() {
        val h = host()
        curls(h, 40)
        assertEquals(8, h.state.spec.curlTurns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcrossetteStage.Degraded, h.stage)
    }

    @Test
    fun `outrigger below min clamped to five`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 0f)
        assertEquals(5f, h.state.spec.outriggerMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcrossetteMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcrossetteStage.Degraded, h.stage)
    }

    @Test
    fun `outrigger above max clamped to one eighty`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 300f)
        assertEquals(180f, h.state.spec.outriggerMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcrossetteStage.Degraded, h.stage)
    }

    @Test
    fun `outrigger above gate snaps and degrades`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 160f)
        assertTrue(h.state.snapped)
        assertEquals(1, h.stats.snappedCount)
        assertEquals(ShelfcrossetteMark.SNAPPED, h.lastMark)
        assertEquals(ShelfcrossetteStage.Degraded, h.stage)
    }

    @Test
    fun `outrigger equal gate stays unsnapped`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 150f)
        assertFalse(h.state.snapped)
        assertEquals(0, h.stats.snappedCount)
        assertEquals(ShelfcrossetteStage.Ready, h.stage)
    }

    @Test
    fun `repeat same values idempotent`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 60f)
        curls(h, 4)
        assertEquals(1, h.stats.idempotentCount)
        // 两条合规事件各计一次 success：幂等早退在 when 之前（主件 ShelfcrossetteHost.kt:121-125），不再增 successCount。
        assertEquals(2, h.stats.successCount)
        assertEquals(ShelfcrossetteMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `outrigger before curls rejected stays empty`() {
        val h = host()
        outrigger(h, 60f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcrossetteMark.REJECTED, h.lastMark)
        assertEquals(ShelfcrossetteStage.Empty, h.stage)
    }

    @Test
    fun `nan outrigger fails invalid`() {
        val h = host()
        curls(h, 4)
        outrigger(h, Float.NaN)
        assertEquals(ShelfcrossetteMark.INVALID, h.lastMark)
        assertEquals(ShelfcrossetteStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite outrigger fails invalid`() {
        val h = host()
        curls(h, 4)
        outrigger(h, Float.POSITIVE_INFINITY)
        assertEquals(ShelfcrossetteStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 160f)
        h.dispatch(ShelfcrossetteEvent.Reset)
        assertFalse(h.state.snapped)
        assertEquals(0f, h.state.spread, 1e-6f)
        assertEquals(ShelfcrossetteStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max spread reaches one`() {
        val h = host()
        curls(h, 8)
        outrigger(h, 180f)
        assertEquals(1f, h.state.spread, 1e-6f)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        curls(h, 4)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["snappedCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    // 主路径：圈数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `curls equal lower bound clamps neither`() {
        val h = host()
        curls(h, 1)
        assertEquals(1, h.state.spec.curlTurns)
        assertEquals(ShelfcrossetteMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：出挑长度等于上限 180mm 不钳制，不计 clamped。
    @Test
    fun `outrigger equal upper bound clamps neither`() {
        val h = host()
        curls(h, 4)
        outrigger(h, 180f)
        assertEquals(180f, h.state.spec.outriggerMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
