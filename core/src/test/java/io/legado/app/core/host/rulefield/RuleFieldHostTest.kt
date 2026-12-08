package io.legado.app.core.host.rulefield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栏位测算单测：正例（多栏排下、余宽均摊判定）/ 边界（恰好排满、余宽等于栏距一半、
 * 栏距为零）/ 非法（负宽、负栏距、负栏宽）三类齐，断言均为具体值。
 */
class RuleFieldHostTest {

    private fun host() = RuleFieldHost()

    private fun model(
        pageWidth: Long,
        gutter: Long,
        colWidth: Long
    ) = RuleFieldModel(pageWidth, gutter, colWidth, 1700000000000L)

    @Test
    fun `ready three columns with small remainder`() {
        val state = host().resolve(model(1000L, 40L, 300L))
        assertTrue(state is RuleFieldState.Ready)
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(3, stats.columnCount)
        assertEquals(20L, stats.remainder)
        assertEquals(20L, stats.halfGutter)
        assertFalse(stats.needEvenlyDistribute)
    }

    @Test
    fun `wide remainder triggers even distribute`() {
        val state = host().resolve(model(1000L, 30L, 300L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(3, stats.columnCount)
        assertEquals(40L, stats.remainder)
        assertEquals(15L, stats.halfGutter)
        assertTrue(stats.needEvenlyDistribute)
    }

    @Test
    fun `exact fit leaves zero remainder`() {
        val state = host().resolve(model(420L, 20L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(2, stats.columnCount)
        assertEquals(0L, stats.remainder)
        assertFalse(stats.needEvenlyDistribute)
    }

    @Test
    fun `remainder equal to half gutter does not even`() {
        val state = host().resolve(model(460L, 40L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(2, stats.columnCount)
        assertEquals(20L, stats.remainder)
        assertEquals(20L, stats.halfGutter)
        assertFalse(stats.needEvenlyDistribute)
    }

    @Test
    fun `remainder one above half gutter evens`() {
        val state = host().resolve(model(461L, 40L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(2, stats.columnCount)
        assertEquals(21L, stats.remainder)
        assertTrue(stats.needEvenlyDistribute)
    }

    @Test
    fun `zero gutter with remainder evens`() {
        val state = host().resolve(model(300L, 0L, 80L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(3, stats.columnCount)
        assertEquals(60L, stats.remainder)
        assertEquals(0L, stats.halfGutter)
        assertTrue(stats.needEvenlyDistribute)
    }

    @Test
    fun `zero gutter exact fit does not even`() {
        val state = host().resolve(model(240L, 0L, 80L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(3, stats.columnCount)
        assertEquals(0L, stats.remainder)
        assertFalse(stats.needEvenlyDistribute)
    }

    @Test
    fun `single column keeps whole remainder`() {
        val state = host().resolve(model(500L, 20L, 400L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(1, stats.columnCount)
        assertEquals(100L, stats.remainder)
        assertEquals(10L, stats.halfGutter)
        assertTrue(stats.needEvenlyDistribute)
    }

    @Test
    fun `column wider than page degrades to single`() {
        val state = host().resolve(model(100L, 20L, 300L))
        assertTrue(state is RuleFieldState.Degraded)
        val stats = (state as RuleFieldState.Degraded).stats
        assertEquals(1, stats.columnCount)
        assertEquals(100L, stats.remainder)
        assertEquals(10L, stats.halfGutter)
        assertTrue(stats.needEvenlyDistribute)
    }

    @Test
    fun `zero page width is empty`() {
        val state = host().resolve(model(0L, 20L, 200L))
        assertTrue(state is RuleFieldState.Empty)
    }

    @Test
    fun `zero column width is empty`() {
        val state = host().resolve(model(1000L, 20L, 0L))
        assertTrue(state is RuleFieldState.Empty)
    }

    @Test
    fun `negative page width is failed`() {
        val state = host().resolve(model(-5L, 20L, 200L))
        assertTrue(state is RuleFieldState.Failed)
    }

    @Test
    fun `negative gutter is failed`() {
        val state = host().resolve(model(1000L, -2L, 200L))
        assertTrue(state is RuleFieldState.Failed)
    }

    @Test
    fun `negative column width is failed`() {
        val state = host().resolve(model(1000L, 20L, -80L))
        assertTrue(state is RuleFieldState.Failed)
    }

    @Test
    fun `remainder never goes negative`() {
        val cases = listOf(
            model(1000L, 40L, 300L),
            model(420L, 20L, 200L),
            model(300L, 0L, 80L),
            model(500L, 20L, 400L)
        )
        for (m in cases) {
            val state = host().resolve(m)
            val stats = when (state) {
                is RuleFieldState.Ready -> state.stats
                is RuleFieldState.Degraded -> state.stats
                else -> continue
            }
            assertTrue(stats.remainder >= 0L)
            assertTrue(stats.columnCount >= 1)
        }
    }

    @Test
    fun `wider page raises column count`() {
        val narrow = (host().resolve(model(600L, 20L, 200L)) as RuleFieldState.Ready).stats
        val wide = (host().resolve(model(1000L, 20L, 200L)) as RuleFieldState.Ready).stats
        assertEquals(2, narrow.columnCount)
        assertEquals(4, wide.columnCount)
        assertTrue(wide.columnCount > narrow.columnCount)
    }

    @Test
    fun `large gutter fits three columns exact`() {
        val state = host().resolve(model(1000L, 200L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(3, stats.columnCount)
        assertEquals(0L, stats.remainder)
        assertFalse(stats.needEvenlyDistribute)
    }

    @Test
    fun `two columns leave eighty remainder`() {
        val state = host().resolve(model(500L, 20L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(2, stats.columnCount)
        assertEquals(80L, stats.remainder)
        assertTrue(stats.needEvenlyDistribute)
    }

    @Test
    fun `remainder below half gutter does not even`() {
        val state = host().resolve(model(450L, 40L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(2, stats.columnCount)
        assertEquals(10L, stats.remainder)
        assertFalse(stats.needEvenlyDistribute)
    }

    @Test
    fun `degraded stats keep input values`() {
        val state = host().resolve(model(100L, 20L, 300L))
        val stats = (state as RuleFieldState.Degraded).stats
        assertEquals(300L, stats.nominalColWidth)
        assertEquals(20L, stats.gutter)
        assertEquals(10L, stats.halfGutter)
    }

    @Test
    fun `odd gutter half truncates by integer division`() {
        val state = host().resolve(model(500L, 30L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(2, stats.columnCount)
        assertEquals(15L, stats.halfGutter)
    }

    @Test
    fun `zero gutter exact single column leaves no remainder`() {
        val state = host().resolve(model(80L, 0L, 80L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(1, stats.columnCount)
        assertEquals(0L, stats.remainder)
        assertFalse(stats.needEvenlyDistribute)
    }

    @Test
    fun `wide gutter collapses layout to single column`() {
        val state = host().resolve(model(400L, 100L, 200L))
        val stats = (state as RuleFieldState.Ready).stats
        assertEquals(1, stats.columnCount)
        assertEquals(200L, stats.remainder)
        assertEquals(50L, stats.halfGutter)
        assertTrue(stats.needEvenlyDistribute)
    }
}
