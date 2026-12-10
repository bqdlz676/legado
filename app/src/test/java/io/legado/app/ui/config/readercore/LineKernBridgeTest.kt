package io.legado.app.ui.config.readercore

import io.legado.app.core.host.linekern.KernGlyph
import io.legado.app.ui.config.readercore.bridge.LineKernBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 字距压缩桥：空态 / 字形条目镜像与节省宽度非负。 */
class LineKernBridgeTest {

    @Test
    fun `empty snapshot has no entries`() {
        val bridge = LineKernBridge()
        assertTrue(bridge.state().entries.isEmpty())
        assertEquals(0f, bridge.state().savedWidth, 1e-6f)
    }

    @Test
    fun `kern mirrors glyphs and saves nonnegative width`() {
        val bridge = LineKernBridge()
        val state = bridge.kern(
            listOf(KernGlyph('读', 12f), KernGlyph('书', 12f), KernGlyph('人', 11f)),
            nowMs = 1_000L,
        )
        assertEquals(3, state.entries.size)
        assertFalse(state.entries.any { it.squeezed && it.compressedWidth <= 0f })
        assertTrue(state.savedWidth >= 0f)
    }
}
