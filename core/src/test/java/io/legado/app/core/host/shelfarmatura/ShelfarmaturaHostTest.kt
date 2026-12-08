package io.legado.app.core.host.shelfarmatura

import io.legado.app.core.host.shelfarmatura.ShelfarmaturaEvent
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaHost
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaMark
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaStage
import io.legado.app.core.host.shelfarmatura.ShelfarmaturaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 承重骨架状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfarmaturaHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfarmaturaHost()
        assertEquals(ShelfarmaturaStage.Empty, h.stage)
        assertEquals(0f, h.state.integrity, 1e-4f)
        assertFalse(h.state.missingMember)
    }

    @Test
    fun `set members and stiffness yields ready integrity zero five`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        assertEquals(ShelfarmaturaStage.Ready, h.stage)
        assertEquals(0.5f, h.state.integrity, 1e-4f)
        assertFalse(h.state.missingMember)
    }

    @Test
    fun `integrity caps at one`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(60))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(1f))
        assertEquals(1.0f, h.state.integrity, 1e-4f)
        assertFalse(h.state.missingMember)
    }

    @Test
    fun `members below min and above max are clamped and degraded`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(-1))
        assertEquals(3, h.state.spec.memberCount)
        h.dispatch(ShelfarmaturaEvent.SetMembers(70))
        assertEquals(60, h.state.spec.memberCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfarmaturaStage.Degraded, h.stage)
    }

    @Test
    fun `stiffness below min and above max are clamped and degraded`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(-0.2f))
        assertEquals(0f, h.state.spec.nodeStiffness, 1e-4f)
        h.dispatch(ShelfarmaturaEvent.SetStiffness(1.2f))
        assertEquals(1f, h.state.spec.nodeStiffness, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfarmaturaStage.Degraded, h.stage)
    }

    @Test
    fun `few members missing and degrades`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(4))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        assertTrue(h.state.missingMember)
        assertEquals(1, h.stats.missingCount)
        assertEquals(ShelfarmaturaMark.MISSING, h.lastMark)
        assertEquals(ShelfarmaturaStage.Degraded, h.stage)
    }

    @Test
    fun `missing boundary excludes exactly six members`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(6))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        assertFalse(h.state.missingMember)
        assertEquals(0, h.stats.missingCount)
    }

    @Test
    fun `repeated identical members is idempotent`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfarmaturaMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical stiffness is idempotent`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfarmaturaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting stiffness before members stays empty`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        assertEquals(ShelfarmaturaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfarmaturaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        h.dispatch(ShelfarmaturaEvent.Reset)
        assertEquals(ShelfarmaturaStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite stiffness enters failed and later events rejected`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetStiffness(Float.POSITIVE_INFINITY))
        assertEquals(ShelfarmaturaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfarmaturaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan stiffness enters failed`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetStiffness(Float.NaN))
        assertEquals(ShelfarmaturaStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(-1))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfarmaturaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：构件数等于下限 3 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `members equal lower bound clamps neither`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(3))
        assertEquals(3, h.state.spec.memberCount)
        assertEquals(ShelfarmaturaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：节点刚度等于上限 1 不钳制，不计 clamped。
    @Test
    fun `stiffness equal upper bound clamps neither`() {
        val h = ShelfarmaturaHost()
        h.dispatch(ShelfarmaturaEvent.SetMembers(30))
        h.dispatch(ShelfarmaturaEvent.SetStiffness(1f))
        assertEquals(1f, h.state.spec.nodeStiffness, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
