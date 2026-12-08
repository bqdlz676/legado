package io.legado.app.core.host.shelfscotia

import io.legado.app.core.host.shelfscotia.ShelfscotiaEvent
import io.legado.app.core.host.shelfscotia.ShelfscotiaHost
import io.legado.app.core.host.shelfscotia.ShelfscotiaMark
import io.legado.app.core.host.shelfscotia.ShelfscotiaStage
import io.legado.app.core.host.shelfscotia.ShelfscotiaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凹圆线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfscotiaHostTest {

    private fun host(): ShelfscotiaHost = ShelfscotiaHost()

    @Test
    fun `fresh host starts empty with zero shadow and no pool`() {
        val h = host()
        assertEquals(ShelfscotiaStage.Empty, h.stage)
        assertEquals(0f, h.state.shadow, 1e-4f)
        assertFalse(h.state.pooled)
    }

    @Test
    fun `set depth seeds condition and leaves host non empty`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        assertTrue(h.stage != ShelfscotiaStage.Empty)
        assertEquals(20f, h.state.spec.grooveDepthMm, 1e-4f)
    }

    @Test
    fun `ready compliant spec yields partial shadow without pool`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(45f))
        // 20/40×0.6 + (90−45)/85×0.4 = 0.3 + 0.2118 ≈ 0.5118，不判积水。
        assertEquals(0.5118f, h.state.shadow, 1e-3f)
        assertFalse(h.state.pooled)
        assertEquals(ShelfscotiaStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `depth below two clamps to two and counts clamped`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(-1f))
        assertEquals(2f, h.state.spec.grooveDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfscotiaMark.CLAMPED, h.lastMark)
        assertEquals(ShelfscotiaStage.Degraded, h.stage)
    }

    @Test
    fun `depth above forty clamps to forty`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(55f))
        assertEquals(40f, h.state.spec.grooveDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `radius below five clamps to five`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(2f))
        assertEquals(5f, h.state.spec.curvatureRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfscotiaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `radius above ninety clamps to ninety`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(120f))
        assertEquals(90f, h.state.spec.curvatureRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `deep groove and tight radius pool and saturate shadow`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(40f))
        h.dispatch(ShelfscotiaEvent.SetRadius(5f))
        assertTrue(h.state.pooled)
        assertEquals(1f, h.state.shadow, 1e-4f)
        assertEquals(1, h.stats.pooledCount)
        assertEquals(ShelfscotiaMark.POOLED, h.lastMark)
        assertEquals(ShelfscotiaStage.Degraded, h.stage)
    }

    @Test
    fun `depth event keeps pooled without double count`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(40f))
        h.dispatch(ShelfscotiaEvent.SetRadius(5f))
        assertTrue(h.state.pooled)
        h.dispatch(ShelfscotiaEvent.SetDepth(35f))
        assertTrue(h.state.pooled)
        assertEquals(1, h.stats.pooledCount)
    }

    @Test
    fun `pooled clears then re-enters counts second time`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(40f))
        h.dispatch(ShelfscotiaEvent.SetRadius(5f))
        assertEquals(1, h.stats.pooledCount)
        h.dispatch(ShelfscotiaEvent.SetRadius(40f))
        assertFalse(h.state.pooled)
        h.dispatch(ShelfscotiaEvent.SetRadius(5f))
        assertTrue(h.state.pooled)
        assertEquals(2, h.stats.pooledCount)
    }

    @Test
    fun `depth equal radius does not pool`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(10f))
        h.dispatch(ShelfscotiaEvent.SetRadius(10f))
        // 严格大于才积水，闸门等号不成立。
        assertFalse(h.state.pooled)
        assertEquals(0, h.stats.pooledCount)
    }

    @Test
    fun `repeating same depth and radius is idempotent`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(45f))
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(45f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ShelfscotiaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed depth is not idempotent`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(45f))
        h.dispatch(ShelfscotiaEvent.SetDepth(28f))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `radius before depth is rejected and stays empty`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetRadius(45f))
        assertEquals(ShelfscotiaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfscotiaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetDepth(Float.NaN))
        assertEquals(ShelfscotiaStage.Failed, h.stage)
        assertNotNull(h.reason)
        h.dispatch(ShelfscotiaEvent.SetDepth(15f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfscotiaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite radius enters failed`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(Float.POSITIVE_INFINITY))
        assertEquals(ShelfscotiaStage.Failed, h.stage)
        assertNotNull(h.reason)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(40f))
        h.dispatch(ShelfscotiaEvent.SetRadius(5f))
        h.dispatch(ShelfscotiaEvent.Reset)
        assertEquals(ShelfscotiaStage.Empty, h.stage)
        assertEquals(0f, h.state.shadow, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(55f))
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        assertEquals(ShelfscotiaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(55f))
        h.dispatch(ShelfscotiaEvent.SetRadius(45f))
        h.dispatch(ShelfscotiaEvent.SetRadius(45f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfscotiaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：槽深等于下限 2mm 不钳制，回读槽深，不计 clamped。
    @Test
    fun `depth equal lower bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(2f))
        assertEquals(2f, h.state.spec.grooveDepthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：曲率半径等于上限 90mm 不钳制，回读半径，不计 clamped。
    @Test
    fun `radius equal upper bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfscotiaEvent.SetDepth(20f))
        h.dispatch(ShelfscotiaEvent.SetRadius(90f))
        assertEquals(90f, h.state.spec.curvatureRadiusMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
