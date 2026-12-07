package io.legado.app.core.host.rulestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栏宽步距单测：正例（宽栏净宽充足、建议栏距沿用）/ 边界（净宽等于字高、
 * 余量为负降级、建议栏距钳零）/ 非法（负宽、负栏距、负线宽、负字高）三类齐。
 */
class RuleStepHostTest {

    private fun host() = RuleStepHost()

    private fun model(
        pageWidth: Long,
        gutter: Long,
        lineWidth: Long,
        charHeight: Int
    ) = RuleStepModel(pageWidth, gutter, lineWidth, charHeight, 1700000000000L)

    @Test
    fun `ready wide column keeps gutter`() {
        val state = host().resolve(model(1000L, 60L, 8L, 20))
        assertTrue(state is RuleStepState.Ready)
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(462L, stats.netWidth)
        assertFalse(stats.tooNarrow)
        assertEquals(60L, stats.suggestedGutter)
        assertEquals(2, stats.columnCount)
    }

    @Test
    fun `narrow column suggests freed gutter`() {
        val state = host().resolve(model(110L, 40L, 8L, 30))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(27L, stats.netWidth)
        assertTrue(stats.tooNarrow)
        assertEquals(34L, stats.suggestedGutter)
    }

    @Test
    fun `net width equal to char height is not narrow`() {
        val state = host().resolve(model(116L, 40L, 8L, 30))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(30L, stats.netWidth)
        assertFalse(stats.tooNarrow)
        assertEquals(40L, stats.suggestedGutter)
    }

    @Test
    fun `negative spare degrades with zero net`() {
        val state = host().resolve(model(50L, 40L, 8L, 30))
        assertTrue(state is RuleStepState.Degraded)
        val stats = (state as RuleStepState.Degraded).stats
        assertEquals(0L, stats.netWidth)
        assertTrue(stats.tooNarrow)
        assertEquals(0L, stats.suggestedGutter)
    }

    @Test
    fun `zero page width is empty`() {
        val state = host().resolve(model(0L, 40L, 8L, 30))
        assertTrue(state is RuleStepState.Empty)
    }

    @Test
    fun `zero char height is empty`() {
        val state = host().resolve(model(1000L, 40L, 8L, 0))
        assertTrue(state is RuleStepState.Empty)
    }

    @Test
    fun `negative page width is failed`() {
        val state = host().resolve(model(-5L, 40L, 8L, 30))
        assertTrue(state is RuleStepState.Failed)
    }

    @Test
    fun `negative gutter is failed`() {
        val state = host().resolve(model(1000L, -4L, 8L, 30))
        assertTrue(state is RuleStepState.Failed)
    }

    @Test
    fun `negative line width is failed`() {
        val state = host().resolve(model(1000L, 40L, -2L, 30))
        assertTrue(state is RuleStepState.Failed)
    }

    @Test
    fun `negative char height is failed`() {
        val state = host().resolve(model(1000L, 40L, 8L, -3))
        assertTrue(state is RuleStepState.Failed)
    }

    @Test
    fun `narrow with small free gutter keeps positive suggestion`() {
        val state = host().resolve(model(80L, 40L, 8L, 30))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(12L, stats.netWidth)
        assertTrue(stats.tooNarrow)
        assertEquals(4L, stats.suggestedGutter)
    }

    @Test
    fun `narrow with no free gutter clamps suggestion to zero`() {
        val state = host().resolve(model(60L, 40L, 8L, 30))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(2L, stats.netWidth)
        assertTrue(stats.tooNarrow)
        assertEquals(0L, stats.suggestedGutter)
    }

    @Test
    fun `wide two column net stays above char height`() {
        val state = host().resolve(model(600L, 60L, 10L, 24))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(260L, stats.netWidth)
        assertFalse(stats.tooNarrow)
        assertEquals(60L, stats.suggestedGutter)
    }

    @Test
    fun `thick ruling line still leaves ready net`() {
        val state = host().resolve(model(300L, 30L, 30L, 20))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(105L, stats.netWidth)
        assertFalse(stats.tooNarrow)
    }

    @Test
    fun `ready suggested gutter equals input gutter`() {
        val state = host().resolve(model(800L, 50L, 6L, 22))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(stats.suggestedGutter, 50L)
        assertFalse(stats.tooNarrow)
    }

    @Test
    fun `column count stays fixed at two`() {
        val state = host().resolve(model(700L, 30L, 6L, 20))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(2, stats.columnCount)
    }

    @Test
    fun `thin ruling line leaves wide net`() {
        val state = host().resolve(model(400L, 20L, 2L, 20))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(188L, stats.netWidth)
        assertFalse(stats.tooNarrow)
    }

    @Test
    fun `degraded state carries reason`() {
        val state = host().resolve(model(50L, 40L, 8L, 30))
        val degraded = state as RuleStepState.Degraded
        assertTrue(degraded.reason.isNotEmpty())
    }

    @Test
    fun `ready stats echo char height`() {
        val state = host().resolve(model(500L, 30L, 6L, 24))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(24, stats.charHeight)
        assertFalse(stats.tooNarrow)
    }

    @Test
    fun `narrow suggestion stays nonnegative across cases`() {
        val cases = listOf(
            model(110L, 40L, 8L, 30),
            model(80L, 40L, 8L, 30),
            model(60L, 40L, 8L, 30)
        )
        for (m in cases) {
            val state = host().resolve(m)
            val stats = when (state) {
                is RuleStepState.Ready -> state.stats
                is RuleStepState.Degraded -> state.stats
                else -> continue
            }
            assertTrue(stats.suggestedGutter >= 0L)
        }
    }

    @Test
    fun `zero spare net is narrow with clamped suggestion`() {
        val state = host().resolve(model(56L, 40L, 8L, 20))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(0L, stats.netWidth)
        assertTrue(stats.tooNarrow)
        assertEquals(0L, stats.suggestedGutter)
    }

    @Test
    fun `tall char height turns medium net narrow`() {
        val state = host().resolve(model(200L, 30L, 6L, 90))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(79L, stats.netWidth)
        assertTrue(stats.tooNarrow)
        assertEquals(8L, stats.suggestedGutter)
    }

    @Test
    fun `wide page keeps ready net under large gutter`() {
        val state = host().resolve(model(1200L, 100L, 10L, 30))
        val stats = (state as RuleStepState.Ready).stats
        assertEquals(540L, stats.netWidth)
        assertFalse(stats.tooNarrow)
        assertEquals(100L, stats.suggestedGutter)
    }
}
