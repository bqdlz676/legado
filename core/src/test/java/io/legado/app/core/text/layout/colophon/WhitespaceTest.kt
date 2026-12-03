package io.legado.app.core.text.layout.colophon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三段留白反算单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单三段整数向下取整、余量可回源、段高 ≤0 判 collapsed。夹具字身 16、行距 4、比例 0.5。
 */
class WhitespaceTest {

    private val spec = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)

    @Test
    fun `三段高度按比例反算余量记零头`() {
        // 改坏：上部留白未向下取整、落款区高算错，或余量被摊进任一段，即红。
        val split = Whitespace.split(pageW = 400, pageH = 800, spec = spec)
        assertEquals(400, split.topPx)
        assertEquals(156, split.signaturePx)
        assertEquals(244, split.bottomPx)
        assertEquals(0, split.remainderPx)
        assertFalse(split.topCollapsed)
        assertFalse(split.signatureCollapsed)
        assertFalse(split.bottomCollapsed)
    }

    @Test
    fun `段高不足判 collapsed 不吐负高`() {
        // 改坏：窄页把落款区 / 余白算成负值，或塌陷不留痕 collapsed，即红。
        val split = Whitespace.split(pageW = 400, pageH = 10, spec = spec)
        assertEquals(5, split.topPx)
        assertEquals(156, split.signaturePx)
        assertEquals(0, split.bottomPx)
        assertTrue(split.bottomCollapsed)
        assertTrue(split.remainderPx >= 0)
    }
}
