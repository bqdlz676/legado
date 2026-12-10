package io.legado.app.core.host.shelfvellum

import io.legado.app.core.host.shelfvellum.ShelfvellumEvent
import io.legado.app.core.host.shelfvellum.ShelfvellumHost
import io.legado.app.core.host.shelfvellum.ShelfvellumMark
import io.legado.app.core.host.shelfvellum.ShelfvellumStage
import io.legado.app.core.host.shelfvellum.ShelfvellumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 犊皮衬状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfvellumHostTest {

    @Test
    fun `fresh host starts empty with zero yellowing and rough`() {
        val h = ShelfvellumHost()
        assertEquals(ShelfvellumStage.Empty, h.stage)
        assertEquals(0f, h.state.yellowing, 1e-6f)
        assertEquals(0f, h.state.rough, 1e-6f)
    }

    @Test
    fun `set year with default unlit lands degraded and dulls rough`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        assertEquals(ShelfvellumStage.Degraded, h.stage)
        assertEquals(1900, h.state.spec.year)
        assertEquals(0.63f, h.state.yellowing, 1e-6f)
        assertEquals(0.30f, h.state.rough, 1e-6f)
    }

    @Test
    fun `set lit true after year lands ready with rough baseline`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        h.dispatch(ShelfvellumEvent.SetLit(true))
        assertEquals(ShelfvellumStage.Ready, h.stage)
        assertEquals(0.45f, h.state.rough, 1e-6f)
    }

    @Test
    fun `unknown year zero normalizes to two thousand and counts invalid`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(0))
        assertEquals(2000, h.state.spec.year)
        assertEquals(0.13f, h.state.yellowing, 1e-6f)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ShelfvellumStage.Degraded, h.stage)
        assertEquals(ShelfvellumMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative year also normalizes as unknown and counts invalid`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(-5))
        assertEquals(2000, h.state.spec.year)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `yellowing clamps to one for ancient year`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1800))
        assertEquals(1f, h.state.yellowing, 1e-6f)
    }

    @Test
    fun `yellowing clamps to zero for future year`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(2030))
        assertEquals(0f, h.state.yellowing, 1e-6f)
    }

    @Test
    fun `lit false dulls rough and counts dulled`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        h.dispatch(ShelfvellumEvent.SetLit(true))
        h.dispatch(ShelfvellumEvent.SetLit(false))
        assertEquals(0.30f, h.state.rough, 1e-6f)
        assertEquals(1, h.stats.dulledCount)
        assertEquals(ShelfvellumMark.DULLED, h.lastMark)
    }

    @Test
    fun `repeated identical year is idempotent and does not bump success`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        val successBefore = h.stats.successCount
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(successBefore, h.stats.successCount)
        assertEquals(ShelfvellumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated identical lit is idempotent`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        h.dispatch(ShelfvellumEvent.SetLit(true))
        h.dispatch(ShelfvellumEvent.SetLit(true))
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `rough stays within zero to sixty bounds after dulling`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        assertTrue(h.state.rough >= 0f && h.state.rough <= 0.6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1900))
        h.dispatch(ShelfvellumEvent.SetLit(false))
        h.dispatch(ShelfvellumEvent.Reset)
        assertEquals(ShelfvellumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.year)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = ShelfvellumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：年代等于基准年 2026，泛黄度下限 0 等号不钳制，回读 0。
    @Test
    fun `year at base year keeps zero yellowing`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(2026))
        assertEquals(0f, h.state.yellowing, 1e-6f)
        assertEquals(2026, h.state.spec.year)
    }

    // 边界：年代 1826 泛黄度正好满格 1，上限等号不钳制，回读 1。
    @Test
    fun `year at full yellowing boundary keeps one`() {
        val h = ShelfvellumHost()
        h.dispatch(ShelfvellumEvent.SetYear(1826))
        assertEquals(1f, h.state.yellowing, 1e-6f)
    }
}
