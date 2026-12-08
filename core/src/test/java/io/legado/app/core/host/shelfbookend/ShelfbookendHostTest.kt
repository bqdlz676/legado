package io.legado.app.core.host.shelfbookend

import io.legado.app.core.host.shelfbookend.BookendSpec
import io.legado.app.core.host.shelfbookend.ShelfbookendEvent
import io.legado.app.core.host.shelfbookend.ShelfbookendHost
import io.legado.app.core.host.shelfbookend.ShelfbookendMark
import io.legado.app.core.host.shelfbookend.ShelfbookendStage
import io.legado.app.core.host.shelfbookend.ShelfbookendStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书挡状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbookendHostTest {

    private fun hostWithThickness(vararg thickness: Float): ShelfbookendHost {
        val h = ShelfbookendHost()
        h.dispatch(ShelfbookendEvent.DataReady(thickness.toList()))
        return h
    }

    @Test
    fun `fresh host starts empty with zero thickness and no bookends`() {
        val h = ShelfbookendHost()
        assertEquals(ShelfbookendStage.Empty, h.stage)
        assertEquals(0f, h.state.totalThickness, 1e-4f)
        assertTrue(h.state.specs.isEmpty())
    }

    @Test
    fun `single clean book lands ready with no divider`() {
        val h = hostWithThickness(10f)
        assertEquals(ShelfbookendStage.Ready, h.stage)
        assertEquals(10f, h.state.totalThickness, 1e-4f)
        assertTrue(h.state.specs.isEmpty())
    }

    @Test
    fun `thickness below three clamps to three and counts clamped`() {
        val h = hostWithThickness(1f, 20f)
        assertEquals(23f, h.state.totalThickness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfbookendStage.Degraded, h.stage)
    }

    @Test
    fun `thickness above sixty clamps to sixty and counts clamped`() {
        val h = hostWithThickness(10f, 99f)
        assertEquals(60f, h.state.specs.let { _ -> h.state.totalThickness }, 1e-4f)
        assertEquals(70f, h.state.totalThickness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `cumulative up to exactly three hundred places no divider`() {
        val h = hostWithThickness(100f, 100f, 100f)
        assertTrue(h.state.specs.isEmpty())
        assertEquals(0, h.stats.placedCount)
        // 100>60 三本各越上限钳制，clamped 置粘性降级（主件 ShelfbookendHost.kt:120-123、152-156），stage 落 Degraded。
        assertEquals(ShelfbookendStage.Degraded, h.stage)
    }

    @Test
    fun `overflow past three hundred places one bookend and counts placed`() {
        val h = hostWithThickness(100f, 100f, 100f, 60f)
        assertEquals(1, h.state.specs.size)
        assertEquals(3, h.state.specs[0].afterBook)
        assertEquals(1, h.stats.placedCount)
        assertEquals(ShelfbookendMark.PLACED, h.lastMark)
    }

    @Test
    fun `tilt shrinks toward right and stays inside zero point zero two`() {
        val h = hostWithThickness(80f, 80f, 80f, 80f, 80f, 80f, 80f, 80f)
        assertEquals(2, h.state.specs.size)
        assertEquals(3, h.state.specs[0].afterBook)
        assertEquals(0.004f, h.state.specs[0].tilt, 1e-6f)
        assertEquals(6, h.state.specs[1].afterBook)
        assertEquals(0.004f, h.state.specs[1].tilt, 1e-6f)
        assertTrue(h.state.specs.all { it.tilt in 0f..0.02f })
    }

    @Test
    fun `more than four bookends keep last four and count trimmed`() {
        val h = ShelfbookendHost()
        h.dispatch(ShelfbookendEvent.DataReady(List(31) { 60f }))
        assertEquals(4, h.state.specs.size)
        assertEquals(2, h.stats.trimmedCount)
        assertEquals(15, h.state.specs[0].afterBook)
        assertEquals(30, h.state.specs[3].afterBook)
        assertEquals(ShelfbookendStage.Degraded, h.stage)
        assertEquals(ShelfbookendMark.TRIMMED, h.lastMark)
    }

    @Test
    fun `empty thickness list is rejected and stays empty`() {
        val h = ShelfbookendHost()
        h.dispatch(ShelfbookendEvent.DataReady(emptyList()))
        assertEquals(ShelfbookendStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbookendMark.REJECTED, h.lastMark)
        assertTrue(h.state.specs.isEmpty())
    }

    @Test
    fun `total thickness sums clamped values`() {
        val h = hostWithThickness(2f, 70f, 15f)
        assertEquals(3f + 60f + 15f, h.state.totalThickness, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithThickness(80f, 80f, 80f, 80f)
        h.dispatch(ShelfbookendEvent.Reset)
        assertEquals(ShelfbookendStage.Empty, h.stage)
        assertTrue(h.state.specs.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.placedCount > 0)
    }

    @Test
    fun `non finite thickness enters failed and later events are rejected`() {
        val h = ShelfbookendHost()
        h.dispatch(ShelfbookendEvent.DataReady(listOf(Float.NaN)))
        assertEquals(ShelfbookendStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfbookendEvent.DataReady(listOf(10f)))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbookendMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite thickness also enters failed`() {
        val h = ShelfbookendHost()
        h.dispatch(ShelfbookendEvent.DataReady(listOf(Float.POSITIVE_INFINITY)))
        assertEquals(ShelfbookendStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithThickness(1f, 80f, 80f, 80f, 80f)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertTrue(snap["placedCount"]!! > 0)
        val emptySnap = ShelfbookendStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `second data ready replaces prior bookends`() {
        val h = hostWithThickness(80f, 80f, 80f, 80f)
        assertEquals(1, h.state.specs.size)
        h.dispatch(ShelfbookendEvent.DataReady(listOf(10f, 10f)))
        assertTrue(h.state.specs.isEmpty())
        assertEquals(20f, h.state.totalThickness, 1e-4f)
    }

    @Test
    fun `bookend spec exposes index and tilt together`() {
        val h = hostWithThickness(100f, 100f, 100f, 60f)
        val spec: BookendSpec = h.state.specs[0]
        assertEquals(3, spec.afterBook)
        assertEquals(0f, spec.tilt, 1e-6f)
    }

    // 主路径：书厚等于下限 3mm 不钳制，不计 clamped，不落挡。
    @Test
    fun `thickness equal lower bound clamps neither`() {
        val h = hostWithThickness(3f)
        assertEquals(3f, h.state.totalThickness, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
        assertTrue(h.state.specs.isEmpty())
    }

    // 边界：书厚等于上限 60mm 不钳制，不计 clamped。
    @Test
    fun `thickness equal upper bound clamps neither`() {
        val h = hostWithThickness(60f)
        assertEquals(60f, h.state.totalThickness, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
