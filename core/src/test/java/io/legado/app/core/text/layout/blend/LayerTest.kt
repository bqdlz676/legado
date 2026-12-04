package io.legado.app.core.text.layout.blend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Layer] 构造规整与空层标记单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：rgb 越界钳 0..255 标 clamped；alpha ≤ 0 标 empty，链中整层跳过；
 * 模式名未命中回落 NORMAL 并透传 modeInvalid。
 */
class LayerTest {

    /** ⑨alpha=0 图层标 empty：负 alpha 同样判空，构造即跳过候选。 */
    @Test
    fun `alpha 非正图层标 empty`() {
        val zero = Layer.of(listOf(200, 100, 50), 0.0, BlendMode.NORMAL)
        assertTrue(zero.empty)

        val negative = Layer.of(listOf(200, 100, 50), -0.2, BlendMode.NORMAL)
        assertTrue(negative.empty)
        assertEquals(0.0, negative.alpha, 0.0)

        val visible = Layer.of(listOf(200, 100, 50), 0.5, BlendMode.NORMAL)
        assertFalse(visible.empty)
    }

    /** rgb 越界钳 0..255 标 clamped；域内输入不标。 */
    @Test
    fun `rgb 越界钳制标 clamped`() {
        val dirty = Layer.of(listOf(-10, 128, 999), 0.8, BlendMode.MULTIPLY)
        assertTrue(dirty.clamped)
        assertEquals(listOf(0, 128, 255), dirty.rgb)

        val clean = Layer.of(listOf(30, 128, 200), 0.8, BlendMode.MULTIPLY)
        assertFalse(clean.clamped)
    }

    /** parse 解码：未知名回落 NORMAL，invalid 标记透传给统计。 */
    @Test
    fun `parse 透传模式名 invalid 标记`() {
        val layer = Layer.parse(listOf(1, 2, 3), 0.5, "UNKNOWN_MODE")
        assertEquals(BlendMode.NORMAL, layer.mode)
        assertTrue(layer.modeInvalid)
    }
}
