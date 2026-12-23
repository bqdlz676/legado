package io.legado.app.core.recoreason

import io.legado.app.core.recoreason.weight.WeightAttribution
import io.legado.app.core.recoreason.weight.WeightFactor
import io.legado.app.core.recoreason.weight.WeightMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recoreason/weight 单测（纯 JVM，只用 org.junit）。
 * 覆盖：守恒归因、负贡献转抑制理由与分量、失衡差额挂兜底因子、总分零占比不除零、
 * 空输入留痕、标签空白回退因子键、贡献降序、中性零贡献不进抑制列。
 *
 * 浮点容差：归因合计 / 占比断言用 1e-9 容差；守恒判定容差见 [WeightAttribution.TOLERANCE]。
 */
class WeightTest {

    private fun factor(
        key: String,
        contribution: Double,
        label: String = key,
    ) = WeightFactor(factorKey = key, contribution = contribution, label = label)

    @Test
    fun `正贡献合计守恒归因`() {
        val breakdown = WeightAttribution.attribute(
            factors = listOf(factor("tag", 0.8), factor("author", 0.2)),
            total = 1.0,
        )
        assertTrue(breakdown.balanced)
        assertEquals(WeightMark.BALANCED, breakdown.mark)
        assertEquals(2, breakdown.contributions.size)
        assertEquals(0.0, breakdown.residual, 1e-9)
    }

    @Test
    fun `负贡献转出抑制理由`() {
        val breakdown = WeightAttribution.attribute(
            factors = listOf(factor("chill", -0.3, "题材冷门"), factor("tag", 0.9)),
            total = 0.6,
        )
        assertEquals(1, breakdown.suppressions.size)
        val suppression = breakdown.suppressions.first()
        assertTrue(suppression.text.contains("题材冷门"))
        assertEquals(0.3, suppression.magnitude, 1e-9)
        assertEquals("chill", suppression.factorKey)
    }

    @Test
    fun `失衡差额挂兜底因子守恒落账`() {
        val breakdown = WeightAttribution.attribute(
            factors = listOf(factor("tag", 0.4), factor("author", 0.3)),
            total = 1.0,
        )
        assertFalse(breakdown.balanced)
        assertEquals(WeightMark.UNBALANCED, breakdown.mark)
        assertEquals(3, breakdown.contributions.size)
        assertEquals(0.3, breakdown.residual, 1e-9)
        assertTrue(breakdown.contributions.any { it.factorKey == WeightAttribution.RESIDUAL_KEY })
    }

    @Test
    fun `总分为零占比不除零`() {
        val breakdown = WeightAttribution.attribute(
            factors = listOf(factor("tag", 0.0)),
            total = 0.0,
        )
        assertEquals(0.0, breakdown.contributions.first().share, 1e-9)
        assertTrue(breakdown.balanced)
    }

    @Test
    fun `空输入归因留痕`() {
        val breakdown = WeightAttribution.attribute(emptyList(), total = 0.0)
        assertEquals(WeightMark.EMPTY_INPUT, breakdown.mark)
        assertTrue(breakdown.contributions.isEmpty())
        assertTrue(breakdown.suppressions.isEmpty())
    }

    @Test
    fun `标签空白抑制理由回退因子键`() {
        val breakdown = WeightAttribution.attribute(
            factors = listOf(factor("repeat", -0.2, "  ")),
            total = -0.2,
        )
        val suppression = breakdown.suppressions.first()
        assertTrue(suppression.text.contains("repeat"))
        assertEquals(0.2, suppression.magnitude, 1e-9)
    }

    @Test
    fun `归因条目按贡献分降序`() {
        val breakdown = WeightAttribution.attribute(
            factors = listOf(factor("tag", 0.2), factor("author", 0.9)),
            total = 1.1,
        )
        assertEquals("author", breakdown.contributions.first().factorKey)
        assertEquals("tag", breakdown.contributions.last().factorKey)
    }

    @Test
    fun `中性零贡献不进抑制列`() {
        val breakdown = WeightAttribution.attribute(
            factors = listOf(factor("neutral", 0.0), factor("tag", 0.5)),
            total = 0.5,
        )
        assertTrue(breakdown.suppressions.isEmpty())
        assertEquals(2, breakdown.contributions.size)
    }
}
