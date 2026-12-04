package io.legado.app.core.text.layout.seal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刻法反相单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩阳刻阴刻填墨逐位相反；空字格判 empty 回空列表。
 */
class SealInvertTest {

    private val spec = SealSpec.of(sizePx = 64, borderPx = 8, style = SealStyle.ZHU_WEN)

    private fun cells() = SealLayout.layout("松风入耳", spec).cells

    @Test
    fun `阳刻字口填墨阴刻字口留白逐位相反`() {
        // 改坏：两种刻法填墨标记相同、或逐位对不上，即红。
        val yang = SealInvert.invert(cells(), SealStyle.ZHU_WEN)
        val yin = SealInvert.invert(cells(), SealStyle.BAI_WEN)

        assertFalse(yang.empty)
        assertFalse(yin.empty)
        assertEquals(4, yang.inkFilled.size)
        assertEquals(4, yin.inkFilled.size)
        assertTrue(yang.inkFilled.all { it })
        assertTrue(yin.inkFilled.none { it })
        yang.inkFilled.zip(yin.inkFilled).forEach { (a, b) ->
            assertEquals(a, !b)
        }
    }

    @Test
    fun `空字格判 empty 回空列表`() {
        // 改坏：空列表凭空补墨位，或不标 empty，即红。
        val result = SealInvert.invert(emptyList(), SealStyle.ZHU_WEN)
        assertTrue(result.empty)
        assertTrue(result.inkFilled.isEmpty())
    }
}
