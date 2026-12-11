package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 槽文本宽度估算 + 安全截断纯函数单测（离线 JVM，不触 Android / Compose / 配置）。
 *
 * 覆盖：空串、半角累加、全角中文、单 emoji、肤色修饰符不计宽、叠加组合附加符号不计宽、
 * 变体选择符不计宽、控制字符不计宽、超宽截断宽度约束与省略号、maxEm ≤0 兜底、极窄槽兜底、
 * 放得下原样返回、fitsInSlot 全角边界相等、代理对不劈开、单基字放不下时省略号单独成串、
 * 全角标点 / 全角空格。ZWJ 家庭链 / 单附加符号 / 半角 fitsInSlot / FE0F 末尾回退见 EdgeTest。
 */
class InkChromeTextWidthTest {

    @Test
    fun `空串宽度为零`() {
        assertEquals(0f, InkChromeTextWidth.textWidthEm(""), 0f)
    }

    @Test
    fun `半角 ASCII 按每字 1em 累加`() {
        assertEquals(3f, InkChromeTextWidth.textWidthEm("abc"), 0f)
    }

    @Test
    fun `全角中文按每字 2em`() {
        assertEquals(4f, InkChromeTextWidth.textWidthEm("中文"), 0f)
    }

    @Test
    fun `单个 emoji 按 2em 计宽`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("😀"), 0f)
    }

    @Test
    fun `emoji 肤色修饰符不计宽 挂在基字上整条 2em`() {
        // 👩🏽 = 👩(1F469) + 🏽(1F3FD 肤色修饰符)；修饰符 0f，整条仍按 1 个 emoji 2em。
        // ZWJ 家庭链口径由 InkChromeTextWidthEdgeTest.kt:133 承担（合并自本件旧 ZWJ 用例）。
        assertEquals(2f, InkChromeTextWidth.textWidthEm("👩🏽"), 0f)
    }

    @Test
    fun `同一基字叠加两个组合附加符号 仍只计基字宽`() {
        // a + ̄(0300) + ´(0301)：两个附加符号均 0f，基字 a 1f，整条 1f。
        // 单附加符号 a\u0300 口径由 InkChromeTextWidthEdgeTest.kt:141 承担（合并自本件旧用例）。
        assertEquals(1f, InkChromeTextWidth.textWidthEm("a\u0300\u0301"), 0f)
    }

    @Test
    fun `变体选择符 FE0F 不计宽`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("☀\uFE0F"), 0f)
    }

    @Test
    fun `控制字符不计宽`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("a\tb"), 0f)
    }

    @Test
    fun `超宽截断结果宽度不超过槽宽且带省略号`() {
        val out = InkChromeTextWidth.truncateToWidth("abcdef", 3.5f)
        assertTrue(out.contains(InkChromeTextWidth.ELLIPSIS))
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 3.5f)
    }

    @Test
    fun `maxEm 小于等于零返回空串`() {
        assertEquals("", InkChromeTextWidth.truncateToWidth("abc", 0f))
        assertEquals("", InkChromeTextWidth.truncateToWidth("abc", -1f))
    }

    @Test
    fun `极窄槽宽连省略号都放不下时返回空串`() {
        // 省略号 U+2026 按 1em 计；0.5em 槽放不下，兜底空串，不产出半个省略号。
        assertEquals("", InkChromeTextWidth.truncateToWidth("abcdef", 0.5f))
    }

    @Test
    fun `放得下的文本原样返回 不加省略号`() {
        assertEquals("abc", InkChromeTextWidth.truncateToWidth("abc", 5f))
    }

    @Test
    fun `fitsInSlot 全角串边界相等为 true 差一点为 false`() {
        // 全角「中文」宽 4em：边界相等放得下，3.99em 差一点放不下。
        // 半角 abc 边界口径由 InkChromeTextWidthEdgeTest.kt:199 承担（合并自本件旧用例）。
        assertTrue(InkChromeTextWidth.fitsInSlot("中文", 4f))
        assertFalse(InkChromeTextWidth.fitsInSlot("中文", 3.99f))
    }

    @Test
    fun `截断不劈开代理对 emoji 要么整字保留要么整字丢弃`() {
        val out = InkChromeTextWidth.truncateToWidth("ab😀cd", 2.5f)
        // 2.5em：a 整字 + 省略号装得下；😀 2em 装不下，整字不进结果，代理对不劈开。
        assertFalse(out.contains("😀"))
        assertTrue(out.contains(InkChromeTextWidth.ELLIPSIS))
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 2.5f)
    }

    @Test
    fun `单基字放不下时省略号单独成串 不留半个基字`() {
        // 😀 2em，1.5em 槽连基字带省略号放不下；省略号自身 1em 放得下 → 单独返回省略号。
        // FE0F 末尾连带回退口径由 InkChromeTextWidthEdgeTest.kt:170 承担（合并自本件旧用例）。
        val out = InkChromeTextWidth.truncateToWidth("😀", 1.5f)
        assertEquals(InkChromeTextWidth.ELLIPSIS, out)
    }

    @Test
    fun `全角标点与全角空格按 2em 计`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("，"), 0f)
        assertEquals(2f, InkChromeTextWidth.textWidthEm("　"), 0f)
    }

    @Test
    fun `单 code point 宽度直查 半角全角emoji控制字符口径固定`() {
        assertEquals(1f, InkChromeTextWidth.charWidthEm('a'.code), 0f)
        assertEquals(2f, InkChromeTextWidth.charWidthEm('中'.code), 0f)
        assertEquals(2f, InkChromeTextWidth.charWidthEm(0x1F600), 0f)
        assertEquals(0f, InkChromeTextWidth.charWidthEm('\n'.code), 0f)
    }
}
