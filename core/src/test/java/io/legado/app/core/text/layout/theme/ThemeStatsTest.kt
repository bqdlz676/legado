package io.legado.app.core.text.layout.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 主题汇总单测：六级快照齐全、最低项取比值最小、clamped 次数与输入一致。
 */
class ThemeStatsTest {

    private val scale = TypographyScale(baseSize = 18f, modulus = 1.2f)

    @Test
    fun `统计与输入一致`() {
        val items = listOf(
            ContrastItem("正文", 12.0),
            ContrastItem("次要", 2.4),
            ContrastItem("链接", 5.1),
        )
        val stats = ThemeStats.summarize(scale, items)

        assertEquals(6, stats.steps.size)
        assertEquals(scale.all().map { it.fontSize }, stats.steps.map { it.fontSize })
        val lowest = requireNotNull(stats.lowest) { "最低项应在场" }
        assertEquals("次要", lowest.label)
        assertEquals(2.4, lowest.ratio, 1e-9)
        assertEquals(0, stats.clampedCount)
    }

    @Test
    fun `clamped 次数按阶列表逐阶计数`() {
        val steps = scale.all() + scale.step(-1) + scale.step(99)
        val stats = ThemeStats.build(steps, listOf(ContrastItem("正文", 7.0)))
        assertEquals(2, stats.clampedCount)
    }

    @Test
    fun `空配色表最低项记 null 不凑数`() {
        val stats = ThemeStats.summarize(scale, emptyList())
        assertNull(stats.lowest)
        assertEquals(6, stats.steps.size)
    }
}
