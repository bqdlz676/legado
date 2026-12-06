package io.legado.app.ui2.shelf

import io.legado.app.ui2.shelf.parallax.ParallaxLayer
import io.legado.app.ui2.shelf.parallax.ParallaxStack
import io.legado.app.ui2.shelf.parallax.dampedScroll
import io.legado.app.ui2.shelf.parallax.depthAlpha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 视差层 / 栈表 / 阻尼低通 / 纵深衰减纯函数单测。
 */
class ParallaxTest {

    @Test
    fun `layer offset is linear in scroll`() {
        val layer = ParallaxLayer(depth = 1f, parallaxFactor = 0.4f)
        assertEquals(8f, layer.offsetFor(20f), 1e-6f)
    }

    @Test
    fun `zero scroll yields zero offset`() {
        val layer = ParallaxLayer(depth = 1f, parallaxFactor = 0.4f)
        assertEquals(0f, layer.offsetFor(0f), 1e-6f)
    }

    @Test
    fun `negative scroll yields negative offset`() {
        val layer = ParallaxLayer(depth = 1f, parallaxFactor = 0.4f)
        assertTrue(layer.offsetFor(-12f) < 0f)
    }

    @Test
    fun `background factor is 0_15`() {
        assertEquals(0.15f, ParallaxStack.background.parallaxFactor, 1e-6f)
    }

    @Test
    fun `spine factor is 0_4`() {
        assertEquals(0.4f, ParallaxStack.spine.parallaxFactor, 1e-6f)
    }

    @Test
    fun `overlay factor is 1_0`() {
        assertEquals(1f, ParallaxStack.overlay.parallaxFactor, 1e-6f)
    }

    @Test
    fun `three factors are monotonic increasing`() {
        assertTrue(
            ParallaxStack.background.parallaxFactor <
                ParallaxStack.spine.parallaxFactor &&
                ParallaxStack.spine.parallaxFactor <
                    ParallaxStack.overlay.parallaxFactor,
        )
    }

    @Test
    fun `factorOf at depth zero matches background`() {
        assertEquals(0.15f, ParallaxStack.factorOf(0f), 1e-6f)
    }

    @Test
    fun `factorOf at depth one matches spine`() {
        assertEquals(0.4f, ParallaxStack.factorOf(1f), 1e-6f)
    }

    @Test
    fun `factorOf at depth two matches overlay`() {
        assertEquals(1f, ParallaxStack.factorOf(2f), 1e-6f)
    }

    @Test
    fun `factorOf below zero clamps to background`() {
        assertEquals(0.15f, ParallaxStack.factorOf(-1f), 1e-6f)
    }

    @Test
    fun `factorOf above two clamps to overlay`() {
        assertEquals(1f, ParallaxStack.factorOf(3f), 1e-6f)
    }

    @Test
    fun `dampedScroll unchanged when raw equals previous`() {
        assertEquals(12f, dampedScroll(12f, 12f, 0.18f), 1e-6f)
    }

    @Test
    fun `dampedScroll moves toward raw value`() {
        val result = dampedScroll(raw = 100f, previous = 40f, damping = 0.18f)
        assertTrue(result > 40f && result < 100f)
    }

    @Test
    fun `zero damping keeps previous`() {
        assertEquals(40f, dampedScroll(100f, 40f, 0f), 1e-6f)
    }

    @Test
    fun `full damping takes raw`() {
        assertEquals(100f, dampedScroll(100f, 40f, 1f), 1e-6f)
    }

    @Test
    fun `depthAlpha at zero depth is fully opaque`() {
        assertEquals(1f, depthAlpha(0f), 1e-6f)
    }

    @Test
    fun `depth alpha decreases with depth`() {
        assertTrue(depthAlpha(0.25f) > depthAlpha(0.75f))
    }

    @Test
    fun `depth alpha never falls below floor 0_35`() {
        assertTrue(depthAlpha(2f) >= 0.35f)
        assertTrue(depthAlpha(100f) >= 0.35f)
    }

    @Test
    fun `custom max depth scales fade`() {
        assertEquals(1f - 0.65f * 0.5f, depthAlpha(5f, maxDepth = 10f), 1e-6f)
    }
}
