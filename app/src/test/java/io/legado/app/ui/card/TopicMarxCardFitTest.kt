package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 马克思 / 党史卡竖排标题截断单测（纯 JVM，不拉起 Compose 与 Android 运行时）。
 *
 * 钉住三条契约：
 * 1. 不超长：≤6 个码点的标题原样直排，不加省略号；
 * 2. 超长：前五字 + 省略号，省略号占最后一格，总格数恒为上限 6；
 * 3. 代理对不劈半：emoji 与 CJK 扩展 B（𠮷，码点 U+20BB7）在 UTF-16 里占两个 Char，
 *    截断与拆分都按码点走，结果里不能出现孤立代理对（真机表现为方块 �）。
 *
 * 样例全部为合成串，无语料种子、无网络、无真实史实条目。
 */
class TopicMarxCardFitTest {

    /** 竖排标题格数上限，与生产侧 VERTICAL_TITLE_MAX_CHARS 同值；测试只守格数契约。 */
    private val maxSlots = 6

    @Test
    fun `short cjk title keeps every codepoint in order and adds no ellipsis`() {
        val units = verticalTitleUnits("马克思")
        assertEquals(listOf("马", "克", "思"), units)
        assertFalse(units.contains(CardTextFit.ELLIPSIS))
    }

    @Test
    fun `six codepoint title stays whole without ellipsis`() {
        // 「马克思主义思」经 codePointCount 核为 6 个码点（边界值：≤6 原样直排，不加省略号）。
        val units = verticalTitleUnits("马克思主义思")
        assertEquals(maxSlots, units.size)
        assertEquals(listOf("马", "克", "思", "主", "义", "思"), units)
        assertFalse(units.contains(CardTextFit.ELLIPSIS))
    }

    @Test
    fun `seven cjk codepoints keep five then finish with ellipsis slot`() {
        // 「马克思主义思想」为 7 个码点（>6）：取前五码点 + 省略号，省略号占最后一格，总格数恒为 6。
        val units = verticalTitleUnits("马克思主义思想")
        assertEquals(maxSlots, units.size)
        assertEquals(CardTextFit.ELLIPSIS, units.last())
        assertEquals(listOf("马", "克", "思", "主", "义"), units.dropLast(1))
    }

    @Test
    fun `nine cjk codepoints keep five then finish with ellipsis slot`() {
        // 「马克思主义唯物史观」为 9 个码点（>6）：同口径截断，前五码点 + 末格省略号共 6 格。
        val units = verticalTitleUnits("马克思主义唯物史观")
        assertEquals(maxSlots, units.size)
        assertEquals(CardTextFit.ELLIPSIS, units.last())
        assertEquals(listOf("马", "克", "思", "主", "义"), units.dropLast(1))
    }

    @Test
    fun `emoji title keeps surrogate pairs whole and caps slot count`() {
        val units = verticalTitleUnits("🔥".repeat(7))
        assertEquals(maxSlots, units.size)
        assertEquals(CardTextFit.ELLIPSIS, units.last())
        units.dropLast(1).forEach { unit ->
            assertEquals(1, unit.codePointCount(0, unit.length))
            assertFalse(hasLoneSurrogate(unit))
        }
        assertFalse(hasLoneSurrogate(units.joinToString("")))
    }

    @Test
    fun `ext b han glyph keeps whole without half surrogate`() {
        val glyph = "𠮷"
        val units = verticalTitleUnits(glyph.repeat(7))
        assertEquals(maxSlots, units.size)
        assertEquals(CardTextFit.ELLIPSIS, units.last())
        units.dropLast(1).forEach { unit ->
            assertEquals(glyph.codePointAt(0), unit.codePointAt(0))
            assertEquals(2, unit.length)
        }
        assertFalse(hasLoneSurrogate(units.joinToString("")))
    }

    @Test
    fun `mixed cjk emoji and ext b title never splits a pair`() {
        val units = verticalTitleUnits("马🔥𠮷克🔥思𠮷义")
        assertTrue(units.size <= maxSlots)
        assertEquals(CardTextFit.ELLIPSIS, units.last())
        assertFalse(hasLoneSurrogate(units.joinToString("")))
    }

    @Test
    fun `blank title yields empty slots`() {
        assertTrue(verticalTitleUnits("   ").isEmpty())
    }

    /** 扫描整串：存在孤立高 / 低代理即视为劈半；成对代理返回 false。 */
    private fun hasLoneSurrogate(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (Character.isHighSurrogate(ch)) {
                if (i + 1 >= text.length || !Character.isLowSurrogate(text[i + 1])) return true
            } else if (Character.isLowSurrogate(ch)) {
                return true
            }
            i += Character.charCount(text.codePointAt(i))
        }
        return false
    }
}
