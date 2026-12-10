package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CandlelightGradient] 手算对账。
 *
 * 手算口径（FALLOFF = 0.55，DIAGONAL = sqrt(2)，b = 1 - (1 - base)·i）：
 *  - 中心光源 (0.5, 0.5)、i = 1：角距 d = 0.5，base = 1 - 0.55·0.5 = 0.725，四角同值 0.725；
 *  - 左上光源 (0, 0)、i = 1：TL d = 0 → 1.0；TR / BL d = 1/sqrt(2) ≈ 0.707107
 *    → base = 1 - 0.55·0.707107 ≈ 0.611091；BR d = 1 → base = 0.45；
 *  - 左上光源、BR 角、i = 0.5：b = 1 - (1 - 0.45)·0.5 = 0.725；
 *  - 强度 NaN 回落缺省 0.6：BR b = 1 - 0.55·0.6 = 0.67。
 */
class CandlelightGradientTest {

    private val viewW = 300f
    private val viewH = 400f

    @Test
    fun `center source keeps four corners equal at hand-computed brightness`() {
        val p = CandlelightGradient.compute(
            sourceX = viewW * 0.5f, sourceY = viewH * 0.5f,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = true,
        )
        assertEquals(0.725f, p.topLeft, 1e-6f)
        assertEquals(0.725f, p.topRight, 1e-6f)
        assertEquals(0.725f, p.bottomLeft, 1e-6f)
        assertEquals(0.725f, p.bottomRight, 1e-6f)
        assertTrue(p.topLeft == p.topRight && p.topRight == p.bottomLeft && p.bottomLeft == p.bottomRight)
    }

