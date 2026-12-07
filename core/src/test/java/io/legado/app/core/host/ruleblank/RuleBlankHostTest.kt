package io.legado.app.core.host.ruleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖栏压印空态单测：正例（输入齐备返回 none）/ 边界（三类空态优先级、线宽为零放行）/
 * 非法（负栏距、负版心宽）三类齐，断言均为具体文案键与建议值。
 */
class RuleBlankHostTest {

    private fun host() = RuleBlankHost()

    private fun model(
        gutter: Long,
        lineWidth: Long,
        pageWidth: Long
    ) = RuleBlankModel(gutter, lineWidth, pageWidth, 1700000000000L)

    @Test
    fun `ready reports none key with zero suggestion`() {
        val state = host().resolve(model(40L, 8L, 1000L))
        assertTrue(state is RuleBlankState.Ready)
        val stats = (state as RuleBlankState.Ready).stats
        assertEquals("rule.blank.none", stats.copyKey)
        assertEquals(0L, stats.suggestedValue)
    }

    @Test
    fun `zero gutter suggests default gutter`() {
        val state = host().resolve(model(0L, 8L, 1000L))
        assertTrue(state is RuleBlankState.Empty)
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.gutter.zero", stats.copyKey)
        assertEquals(40L, stats.suggestedValue)
    }

    @Test
    fun `negative line width reports illegal key`() {
        val state = host().resolve(model(40L, -1L, 1000L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.line.illegal", stats.copyKey)
        assertEquals(8L, stats.suggestedValue)
    }

    @Test
    fun `zero page width suggests minimum page`() {
        val state = host().resolve(model(40L, 8L, 0L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.page.zero", stats.copyKey)
        assertEquals(300L, stats.suggestedValue)
    }

    @Test
    fun `zero gutter takes priority over illegal line`() {
        val state = host().resolve(model(0L, -1L, 1000L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.gutter.zero", stats.copyKey)
        assertEquals(40L, stats.suggestedValue)
    }

    @Test
    fun `illegal line takes priority over zero page`() {
        val state = host().resolve(model(40L, -1L, 0L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.line.illegal", stats.copyKey)
        assertEquals(8L, stats.suggestedValue)
    }

    @Test
    fun `zero line width stays ready`() {
        val state = host().resolve(model(40L, 0L, 1000L))
        assertTrue(state is RuleBlankState.Ready)
        val stats = (state as RuleBlankState.Ready).stats
        assertEquals("rule.blank.none", stats.copyKey)
    }

    @Test
    fun `negative page width is failed`() {
        val state = host().resolve(model(40L, 8L, -5L))
        assertTrue(state is RuleBlankState.Failed)
    }

    @Test
    fun `negative gutter is failed`() {
        val state = host().resolve(model(-2L, 8L, 1000L))
        assertTrue(state is RuleBlankState.Failed)
    }

    @Test
    fun `gutter suggestion carries concrete default`() {
        val state = host().resolve(model(0L, 6L, 600L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals(40L, stats.suggestedValue)
    }

    @Test
    fun `line suggestion carries concrete default`() {
        val state = host().resolve(model(30L, -4L, 600L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals(8L, stats.suggestedValue)
    }

    @Test
    fun `page suggestion carries concrete minimum`() {
        val state = host().resolve(model(30L, 6L, 0L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals(300L, stats.suggestedValue)
    }

    @Test
    fun `large valid input stays ready`() {
        val state = host().resolve(model(60L, 12L, 1600L))
        assertTrue(state is RuleBlankState.Ready)
        val stats = (state as RuleBlankState.Ready).stats
        assertEquals("rule.blank.none", stats.copyKey)
    }

    @Test
    fun `ready suggested value stays zero`() {
        val state = host().resolve(model(20L, 4L, 300L))
        val stats = (state as RuleBlankState.Ready).stats
        assertEquals(0L, stats.suggestedValue)
    }

    @Test
    fun `empty state carries nonempty reason`() {
        val state = host().resolve(model(0L, 8L, 1000L))
        val empty = state as RuleBlankState.Empty
        assertTrue(empty.reason.isNotEmpty())
    }

    @Test
    fun `small positive geometry stays ready`() {
        val state = host().resolve(model(20L, 4L, 300L))
        assertTrue(state is RuleBlankState.Ready)
        val stats = (state as RuleBlankState.Ready).stats
        assertEquals("rule.blank.none", stats.copyKey)
        assertEquals(0L, stats.suggestedValue)
    }

    @Test
    fun `page zero still reports page key when gutter valid`() {
        val state = host().resolve(model(40L, 8L, 0L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.page.zero", stats.copyKey)
    }

    @Test
    fun `illegal line reports with positive page`() {
        val state = host().resolve(model(40L, -3L, 500L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.line.illegal", stats.copyKey)
        assertEquals(8L, stats.suggestedValue)
    }

    @Test
    fun `every empty suggestion is positive`() {
        val cases = listOf(
            model(0L, 8L, 1000L),
            model(40L, -1L, 1000L),
            model(40L, 8L, 0L)
        )
        for (m in cases) {
            val state = host().resolve(m)
            val stats = (state as RuleBlankState.Empty).stats
            assertTrue(stats.suggestedValue > 0L)
        }
    }

    @Test
    fun `failed state carries reason`() {
        val state = host().resolve(model(-2L, 8L, 1000L))
        assertTrue((state as RuleBlankState.Failed).reason.isNotEmpty())
    }

    @Test
    fun `ready key stays none across valid inputs`() {
        val first = (host().resolve(model(20L, 4L, 300L)) as RuleBlankState.Ready).stats
        val second = (host().resolve(model(60L, 12L, 1600L)) as RuleBlankState.Ready).stats
        assertEquals("rule.blank.none", first.copyKey)
        assertEquals("rule.blank.none", second.copyKey)
        assertEquals(0L, second.suggestedValue)
    }

    @Test
    fun `zero gutter keeps valid line and reports gutter key`() {
        val state = host().resolve(model(0L, 8L, 800L))
        val stats = (state as RuleBlankState.Empty).stats
        assertEquals("rule.blank.gutter.zero", stats.copyKey)
        assertEquals(40L, stats.suggestedValue)
    }

    @Test
    fun `middle valid geometry reports ready`() {
        val state = host().resolve(model(30L, 6L, 500L))
        assertTrue(state is RuleBlankState.Ready)
        val stats = (state as RuleBlankState.Ready).stats
        assertEquals("rule.blank.none", stats.copyKey)
        assertEquals(0L, stats.suggestedValue)
    }
}
