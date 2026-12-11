package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkTokensSupplement] 单测（纯 JVM）。
 *
 * 三组断言：
 *  - 取值与两桶原本写进 `ComponentPalette` 的字面量逐位一致（绕行不能改值）；
 *  - 三个值互不相同（同值等于三态视觉不可分）；
 *  - alpha 通道能正确解出（0x73 / 0x4D / 0x26）。
 */
class InkTokensSupplementTest {

    @Test
    fun `values match the literals the two buckets wrote into ComponentPalette`() {
        assertEquals(0x73D4A54AL, InkTokensSupplement.SHADOW_GOLD_HOVER_ARGB)
        assertEquals(0x4DC23B2EL, InkTokensSupplement.SHADOW_ACCENT_PRESSED_ARGB)
        assertEquals(0x269B9687L, InkTokensSupplement.SKELETON_SHADE_ARGB)
    }

    @Test
    fun `three values are distinct`() {
        assertTrue(InkTokensSupplement.hasNoDuplicateValues())
        assertEquals(3, InkTokensSupplement.all.size)
    }

    @Test
    fun `alpha channels decode as documented`() {
        assertEquals(0x73, InkTokensSupplement.alphaOf(InkTokensSupplement.SHADOW_GOLD_HOVER_ARGB))
        assertEquals(0x4D, InkTokensSupplement.alphaOf(InkTokensSupplement.SHADOW_ACCENT_PRESSED_ARGB))
        assertEquals(0x26, InkTokensSupplement.alphaOf(InkTokensSupplement.SKELETON_SHADE_ARGB))
    }

    @Test
    fun `alpha is a byte not a full int`() {
        val a = InkTokensSupplement.alphaOf(InkTokensSupplement.SHADOW_GOLD_HOVER_ARGB)
        assertTrue(a in 0..255)
        assertFalse(a > 0xFF)
    }
}
