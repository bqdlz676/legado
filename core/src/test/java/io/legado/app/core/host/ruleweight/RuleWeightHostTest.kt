package io.legado.app.core.host.ruleweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线压分量单测：正例（立体感近似、未压断沿用线宽）/ 边界（压断阈值两侧、
 * 立体感封顶、压深越界降级）/ 非法（负线宽、负压深、负栏距）三类齐，断言具体值。
 */
class RuleWeightHostTest {

    private fun host() = RuleWeightHost()

    private fun model(
        lineWidth: Long,
        pressDepth: Int,
        gutter: Long
    ) = RuleWeightModel(lineWidth, pressDepth, gutter, 1700000000000L)

    @Test
    fun `ready mid relief with intact line`() {
        val state = host().resolve(model(12L, 60, 120L))
        assertTrue(state is RuleWeightState.Ready)
        val stats = (state as RuleWeightState.Ready).stats
        assertEquals(36, stats.relief)
        assertFalse(stats.broken)
        assertEquals(12L, stats.suggestedLineWidth)
        assertEquals(60, stats.pressDepth)
    }

    @Test
    fun `thick line breaks gutter and suggests sixth`() {
        val state = host().resolve(model(30L, 60, 120L))
        val stats = (state as RuleWeightState.Ready).stats
        assertTrue(stats.broken)
        assertEquals(20L, stats.suggestedLineWidth)
    }

    @Test
    fun `line at sixth boundary does not break`() {
        val state = host().resolve(model(20L, 60, 120L))
        val stats = (state as RuleWeightState.Ready).stats
        assertFalse(stats.broken)
        assertEquals(20L, stats.suggestedLineWidth)
    }

    @Test
    fun `line above sixth boundary breaks`() {
        val state = host().resolve(model(21L, 60, 120L))
        val stats = (state as RuleWeightState.Ready).stats
        assertTrue(stats.broken)
        assertEquals(20L, stats.suggestedLineWidth)
    }

    @Test
    fun `relief clamps to full mark`() {
        val state = host().resolve(model(60L, 100, 120L))
        val stats = (state as RuleWeightState.Ready).stats
        assertEquals(100, stats.relief)
    }

    @Test
    fun `low relief divides by twenty`() {
        val state = host().resolve(model(10L, 40, 120L))
        val stats = (state as RuleWeightState.Ready).stats
        assertEquals(20, stats.relief)
    }

    @Test
    fun `depth over full mark degrades and clamps`() {
        val state = host().resolve(model(12L, 140, 120L))
        assertTrue(state is RuleWeightState.Degraded)
        val stats = (state as RuleWeightState.Degraded).stats
        assertEquals(100, stats.pressDepth)
        assertEquals(60, stats.relief)
        assertFalse(stats.broken)
        assertEquals(12L, stats.suggestedLineWidth)
    }

    @Test
    fun `zero line width is empty`() {
        val state = host().resolve(model(0L, 60, 120L))
        assertTrue(state is RuleWeightState.Empty)
    }

    @Test
    fun `negative line width is failed`() {
        val state = host().resolve(model(-3L, 60, 120L))
        assertTrue(state is RuleWeightState.Failed)
    }

    @Test
    fun `negative press depth is failed`() {
        val state = host().resolve(model(12L, -5, 120L))
        assertTrue(state is RuleWeightState.Failed)
    }

    @Test
    fun `negative gutter is failed`() {
        val state = host().resolve(model(12L, 60, -8L))
        assertTrue(state is RuleWeightState.Failed)
    }

    @Test
    fun `zero depth yields zero relief but ready`() {
        val state = host().resolve(model(12L, 0, 120L))
        val stats = (state as RuleWeightState.Ready).stats
        assertEquals(0, stats.relief)
        assertFalse(stats.broken)
    }

    @Test
    fun `broken suggestion floors sixth of gutter`() {
        val state = host().resolve(model(20L, 60, 100L))
        val stats = (state as RuleWeightState.Ready).stats
        assertTrue(stats.broken)
        assertEquals(16L, stats.suggestedLineWidth)
    }

