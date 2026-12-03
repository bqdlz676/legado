package io.legado.app.core.text.layout.blend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AlphaComposite] 三态标记与域内加权单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：alpha 越界钳制标 clamped；alpha=0 等同底层标 transparent；
 * alpha=1 只由上层与模式决定标 opaque。
 */
class AlphaCompositeTest {

    /** ⑥alpha 越界钳制标 clamped：>1 落 1、<0 落 0，标记位为真。 */
    @Test
    fun `alpha 越界钳到域内并标 clamped`() {
        val over = AlphaComposite.composite(
            base = listOf(100, 100, 100),
            top = listOf(200, 100, 50),
            mode = BlendMode.NORMAL,
            alpha = 1.5,
        )
        assertTrue(over.clamped)
        assertEquals(1.0, over.alpha, 0.0)

        val under = AlphaComposite.composite(
            base = listOf(100, 100, 100),
            top = listOf(200, 100, 50),
            mode = BlendMode.NORMAL,
            alpha = -0.3,
        )
        assertTrue(under.clamped)
        assertEquals(0.0, under.alpha, 0.0)
    }

    /** ⑦alpha=0 等同底层标 transparent：逐位回底层，不掺上层。 */
    @Test
    fun `alpha 为零等同底层标 transparent`() {
        val base = listOf(10, 20, 30)
        val result = AlphaComposite.composite(
            base = base,
            top = listOf(200, 100, 50),
            mode = BlendMode.MULTIPLY,
            alpha = 0.0,
        )
        assertTrue(result.transparent)
        assertFalse(result.opaque)
        assertEquals(base, result.rgb)
    }

    /** ⑧alpha=1 只由上层与模式决定标 opaque：NORMAL 下逐位等于上层。 */
    @Test
    fun `alpha 为一由上层与模式决定标 opaque`() {
        val top = listOf(200, 100, 50)
        val result = AlphaComposite.composite(
            base = listOf(10, 20, 30),
            top = top,
            mode = BlendMode.NORMAL,
            alpha = 1.0,
        )
        assertTrue(result.opaque)
        assertFalse(result.transparent)
        assertEquals(top, result.rgb)
    }

    /** ⑧补：非 NORMAL 模式不透时只走模式混合，不回掺底色；逐位等于模式直算。 */
    @Test
    fun `alpha 为一混合模式不回掺底色`() {
        val base = listOf(10, 20, 30)
        val top = listOf(200, 100, 50)
        val result = AlphaComposite.composite(base, top, BlendMode.MULTIPLY, 1.0)
        assertTrue(result.opaque)
        assertFalse(result.transparent)
        val expected = base.indices.map { BlendMode.MULTIPLY.blend(base[it], top[it]) }
        assertEquals(expected, result.rgb)
    }

    /** 域内 alpha 走加权：0.5 上下层取中值，不标 transparent / opaque / clamped。 */
    @Test
    fun `域内 alpha 上下层加权`() {
        val result = AlphaComposite.composite(
            base = listOf(100, 100, 100),
            top = listOf(200, 100, 0),
            mode = BlendMode.NORMAL,
            alpha = 0.5,
        )
        assertFalse(result.clamped)
        assertFalse(result.transparent)
        assertFalse(result.opaque)
        assertEquals(listOf(150, 100, 50), result.rgb)
    }
}
