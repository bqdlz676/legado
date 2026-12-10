package io.legado.app.core.host.gutterauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四边留白推荐单测：正例（三档系数、上下对称、外大内小）/ 边界（取整截断、
 * 超界收缩、订口不为负）/ 非法（档位越界、字号非正、画布非正）三类齐，
 * 断言均为具体值。
 */
class GutterAutoHostTest {

    private fun host() = GutterAutoHost()

    private fun model(
        fontSize: Int,
        lineTier: Int,
        canvasWidth: Long = 1000L,
        canvasHeight: Long = 1600L
    ) = GutterAutoModel(fontSize, lineTier, canvasWidth, canvasHeight, 1700000000000L)

    @Test
    fun `ready medium tier yields balanced margins`() {
        val state = host().resolve(model(20, 2))
        assertTrue(state is GutterAutoState.Ready)
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(6L, stats.top)
        assertEquals(6L, stats.bottom)
        assertEquals(8L, stats.outer)
        assertEquals(4L, stats.inner)
        assertTrue(stats.symmetric)
    }

    @Test
    fun `tight tier narrows top margin`() {
        val state = host().resolve(model(20, 1))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(4L, stats.top)
        assertEquals(4L, stats.bottom)
        assertEquals(6L, stats.outer)
        assertEquals(2L, stats.inner)
    }

    @Test
    fun `loose tier widens top margin`() {
        val state = host().resolve(model(20, 3))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(8L, stats.top)
        assertEquals(8L, stats.bottom)
        assertEquals(10L, stats.outer)
        assertEquals(6L, stats.inner)
    }

    @Test
    fun `top and bottom stay symmetric`() {
        val state = host().resolve(model(20, 2))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(stats.top, stats.bottom)
        assertTrue(stats.symmetric)
    }

    @Test
    fun `outer margin stays larger than inner`() {
        val state = host().resolve(model(20, 2))
        val stats = (state as GutterAutoState.Ready).stats
        assertTrue(stats.outer > stats.inner)
    }

    @Test
    fun `percentage truncates to integer`() {
        val state = host().resolve(model(21, 2))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(6L, stats.top)
        assertEquals(8L, stats.outer)
        assertEquals(4L, stats.inner)
    }

    @Test
    fun `zero tier is failed`() {
        val state = host().resolve(model(20, 0))
        assertTrue(state is GutterAutoState.Failed)
    }

    @Test
    fun `four tier is failed`() {
        val state = host().resolve(model(20, 4))
        assertTrue(state is GutterAutoState.Failed)
    }

    @Test
    fun `negative tier is failed`() {
        val state = host().resolve(model(20, -2))
        assertTrue(state is GutterAutoState.Failed)
    }

    @Test
    fun `zero font size is empty`() {
        val state = host().resolve(model(0, 2))
        assertTrue(state is GutterAutoState.Empty)
    }

    @Test
    fun `negative font size is empty`() {
        val state = host().resolve(model(-3, 2))
        assertTrue(state is GutterAutoState.Empty)
    }

    @Test
    fun `zero canvas width is failed`() {
        val state = host().resolve(model(20, 2, 0L, 1600L))
        assertTrue(state is GutterAutoState.Failed)
    }

    @Test
    fun `zero canvas height is failed`() {
        val state = host().resolve(model(20, 2, 1000L, 0L))
        assertTrue(state is GutterAutoState.Failed)
    }

    @Test
    fun `oversized recommendation degrades to quarter canvas`() {
        val state = host().resolve(model(40, 3, 30L, 30L))
        assertTrue(state is GutterAutoState.Degraded)
        val stats = (state as GutterAutoState.Degraded).stats
        assertEquals(7L, stats.top)
        assertEquals(7L, stats.bottom)
        assertEquals(7L, stats.outer)
        assertEquals(3L, stats.inner)
        assertTrue(stats.symmetric)
    }

    @Test
    fun `inner margin never goes negative`() {
        val state = host().resolve(model(10, 1))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(2L, stats.top)
        assertEquals(3L, stats.outer)
        assertEquals(1L, stats.inner)
        assertTrue(stats.inner >= 0L)
    }

    @Test
    fun `tight tier outer still sits above inner`() {
        val state = host().resolve(model(10, 1))
        val stats = (state as GutterAutoState.Ready).stats
        assertTrue(stats.outer > stats.inner)
        assertEquals(3L, stats.outer)
        assertEquals(1L, stats.inner)
    }

    @Test
    fun `degraded clamp keeps top bottom symmetry`() {
        val state = host().resolve(model(30, 3, 20L, 20L))
        val stats = (state as GutterAutoState.Degraded).stats
        assertEquals(5L, stats.top)
        assertEquals(5L, stats.bottom)
        assertEquals(5L, stats.outer)
        assertEquals(2L, stats.inner)
        assertTrue(stats.symmetric)
    }

    @Test
    fun `large font loose tier widens every gutter`() {
        val state = host().resolve(model(32, 3))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(12L, stats.top)
        assertEquals(12L, stats.bottom)
        assertEquals(15L, stats.outer)
        assertEquals(9L, stats.inner)
    }

    @Test
    fun `tiny font gap rounds to zero without negative inner`() {
        val state = host().resolve(model(5, 1))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(1L, stats.top)
        assertEquals(1L, stats.outer)
        assertEquals(1L, stats.inner)
    }

    @Test
    fun `medium tier gap equals tenth of font`() {
        val state = host().resolve(model(30, 2))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(9L, stats.top)
        assertEquals(12L, stats.outer)
        assertEquals(6L, stats.inner)
    }

    @Test
    fun `bad geometry fails before tier validation`() {
        val state = host().resolve(model(20, 9, 0L, 0L))
        assertTrue(state is GutterAutoState.Failed)
    }

    @Test
    fun `every tier keeps top and bottom equal`() {
        for (tier in 1..3) {
            val state = host().resolve(model(24, tier))
            val stats = (state as GutterAutoState.Ready).stats
            assertEquals(stats.top, stats.bottom)
            assertTrue(stats.symmetric)
        }
    }

    @Test
    fun `loose tier inner stays nonnegative for mid font`() {
        val state = host().resolve(model(14, 3))
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(5L, stats.top)
        assertEquals(6L, stats.outer)
        assertEquals(4L, stats.inner)
    }

    // 边界 · 极小字号取整截到零边距仍走 Ready，不抛异常。
    @Test
    fun `tiny font truncates to zero margins ready`() {
        val state = host().resolve(model(1, 2))
        assertTrue(state is GutterAutoState.Ready)
        val stats = (state as GutterAutoState.Ready).stats
        assertEquals(0L, stats.top)
        assertEquals(0L, stats.outer)
        assertEquals(0L, stats.inner)
    }

    // 边界 · 窄画布降级按高四分之一、宽四分之一、宽八分之一收缩。
    @Test
    fun `narrow canvas degrades to quarter ratios`() {
        val state = host().resolve(model(40, 3, 24L, 24L))
        assertTrue(state is GutterAutoState.Degraded)
        val stats = (state as GutterAutoState.Degraded).stats
        assertEquals(6L, stats.top)
        assertEquals(6L, stats.outer)
        assertEquals(3L, stats.inner)
    }
}