    @Test
    fun `thin line keeps itself as suggestion`() {
        val state = host().resolve(model(5L, 40, 60L))
        val stats = (state as RuleWeightState.Ready).stats
        assertFalse(stats.broken)
        assertEquals(5L, stats.suggestedLineWidth)
    }

    @Test
    fun `relief stays within zero to full mark`() {
        val cases = listOf(
            model(12L, 60, 120L),
            model(60L, 100, 120L),
            model(10L, 40, 120L),
            model(12L, 0, 120L)
        )
        for (m in cases) {
            val state = host().resolve(m)
            val stats = when (state) {
                is RuleWeightState.Ready -> state.stats
                is RuleWeightState.Degraded -> state.stats
                else -> continue
            }
            assertTrue(stats.relief >= 0)
            assertTrue(stats.relief <= 100)
        }
    }

    @Test
    fun `depth exactly full mark stays ready`() {
        val state = host().resolve(model(10L, 100, 100L))
        assertTrue(state is RuleWeightState.Ready)
        val stats = (state as RuleWeightState.Ready).stats
        assertEquals(50, stats.relief)
        assertEquals(100, stats.pressDepth)
    }

    @Test
    fun `one by one depth rounds relief to zero`() {
        val state = host().resolve(model(1L, 1, 60L))
        val stats = (state as RuleWeightState.Ready).stats
        assertEquals(0, stats.relief)
    }

    @Test
    fun `zero gutter breaks any positive line`() {
        val state = host().resolve(model(5L, 40, 0L))
        val stats = (state as RuleWeightState.Ready).stats
        assertTrue(stats.broken)
        assertEquals(0L, stats.suggestedLineWidth)
    }

    @Test
    fun `suggested line width stays nonnegative`() {
        val cases = listOf(
            model(30L, 60, 120L),
            model(20L, 60, 100L),
            model(5L, 40, 60L),
            model(5L, 40, 0L)
        )
        for (m in cases) {
            val state = host().resolve(m)
            val stats = when (state) {
                is RuleWeightState.Ready -> state.stats
                is RuleWeightState.Degraded -> state.stats
                else -> continue
            }
            assertTrue(stats.suggestedLineWidth >= 0L)
        }
    }

    @Test
    fun `thin line full depth yields low relief`() {
        val state = host().resolve(model(2L, 100, 80L))
        val stats = (state as RuleWeightState.Ready).stats
        assertEquals(10, stats.relief)
    }

    @Test
    fun `relief rises with depth`() {
        val shallowModel = RuleWeightModel(10L, 30, 100L, 1700000000000L)
        val deepModel = RuleWeightModel(10L, 60, 100L, 1700000000000L)
        val shallow = (host().resolve(shallowModel) as RuleWeightState.Ready).stats
        val deep = (host().resolve(deepModel) as RuleWeightState.Ready).stats
        assertEquals(15, shallow.relief)
        assertEquals(30, deep.relief)
        assertTrue(deep.relief > shallow.relief)
    }

    @Test
    fun `relief rises with line width at fixed depth`() {
        val thinModel = RuleWeightModel(5L, 40, 120L, 1700000000000L)
        val thickModel = RuleWeightModel(10L, 40, 120L, 1700000000000L)
        val thin = (host().resolve(thinModel) as RuleWeightState.Ready).stats
        val thick = (host().resolve(thickModel) as RuleWeightState.Ready).stats
        assertEquals(10, thin.relief)
        assertEquals(20, thick.relief)
        assertTrue(thick.relief > thin.relief)
    }

    @Test
    fun `broken suggestion never exceeds sixth of gutter`() {
        val state = host().resolve(model(30L, 60, 120L))
        val stats = (state as RuleWeightState.Ready).stats
        assertTrue(stats.broken)
        assertEquals(20L, stats.suggestedLineWidth)
        assertTrue(stats.suggestedLineWidth <= 120L / 6L)
    }
}
