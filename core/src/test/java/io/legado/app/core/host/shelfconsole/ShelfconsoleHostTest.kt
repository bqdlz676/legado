package io.legado.app.core.host.shelfconsole

import io.legado.app.core.host.shelfconsole.ShelfconsoleEvent
import io.legado.app.core.host.shelfconsole.ShelfconsoleHost
import io.legado.app.core.host.shelfconsole.ShelfconsoleMark
import io.legado.app.core.host.shelfconsole.ShelfconsoleStage
import io.legado.app.core.host.shelfconsole.ShelfconsoleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架托台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfconsoleHostTest {

    @Test
    fun `fresh host starts empty with zero depth`() {
        val h = ShelfconsoleHost()
        assertEquals(ShelfconsoleStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 0.0001f)
        assertFalse(h.state.tilted)
    }

    @Test
    fun `moderate brackets and projection lands ready with computed depth`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(0.5f))
        assertEquals(ShelfconsoleStage.Ready, h.stage)
        assertEquals(0.5f, h.state.depth, 0.0001f)
        assertFalse(h.state.tilted)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `brackets above sixteen clamps to max`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(20))
        assertEquals(16, h.state.spec.bracketCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfconsoleStage.Degraded, h.stage)
    }

    @Test
    fun `brackets below one clamps to min`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(0))
        assertEquals(1, h.state.spec.bracketCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection above one clamps to max`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(1.5f))
        assertEquals(1f, h.state.spec.projectionRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection below zero clamps to min`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(-0.3f))
        assertEquals(0f, h.state.spec.projectionRatio, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high projection marks tilted`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(0.95f))
        assertTrue(h.state.tilted)
        assertEquals(1, h.stats.tiltedCount)
        assertEquals(ShelfconsoleStage.Degraded, h.stage)
    }

    @Test
    fun `projection exactly gate is not tilted`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(0.8f))
        assertFalse(h.state.tilted)
        assertEquals(0, h.stats.tiltedCount)
        assertEquals(ShelfconsoleStage.Ready, h.stage)
    }

    @Test
    fun `repeated brackets event is idempotent`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(0.5f))
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfconsoleMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated projection event is idempotent`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(0.5f))
        val before = h.stats.successCount
        h.dispatch(ShelfconsoleEvent.SetProjection(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfconsoleMark.IDEMPOTENT, h.lastMark)
        // 幂等分支落 when 内部，合规事件仍计一次 success（主件 ShelfconsoleHost.kt:180-187、190），successCount=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(0.5f))
        h.dispatch(ShelfconsoleEvent.Reset)
        assertEquals(ShelfconsoleStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfconsoleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `projection event before brackets is rejected`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetProjection(0.5f))
        assertEquals(ShelfconsoleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfconsoleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite projection lands failed and later events rejected`() {
        val h = ShelfconsoleHost()
        // 补前置：先设托台数，绕过「未设托台出挑被拒」闸（主件 ShelfconsoleHost.kt:174-177），非有限值才进 fail 分支。
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(Float.NaN))
        assertEquals(ShelfconsoleStage.Failed, h.stage)
        assertEquals(ShelfconsoleMark.INVALID, h.lastMark)
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        assertEquals(ShelfconsoleStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `full bracket and full projection saturates depth at one`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(16))
        h.dispatch(ShelfconsoleEvent.SetProjection(1f))
        assertEquals(1f, h.state.depth, 0.0001f)
        assertTrue(h.state.tilted)
    }

    // 主路径：托台数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `brackets equal lower bound clamps neither`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(1))
        assertEquals(1, h.state.spec.bracketCount)
        assertEquals(ShelfconsoleMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：出挑比等于上限 1 不钳制，不计 clamped。
    @Test
    fun `projection equal upper bound clamps neither`() {
        val h = ShelfconsoleHost()
        h.dispatch(ShelfconsoleEvent.SetBrackets(8))
        h.dispatch(ShelfconsoleEvent.SetProjection(1f))
        assertEquals(1f, h.state.spec.projectionRatio, 0.0001f)
        assertEquals(0, h.stats.clampedCount)
    }
}
