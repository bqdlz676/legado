package io.legado.app.core.host.bleedhalo

import io.legado.app.core.host.bleedhalo.BleedhaloHost
import io.legado.app.core.host.bleedhalo.HaloEvent
import io.legado.app.core.host.bleedhalo.HaloMark
import io.legado.app.core.host.bleedhalo.HaloStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 光晕状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BleedhaloHostTest {

    @Test
    fun `fresh host starts empty with one outer diameter and seven hundred ink`() {
        val h = BleedhaloHost()
        assertEquals(HaloStage.Empty, h.stage)
        assertEquals(1, h.state.outerDiameter)
        assertEquals(0, h.state.halfExtent)
        assertFalse(h.state.coversLine)
        assertEquals(700, h.state.suggestedInk)
    }

    @Test
    fun `zero radius leaves halo at stroke width and seven hundred ink`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(0))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(20))
        assertEquals(20, h.state.outerDiameter)
        assertEquals(10, h.state.halfExtent)
        assertFalse(h.state.coversLine)
        assertEquals(700, h.state.suggestedInk)
    }

    @Test
    fun `ten radius half extent twenty five does not cover thirty line`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(10))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(30))
        assertEquals(50, h.state.outerDiameter)
        assertEquals(25, h.state.halfExtent)
        assertFalse(h.state.coversLine)
        assertEquals(710, h.state.suggestedInk)
    }

    @Test
    fun `twenty radius half extent forty covers thirty line and drops ink`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(20))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(30))
        assertEquals(80, h.state.outerDiameter)
        assertEquals(40, h.state.halfExtent)
        assertTrue(h.state.coversLine)
        assertEquals(480, h.state.suggestedInk)
        // SetRadius/SetStroke/SetLineSpacing 三事件 coversLine 均命中，coversCount 累计 3（Host:162/:201/:240）。
        assertEquals(3, h.stats.coversCount)
        assertEquals(HaloStage.Degraded, h.stage)
        assertEquals(HaloMark.COVERS, h.lastMark)
    }

    @Test
    fun `half extent equal to line spacing counts as covering`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(10))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(25))
        assertEquals(25, h.state.halfExtent)
        assertTrue(h.state.coversLine)
        assertEquals(490, h.state.suggestedInk)
    }

    @Test
    fun `zero stroke is clamped to one`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(0))
        h.dispatch(HaloEvent.SetStroke(0))
        h.dispatch(HaloEvent.SetLineSpacing(20))
        assertEquals(1, h.state.spec.stroke)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.coversLine)
    }

    @Test
    fun `zero line spacing is clamped to one and halo still covers`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(20))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(0))
        assertEquals(1, h.state.spec.lineSpacing)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.coversLine)
    }

    @Test
    fun `radius above upper bound is clamped to two hundred`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(300))
        h.dispatch(HaloEvent.SetStroke(100))
        h.dispatch(HaloEvent.SetLineSpacing(2000))
        assertEquals(200, h.state.spec.radius)
        assertEquals(700, h.state.outerDiameter)
        assertEquals(350, h.state.halfExtent)
        assertFalse(h.state.coversLine)
        assertEquals(900, h.state.suggestedInk)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeated same radius after stroke set is idempotent`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(10))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(30))
        h.dispatch(HaloEvent.SetRadius(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `stroke reported before radius is rejected and stays empty`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetStroke(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(HaloMark.REJECTED, h.lastMark)
        assertEquals(HaloStage.Empty, h.stage)
    }

    @Test
    fun `invalidate moves host to failed with reason`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.Invalidate("光晕输入无法收口"))
        assertEquals(HaloStage.Failed, h.stage)
        assertEquals(HaloMark.INVALID, h.lastMark)
        assertEquals("光晕输入无法收口", h.reason)
    }

    @Test
    fun `events after failed are rejected and state unchanged`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.Invalidate("坏数据"))
        h.dispatch(HaloEvent.SetRadius(40))
        // Failed 态后续 SetRadius 走 reject() 计 rejectedCount（Host:137-138/:301-303）。
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(HaloStage.Failed, h.stage)
        assertEquals(0, h.state.outerDiameter)
    }

    @Test
    fun `reset returns to empty while event totals persist`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(20))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(30))
        h.dispatch(HaloEvent.Reset)
        assertEquals(HaloStage.Empty, h.stage)
        assertEquals(1, h.state.outerDiameter)
        assertEquals(4, h.stats.eventTotal)
    }

    @Test
    fun `max radius covering a tight line suggests three hundred ink`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(200))
        h.dispatch(HaloEvent.SetStroke(1))
        h.dispatch(HaloEvent.SetLineSpacing(1))
        assertEquals(601, h.state.outerDiameter)
        assertEquals(300, h.state.halfExtent)
        assertTrue(h.state.coversLine)
        assertEquals(300, h.state.suggestedInk)
    }

    @Test
    fun `stroke above upper bound is clamped to one hundred`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(0))
        h.dispatch(HaloEvent.SetStroke(101))
        h.dispatch(HaloEvent.SetLineSpacing(20))
        assertEquals(100, h.state.spec.stroke)
        assertEquals(50, h.state.halfExtent)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `line spacing above upper bound is clamped to two thousand`() {
        val h = BleedhaloHost()
        h.dispatch(HaloEvent.SetRadius(10))
        h.dispatch(HaloEvent.SetStroke(20))
        h.dispatch(HaloEvent.SetLineSpacing(2001))
        assertEquals(2000, h.state.spec.lineSpacing)
        assertFalse(h.state.coversLine)
        assertEquals(1, h.stats.clampedCount)
    }
}
