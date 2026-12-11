package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宽度预截断接线纯函数单测（W19，离线 JVM；不构造 Compose / Android 类型，
 * 槽宽 dp、字号 sp、fontScale 均以浮点入参）。
 *
 * 覆盖：dp→em 换算（fontScale=1 与 1.3 偏差）、六槽序号常量、空列表 / 越界 / 非正宽
 * 兜底不启用截断、Clip 样式不预截断、maxEm ≤0 落空串、窄槽连省略号都放不下、
 * 全角 vs 半角等宽槽不同截断结果、放得下原样返回、预截断结果宽度 ≤ 槽宽。
 *
 * 被测收口：[InkChromeLayout.slotWidthDpAt] / [InkChromeLayout.slotWidthEm] /
 * [InkChromeLayout.preTruncatedText]；宽度口径复用 `InkChromeTextWidth`。
 */
class InkChromeTextWidthWireTest {

    @Test
    fun `40dp 槽宽 12sp 字号 fontScale 1 折算 3·33em`() {
        // maxEm = 40 / (12 · 1) = 3.333…
        assertEquals(40f / 12f, InkChromeLayout.slotWidthEm(40f, 12f, 1f), 1e-3f)
    }

    @Test
    fun `fontScale 1·3 下同一槽宽可容字符数收缩到 2·56em`() {
        // maxEm = 40 / (12 · 1.3) = 2.564…；较 fontScale=1 的 3.333em 按 1/1.3 收缩。
        val scaled = InkChromeLayout.slotWidthEm(40f, 12f, 1.3f)
        assertEquals(40f / (12f * 1.3f), scaled, 1e-3f)
        assertTrue(scaled < InkChromeLayout.slotWidthEm(40f, 12f, 1f))
    }

