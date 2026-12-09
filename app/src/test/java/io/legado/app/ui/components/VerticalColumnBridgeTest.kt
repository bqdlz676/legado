package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 桥接断言：经 [VerticalColumnBridge] 回读 core FontsizeHost 每行 / 每列字数。
 * 公式手算：charsPerLine = widthPx·10 / sizeX10（单字宽约等于字号 sp），整数截断。
 */
class VerticalColumnBridgeTest {

    private val bridge = VerticalColumnBridge()

    @Test
    fun `screen width 1080 and size 20 sp yields fifty four chars`() {
        // 1080·10 / 200 = 54。
        assertEquals(54, bridge.charsPerColumn(1080.0, 20.0))
    }

    @Test
    fun `column 885 point six and size 18 sp yields forty nine chars`() {
        // 885·10 / 180 = 49.16… 截断为 49，与门面既有断言口径一致。
        assertEquals(49, bridge.charsPerColumn(885.6, 18.0))
    }

    @Test
    fun `zero width or non positive font size returns zero`() {
        assertEquals(0, bridge.charsPerColumn(0.0, 18.0))
        assertEquals(0, bridge.charsPerColumn(885.6, 0.0))
    }
}
