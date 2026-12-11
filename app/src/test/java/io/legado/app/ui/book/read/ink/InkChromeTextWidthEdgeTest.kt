package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 槽文本宽度估算边界单测（patch252-w34，离线纯 JVM，不触 Android / Compose / 配置 / FontMetrics）。
 *
 * 覆盖：国旗 / keycap / tag 序列、FE0F 升宽与 FE0E 降宽、CJK 全角标点与全角空格、
 * 韩文谚文 / 日文假名回归、中英 emoji 混排累加、混排超长书名截断、fontScale≠1 槽宽换算、
 * 空串 / 单字符 / 纯组合附加符号、ZWJ 家庭 emoji 链不放大、代理对不劈开、末尾修饰符连带回退。
 */
class InkChromeTextWidthEdgeTest {

    @Test
    fun `空串宽度为零`() {
        assertEquals(0f, InkChromeTextWidth.textWidthEm(""), 0f)
    }

    @Test
    fun `单个半角字符按 1em`() {
        assertEquals(1f, InkChromeTextWidth.textWidthEm("a"), 0f)
        assertEquals(1f, InkChromeTextWidth.textWidthEm("7"), 0f)
        assertEquals(1f, InkChromeTextWidth.textWidthEm("#"), 0f)
    }

    @Test
    fun `单个全角汉字按 2em`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("中"), 0f)
        assertEquals(4f, InkChromeTextWidth.textWidthEm("中文"), 0f)
    }

    @Test
    fun `全角中文标点逐类按 2em`() {
        val punctuation = "，。、；：？！「」『』（）《》"
        for (cp in punctuation) {
            assertEquals("全角标点应 2em：U+%04X".format(cp.code), 2f, InkChromeTextWidth.charWidthEm(cp.code), 0f)
        }
    }

    @Test
    fun `全角空格按 2em`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("　"), 0f)
    }

    @Test
    fun `韩文谚文音节按 2em 旧模型漏判回归`() {
        // 한글：AC00 / D7FC；旧区段表未收 Hangul Syllables，被误判半角 1em。
        assertEquals(4f, InkChromeTextWidth.textWidthEm("한글"), 0f)
        assertEquals(2f, InkChromeTextWidth.charWidthEm(0xAC00), 0f)
    }

    @Test
    fun `日文平假名按 2em`() {
        assertEquals(10f, InkChromeTextWidth.textWidthEm("ひらがな"), 0f)
    }

    @Test
    fun `日文片假名按 2em`() {
        assertEquals(8f, InkChromeTextWidth.textWidthEm("カタカナ"), 0f)
    }

    @Test
    fun `单个 emoji 按 2em`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("😀"), 0f)
        assertEquals(2f, InkChromeTextWidth.charWidthEm(0x1F600), 0f)
    }

    @Test
    fun `国旗成对地区指示符整条按 2em`() {
        // 🇨🇳 = 1F1E8 1F1F3；一对指示符渲染一面旗，整条 2em，不按两个 emoji 计 4em。
        val china = "\uD83C\uDDE8\uD83C\uDDF3"
        assertEquals(2f, InkChromeTextWidth.textWidthEm(china), 0f)
        val usa = "\uD83C\uDDFA\uD83C\uDDF8"
        assertEquals(2f, InkChromeTextWidth.textWidthEm(usa), 0f)
    }

    @Test
    fun `落单地区指示符按 2em`() {
        // 串中只有一个指示符、未配对：按单个 emoji 2em 计。
        assertEquals(2f, InkChromeTextWidth.charWidthEm(0x1F1E8), 0f)
    }

    @Test
    fun `keycap 数字序列整条按 2em`() {
        // 1️⃣ = '1' FE0F 20E3；整条按键帽 emoji 2em，后缀 FE0F / 20E3 0em。
        assertEquals(2f, InkChromeTextWidth.textWidthEm("1️⃣"), 0f)
        assertEquals(2f, InkChromeTextWidth.textWidthEm("9\uFE0F\u20E3"), 0f)
    }

    @Test
    fun `keycap 井号序列整条按 2em`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("#️⃣"), 0f)
    }

    @Test
    fun `keycap 星号序列整条按 2em`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("*️⃣"), 0f)
    }

    @Test
    fun `tag 序列威尔士旗整条按 2em`() {
        // 🏴󠁧󠁢󠁷󠁬󠁳󠁿 = 1F3F4 + E0067 E0062 E0077 E006C E0073 + E007F；
        // 旗基 2em，tag 字母与 Cancel Tag 0em；整条旗 2em。
        val wales = StringBuilder()
            .appendCodePoint(0x1F3F4)
            .appendCodePoint(0xE0067)
            .appendCodePoint(0xE0062)
            .appendCodePoint(0xE0077)
            .appendCodePoint(0xE006C)
            .appendCodePoint(0xE0073)
            .appendCodePoint(0xE007F)
            .toString()
        assertEquals(2f, InkChromeTextWidth.textWidthEm(wales), 0f)
    }

    @Test
    fun `FE0F 将半角基字升为 emoji 宽`() {
        // # FE0F：FE0F 请求 emoji 呈现，半角基字由 1em 升为 2em。
        assertEquals(2f, InkChromeTextWidth.textWidthEm("#\uFE0F"), 0f)
        assertEquals(2f, InkChromeTextWidth.textWidthEm("9\uFE0F"), 0f)
    }

    @Test
    fun `FE0E 将象形基字降为文本宽`() {
        // ☀︎ = 2600 FE0E：FE0E 请求文本呈现，象形基字由 2em 降为 1em。
        assertEquals(1f, InkChromeTextWidth.textWidthEm("☀\uFE0E"), 0f)
    }

    @Test
    fun `ZWJ 家庭链整条按 1 个 emoji 不放大`() {
        // 👨 ZWJ 👩 ZWJ 👧：首 emoji 2f，两个续件经 ZWJ 规则计 0f，整条链 2f。
        // 合并自 InkChromeTextWidthTest.kt 旧同名用例（S3 跨文件去重，本件为保留方）。
        assertEquals(2f, InkChromeTextWidth.textWidthEm("👨‍👩‍👧"), 0f)
    }

    @Test
    fun `纯组合附加符号串宽度为零`() {
        // 合并自 InkChromeTextWidthTest.kt 旧 `组合附加符号不计宽` 用例（S4）；
        // 本件另含纯附加符号串 0f 增量，覆盖更全，作为保留方。
        assertEquals(0f, InkChromeTextWidth.textWidthEm("\u0300\u0301\u20E3"), 0f)
        assertEquals(1f, InkChromeTextWidth.textWidthEm("a\u0300"), 0f)
    }

    @Test
    fun `中英 emoji 混排累加宽度正确`() {
        // a 1 + 中 2 + 😀 2 = 5em。
        assertEquals(5f, InkChromeTextWidth.textWidthEm("a中😀"), 0f)
        // abc 3 + 中文 4 = 7em。
        assertEquals(7f, InkChromeTextWidth.textWidthEm("abc中文"), 0f)
    }

    @Test
    fun `混排超长书名截断结果不超槽宽`() {
        val title = "三体：地球往事🌍"
        val out = InkChromeTextWidth.truncateToWidth(title, 5f)
        assertTrue(out.contains(InkChromeTextWidth.ELLIPSIS))
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 5f)
    }

    @Test
    fun `截断不劈开代理对 emoji 整字保留或丢弃`() {
        val out = InkChromeTextWidth.truncateToWidth("ab😀cd", 2.5f)
        // 2.5em：a 整字 + 省略号装得下；😀 2em 装不下，整字不进结果，代理对不劈开。
        assertFalse(out.contains("😀"))
        assertTrue(out.contains(InkChromeTextWidth.ELLIPSIS))
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 2.5f)
    }

    @Test
    fun `截断末尾不留孤立 FE0F 连带前字一起回退`() {
        // 整条串超槽：☀ FE0F x 中 = 5f；3.5f 槽内前缀落刀后，FE0F 不得挂在尾端。
        // 合并自 InkChromeTextWidthTest.kt 旧 FE0F 回退用例（S5 跨文件去重，本件为保留方）。
        val out = InkChromeTextWidth.truncateToWidth("☀\uFE0Fx中", 3.5f)
        assertTrue(out.endsWith(InkChromeTextWidth.ELLIPSIS))
        assertFalse(out.endsWith("\uFE0F"))
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 3.5f)
    }

    @Test
    fun `fontScale 1 槽宽换算 40dp 12sp 为 3.333em`() {
        assertEquals(40f / 12f, InkChromeTextWidth.slotWidthEm(40f, 12f, 1f), 1e-3f)
    }

    @Test
    fun `fontScale 1.3 槽宽换算按 1 比 1.3 收缩`() {
        val scaled = InkChromeTextWidth.slotWidthEm(40f, 12f, 1.3f)
        assertEquals(40f / (12f * 1.3f), scaled, 1e-3f)
        assertTrue(scaled < InkChromeTextWidth.slotWidthEm(40f, 12f, 1f))
    }

    @Test
    fun `槽宽换算入参非正回落 0em 不产负值`() {
        assertEquals(0f, InkChromeTextWidth.slotWidthEm(0f, 12f, 1f), 0f)
        assertEquals(0f, InkChromeTextWidth.slotWidthEm(40f, 0f, 1f), 0f)
        assertEquals(0f, InkChromeTextWidth.slotWidthEm(40f, 12f, 0f), 0f)
        assertEquals(0f, InkChromeTextWidth.slotWidthEm(-4f, 12f, 1f), 0f)
    }

    @Test
    fun `fitsInSlot 边界相等为 true 差一点为 false`() {
        // 合并自 InkChromeTextWidthTest.kt 旧同名用例（S2 跨文件去重，本件为保留方）。
        assertTrue(InkChromeTextWidth.fitsInSlot("abc", 3f))
        assertFalse(InkChromeTextWidth.fitsInSlot("abc", 2.99f))
    }
}