    @Test
    fun `top-left source peaks at the top-left corner`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = true,
        )
        assertEquals(1f, p.topLeft, 1e-6f)
        assertEquals(0f, p.sourceX, 1e-6f)
        assertEquals(0f, p.sourceY, 1e-6f)
    }

    @Test
    fun `top-left source dims the bottom-right corner to hand-computed shade`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = true,
        )
        assertEquals(0.45f, p.bottomRight, 1e-6f)
    }

    @Test
    fun `top-left source gives equal hand-computed side corners`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = true,
        )
        assertEquals(0.611091f, p.topRight, 1e-6f)
        assertEquals(0.611091f, p.bottomLeft, 1e-6f)
        assertEquals(p.topRight, p.bottomLeft, 1e-6f)
    }

    @Test
    fun `intensity scales corner falloff linearly`() {
        val full = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = true,
        )
        val half = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 0.5f, enabled = true,
        )
        // 线性口径：b(0.5) = 1 - (1 - b(1))·0.5，BR 手算 0.725。
        assertEquals(0.725f, half.bottomRight, 1e-6f)
        val linear = 1f - (1f - full.bottomRight) * 0.5f
        assertEquals(linear, half.bottomRight, 1e-6f)
        assertTrue(half.bottomRight > full.bottomRight)
    }

    @Test
    fun `zero intensity returns flat full brightness with no radius`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 0f, enabled = true,
        )
        assertEquals(1f, p.topLeft, 1e-6f)
        assertEquals(1f, p.topRight, 1e-6f)
        assertEquals(1f, p.bottomLeft, 1e-6f)
        assertEquals(1f, p.bottomRight, 1e-6f)
        assertEquals(0f, p.radius, 1e-6f)
    }

    @Test
    fun `intensity above one clamps to full strength`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 2f, enabled = true,
        )
        assertEquals(0.45f, p.bottomRight, 1e-6f)
        assertEquals(1f, p.radius, 1e-6f)
        assertEquals(1f, p.intensity, 1e-6f)
    }

    @Test
    fun `intensity below zero clamps to flat brightness`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = -1f, enabled = true,
        )
        assertEquals(1f, p.bottomRight, 1e-6f)
        assertEquals(0f, p.intensity, 1e-6f)
    }

    @Test
    fun `non-finite intensity falls back to default hand-computed shade`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = Float.NaN, enabled = true,
        )
        assertEquals(CandlelightGradient.DEFAULT_INTENSITY, p.intensity, 1e-6f)
        assertEquals(0.67f, p.bottomRight, 1e-6f)
    }

    @Test
    fun `disabled returns identity parameters`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = false,
        )
        assertFalse(p.enabled)
        assertEquals(1f, p.topLeft, 1e-6f)
        assertEquals(1f, p.topRight, 1e-6f)
        assertEquals(1f, p.bottomLeft, 1e-6f)
        assertEquals(1f, p.bottomRight, 1e-6f)
        assertEquals(0f, p.radius, 1e-6f)
        assertEquals(CandlelightGradient.Params.Identity, p)
    }

    @Test
    fun `disabled ignores illegal size and position inputs`() {
        val p = CandlelightGradient.compute(
            sourceX = Float.NaN, sourceY = Float.POSITIVE_INFINITY,
            widthPx = -300f, heightPx = 0f,
            intensity = Float.NaN, enabled = false,
        )
        assertEquals(CandlelightGradient.Params.Identity, p)
    }

    @Test
    fun `non-positive view size degrades without throwing`() {
        val p = CandlelightGradient.compute(
            sourceX = 0f, sourceY = 0f,
            widthPx = 0f, heightPx = -400f,
            intensity = 0.8f, enabled = true,
        )
        assertTrue(p.topLeft in 0f..1f)
        assertTrue(p.topRight in 0f..1f)
        assertTrue(p.bottomLeft in 0f..1f)
        assertTrue(p.bottomRight in 0f..1f)
        assertTrue(p.radius in 0f..1f)
        assertEquals(0.8f, p.intensity, 1e-6f)
    }

    @Test
    fun `non-finite source position degrades to clamped origin`() {
        val p = CandlelightGradient.compute(
            sourceX = Float.NaN, sourceY = Float.POSITIVE_INFINITY,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = true,
        )
        assertEquals(0f, p.sourceX, 1e-6f)
        assertEquals(0f, p.sourceY, 1e-6f)
        assertTrue(p.topLeft in 0f..1f && p.bottomRight in 0f..1f)
    }

    @Test
    fun `out-of-range source position clamps into the view`() {
        val p = CandlelightGradient.compute(
            sourceX = -100f, sourceY = 200f,
            widthPx = viewW, heightPx = viewH,
            intensity = 1f, enabled = true,
        )
        assertEquals(0f, p.sourceX, 1e-6f)
        assertEquals(0.5f, p.sourceY, 1e-6f)
        // 钳到左缘中点：左上侧亮度高于右上侧，四角均在 0..1。
        assertTrue(p.topLeft > p.topRight)
        assertTrue(p.topLeft in 0f..1f && p.topRight in 0f..1f)
        assertTrue(p.bottomLeft in 0f..1f && p.bottomRight in 0f..1f)
    }

    @Test
    fun `radius scales linearly with intensity`() {
        val off = CandlelightGradient.compute(0f, 0f, viewW, viewH, 0f, true)
        val half = CandlelightGradient.compute(0f, 0f, viewW, viewH, 0.5f, true)
        val full = CandlelightGradient.compute(0f, 0f, viewW, viewH, 1f, true)
        assertEquals(0f, off.radius, 1e-6f)
        assertEquals(0.5f, half.radius, 1e-6f)
        assertEquals(1f, full.radius, 1e-6f)
    }

    @Test
    fun `corner brightnesses stay within bounds across source grid`() {
        for (nx in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            for (ny in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                for (i in listOf(0f, 0.3f, 0.6f, 1f)) {
                    val p = CandlelightGradient.compute(
                        sourceX = nx * viewW, sourceY = ny * viewH,
                        widthPx = viewW, heightPx = viewH,
                        intensity = i, enabled = true,
                    )
                    assertTrue(p.topLeft in 0f..1f)
                    assertTrue(p.topRight in 0f..1f)
                    assertTrue(p.bottomLeft in 0f..1f)
                    assertTrue(p.bottomRight in 0f..1f)
                }
            }
        }
    }
}
