package io.legado.app.ui.config.readercore

import io.legado.app.core.host.fontfallback.FontMark
import io.legado.app.core.host.fontfallback.FontStage
import io.legado.app.ui.config.readercore.bridge.FontFallbackBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体回退桥接缝单测：经 [FontFallbackBridge] 对 core 缺字裁决状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：覆盖码位由主字体命中回执；
 *  - 空态 / 缺字：未知家族裁决回执 tofu，family 为 null；
 *  - 非法输入：主字体名为空进 Failed，记 INVALID。
 */
class FontFallbackBridgeTest {

    @Test
    fun `covered codepoint resolves to primary family`() {
        val bridge = FontFallbackBridge()
        bridge.register(
            primary = "宋体",
            fallbacks = listOf("黑体"),
            ranges = listOf(IntRange(0x4E00, 0x4EFF)),
        )
        val result = bridge.resolve(family = "宋体", codePoint = 0x4E2D)
        assertEquals("宋体", result?.family)
        assertFalse(result?.tofu == true)
        assertEquals(FontMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `unknown family resolves to tofu`() {
        val bridge = FontFallbackBridge()
        val result = bridge.resolve(family = "未知", codePoint = 0x4E2D)
        assertTrue(result?.tofu == true)
        assertNull(result?.family)
        assertEquals(FontMark.MISS, bridge.lastMark())
        assertEquals(FontStage.Empty, bridge.stage())
    }

    @Test
    fun `blank primary family lands failed`() {
        val bridge = FontFallbackBridge()
        bridge.register(primary = "", fallbacks = emptyList(), ranges = emptyList())
        assertEquals(FontStage.Failed, bridge.stage())
        assertEquals(FontMark.INVALID, bridge.lastMark())
    }
}