    @Test
    fun `槽宽 字号 倍率任一非正 折算 0em 不产负值`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(0f, 12f, 1f), 0f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 0f, 1f), 0f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 12f, 0f), 0f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(-4f, 12f, 1f), 0f)
    }

    @Test
    fun `六槽序号常量 页眉 012 页脚 345`() {
        assertEquals(0, InkChromeLayout.ORDINAL_HEADER_LEFT)
        assertEquals(1, InkChromeLayout.ORDINAL_HEADER_MIDDLE)
        assertEquals(2, InkChromeLayout.ORDINAL_HEADER_RIGHT)
        assertEquals(3, InkChromeLayout.ORDINAL_FOOTER_LEFT)
        assertEquals(4, InkChromeLayout.ORDINAL_FOOTER_MIDDLE)
        assertEquals(5, InkChromeLayout.ORDINAL_FOOTER_RIGHT)
    }

    @Test
    fun `默认空列表 槽宽取值函数恒返回 null 不触发截断`() {
        // 基线等价：emptyList() 下 slotWidthDpAt 恒 null，preTruncatedText 回 null，
        // 渲染层拿原值走原 Compose Ellipsis 路径。
        assertNull(InkChromeLayout.slotWidthDpAt(emptyList(), 0))
        assertNull(InkChromeLayout.slotWidthDpAt(emptyList(), InkChromeLayout.ORDINAL_FOOTER_RIGHT))
        val enabled: String? = InkChromeLayout.preTruncatedText(
            text = "abcdef",
            slotWidthDp = null,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        assertNull(enabled)
    }

    @Test
    fun `序号越界或槽宽非正 取值函数返回 null`() {
        assertNull(InkChromeLayout.slotWidthDpAt(listOf(10f, 20f), 5))
        assertNull(InkChromeLayout.slotWidthDpAt(listOf(-4f), 0))
        assertNull(InkChromeLayout.slotWidthDpAt(listOf(0f), 0))
    }

    @Test
    fun `Clip 收尾样式即使给了槽宽也不预截断`() {
        // overflowEllipsis=false 是 Clip 口径：不擅自加省略号，preTruncatedText 回 null。
        assertNull(
            InkChromeLayout.preTruncatedText(
                text = "abcdef",
                slotWidthDp = 40f,
                fontSizeSp = 12f,
                overflowEllipsis = false,
            ),
        )
    }

    @Test
    fun `maxEm 小于等于零 截断结果落空串`() {
        assertEquals("", InkChromeTextWidth.truncateToWidth("abc", 0f))
        assertEquals("", InkChromeTextWidth.truncateToWidth("abc", -1f))
    }

    @Test
    fun `窄槽连省略号都放不下 预截断结果为空串而非半个省略号`() {
        // 4dp / 12sp = 0.333em；省略号 U+2026 按 1em 计，放不下 → ""。
        val out = InkChromeLayout.preTruncatedText(
            text = "abcdef",
            slotWidthDp = 4f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        // 等值断言本身已要求非空（null 不等于 ""），前置 null 守卫不增加覆盖，删去。
        assertEquals("", out)
    }

    @Test
    fun `等宽槽下全角串与半角串截断结果不同`() {
        // 40dp / 12sp = 3.333em：
        // 半角 "abcdef" → 保 2 个半角基字 + 省略号："ab…"；
        // 全角 "中文书名标题" → 只保 1 个全角基字 + 省略号："中…"。
        val half = InkChromeLayout.preTruncatedText(
            text = "abcdef",
            slotWidthDp = 40f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        val full = InkChromeLayout.preTruncatedText(
            text = "中文书名标题",
            slotWidthDp = 40f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        assertEquals("ab…", half)
        assertEquals("中…", full)
        assertNotEquals(half, full)
        assertTrue(InkChromeTextWidth.textWidthEm(half.orEmpty()) <= 40f / 12f)
        assertTrue(InkChromeTextWidth.textWidthEm(full.orEmpty()) <= 40f / 12f)
    }

    @Test
    fun `fontScale 1·3 收缩槽宽后半角前缀保留数减少`() {
        // fs=1.0：3.333em → "ab…"；fs=1.3：2.564em → 只保 "a…"。
        val at1 = InkChromeLayout.preTruncatedText(
            text = "abcdef",
            slotWidthDp = 40f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
            fontScale = 1f,
        )
        val at13 = InkChromeLayout.preTruncatedText(
            text = "abcdef",
            slotWidthDp = 40f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
            fontScale = 1.3f,
        )
        assertEquals("ab…", at1)
        assertEquals("a…", at13)
        assertNotEquals(at1, at13)
    }

    @Test
    fun `放得下的文本预截断原样返回 不加省略号`() {
        val out = InkChromeLayout.preTruncatedText(
            text = "abc",
            slotWidthDp = 40f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        assertEquals("abc", out)
    }

    @Test
    fun `预截断结果宽度不超过槽宽且带省略号`() {
        // 24dp / 12sp = 2em：半角 "abcdef" → "a…"，宽度 2em 封顶。
        val out = InkChromeLayout.preTruncatedText(
            text = "abcdef",
            slotWidthDp = 24f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        assertEquals("a…", out)
        assertTrue(InkChromeTextWidth.textWidthEm(out.orEmpty()) <= 2f)
        assertTrue(out.orEmpty().contains(InkChromeTextWidth.ELLIPSIS))
    }

    @Test
    fun `全角串边界相等放得下 原样返回`() {
        // 48dp / 12sp = 4em；"中文" 宽 4em，边界相等为放得下。
        val out = InkChromeLayout.preTruncatedText(
            text = "中文",
            slotWidthDp = 48f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
        )
        assertEquals("中文", out)
    }

    @Test
    fun `页脚槽序号取值 宽度表按位命中`() {
        val widths = listOf(10f, 20f, 30f, 40f, 50f, 60f)
        assertEquals(40f, requireNotNull(InkChromeLayout.slotWidthDpAt(widths, InkChromeLayout.ORDINAL_FOOTER_LEFT)), 0f)
        assertEquals(50f, requireNotNull(InkChromeLayout.slotWidthDpAt(widths, InkChromeLayout.ORDINAL_FOOTER_MIDDLE)), 0f)
        assertEquals(60f, requireNotNull(InkChromeLayout.slotWidthDpAt(widths, InkChromeLayout.ORDINAL_FOOTER_RIGHT)), 0f)
    }
}
