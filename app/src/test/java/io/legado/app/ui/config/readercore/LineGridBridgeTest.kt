package io.legado.app.ui.config.readercore

import io.legado.app.ui.config.readercore.bridge.LineGridBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 行网格桥：空态 / 布局行数镜像。 */
class LineGridBridgeTest {

    @Test
    fun `empty snapshot has no rows`() {
        val bridge = LineGridBridge()
        assertTrue(bridge.state().rows.isEmpty())
        assertEquals(0f, bridge.state().contentHeight, 1e-6f)
    }

    @Test
    fun `layout mirrors line count`() {
        val bridge = LineGridBridge()
        val state = bridge.layout(
            lineCount = 8,
            lineHeight = 24f,
            baseline = 18f,
            firstDrop = 0f,
            tailSpace = 6f,
            nowMs = 1_000L,
        )
        assertEquals(8, state.rows.size)
        assertEquals(1_000L, state.nowMs)
    }
}
