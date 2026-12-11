package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/**
 * W71 RTL（阿拉伯语 / 希伯来语）与本地化审计回归测试（离线纯 JVM，不触 Android / Compose /
 * ReadBook / ReadTipConfig，不依赖默认 Locale / 时区 / 时钟）。
 *
 * 覆盖：
 *  - 件 5 宽度估算：阿拉伯字母 ا、希伯来字母 א、连字 لا、阿拉伯-印度 / 波斯数字、全角
 *    Ａ：（、CJK、emoji、阿拉伯附加符号、带圈数字、上午 / 下午标记 ص/م 的估算口径；
 *  - 件 2 截断方向：LTR 默认路径回归（前缀保留 + 尾端省略号），RTL 镜像分支（后缀保留 +
 *    起点省略号），空串 / 非正槽宽 / 极窄槽 / 代理对不劈开等兜底口径；
 *  - 件 1 六槽顺序：`slots` 与 `bindingsOf` 配置身份顺序一一对应（屏幕镜像由 Compose
 *    `Row` 方向感知自动完成，本层不做屏上几何判定）；
 *  - 件 3 数字形态：六槽装配层不做 Locale 数字换算，占位符真值串原样透传；
 *  - 件 4 时间 Locale：`formatTime` 显式传入 `ar-EG` / `fa-IR` 区域可格式化，输出随区域
 *    本地化，且默认 `HH:mm` 24 小时制不带上午 / 下午标记。
 *
 * 本文件所有涉及区域的用例均显式传入 [Locale]；时刻固定，不读系统时钟。
 */
class InkChromeW71RtlAuditTest {

    // ---- 件 5：全角 / 半角 / RTL 字符宽度估算 ----

    @Test
    fun `阿拉伯字母 alef 按半角 1em 估算`() {
        assertEquals(1f, InkChromeTextWidth.charWidthEm('ا'.code), 0f)
    }

    @Test
    fun `希伯来字母 alef 按半角 1em 估算`() {
        assertEquals(1f, InkChromeTextWidth.charWidthEm('א'.code), 0f)
    }

    @Test
    fun `阿拉伯连字 لا 两字符合计 2em 估算偏保守方向`() {
        // ل(0644) + ا(0627)：模型按两个半角 1f 合计 2f；真机连字 advance 略窄于两字母相加，
        // 偏高估属安全方向（宁可少放字，不撑破槽）。
        assertEquals(2f, InkChromeTextWidth.textWidthEm("لا"), 0f)
    }

    @Test
    fun `阿拉伯-印度数字 ٠ ٩ 各按 1em 估算`() {
        assertEquals(1f, InkChromeTextWidth.charWidthEm('٠'.code), 0f)
        assertEquals(1f, InkChromeTextWidth.charWidthEm('٩'.code), 0f)
    }

    @Test
    fun `波斯数字 ۹ 按 1em 估算`() {
        assertEquals(1f, InkChromeTextWidth.charWidthEm('۹'.code), 0f)
    }

    @Test
    fun `全角字母 Ａ 冒号 ： 括号 （ 各按 2em`() {
        assertEquals(2f, InkChromeTextWidth.charWidthEm('Ａ'.code), 0f)
        assertEquals(2f, InkChromeTextWidth.charWidthEm('：'.code), 0f)
        assertEquals(2f, InkChromeTextWidth.charWidthEm('（'.code), 0f)
    }

    @Test
    fun `CJK 中文按 2em 回归`() {
        assertEquals(4f, InkChromeTextWidth.textWidthEm("中文"), 0f)
    }

    @Test
    fun `emoji 按 2em 回归`() {
        assertEquals(2f, InkChromeTextWidth.textWidthEm("😀"), 0f)
    }

    @Test
    fun `阿拉伯字母叠加元音附标 模型合计 2em`() {
        // ب(0628) + َ(064E)：064E 不在零宽组合区段表内，按 1f 计；模型合计 2f（偏保守）。
        assertEquals(2f, InkChromeTextWidth.textWidthEm("بَ"), 0f)
    }

    @Test
    fun `带圈数字 ① 按半角 1em 估算`() {
        assertEquals(1f, InkChromeTextWidth.charWidthEm('①'.code), 0f)
    }

    @Test
    fun `时间上午下午标记 ص م 各按 1em 估算`() {
        // 12 小时制自定义格式在 RTL locale 下多出 ص/م 标记；宽度模型按阿拉伯字母 1f 估算。
        assertEquals(1f, InkChromeTextWidth.charWidthEm('ص'.code), 0f)
        assertEquals(1f, InkChromeTextWidth.charWidthEm('م'.code), 0f)
    }

    // ---- 件 2：截断方向，LTR 默认路径回归 ----

    @Test
    fun `缺省形参与显式 isRtl false 结果逐字一致`() {
        val byDefault = InkChromeTextWidth.truncateToWidth("abcdef", 3.5f)
        val byFalse = InkChromeTextWidth.truncateToWidth("abcdef", 3.5f, InkChromeTextWidth.ELLIPSIS, false)
        assertEquals(byDefault, byFalse)
    }

    @Test
    fun `LTR 超宽保留前缀 省略号在逻辑尾端`() {
        val out = InkChromeTextWidth.truncateToWidth("abcdef", 3.5f)
        assertTrue(out.endsWith(InkChromeTextWidth.ELLIPSIS))
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 3.5f)
    }

    @Test
    fun `LTR 放得下原样返回不加省略号`() {
        assertEquals("abc", InkChromeTextWidth.truncateToWidth("abc", 5f))
    }

    @Test
    fun `槽宽非正两方向均返回空串`() {
        assertEquals("", InkChromeTextWidth.truncateToWidth("abc", 0f, isRtl = false))
        assertEquals("", InkChromeTextWidth.truncateToWidth("abc", -1f, isRtl = true))
    }

    @Test
    fun `极窄槽连省略号都放不下 两方向均返回空串`() {
        assertEquals("", InkChromeTextWidth.truncateToWidth("abcdef", 0.5f, isRtl = false))
        assertEquals("", InkChromeTextWidth.truncateToWidth("abcdef", 0.5f, isRtl = true))
    }

    // ---- 件 2：RTL 镜像截断分支 ----

    @Test
    fun `RTL 超宽保留逻辑后缀 省略号前置到逻辑起点`() {
        val out = InkChromeTextWidth.truncateToWidth("abcdef", 3.5f, isRtl = true)
        assertEquals("…ef", out)
        assertTrue(out.startsWith(InkChromeTextWidth.ELLIPSIS))
    }

    @Test
    fun `RTL 截断结果宽度不超过槽宽`() {
        val arabic = "السلام عليكم"
        val out = InkChromeTextWidth.truncateToWidth(arabic, 3.5f, isRtl = true)
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 3.5f)
        assertTrue(out.startsWith(InkChromeTextWidth.ELLIPSIS))
    }

    @Test
    fun `RTL 单基字放不下时省略号单独成串`() {
        val out = InkChromeTextWidth.truncateToWidth("😀", 1.5f, isRtl = true)
        assertEquals(InkChromeTextWidth.ELLIPSIS, out)
    }

    @Test
    fun `RTL 空串原样返回`() {
        assertEquals("", InkChromeTextWidth.truncateToWidth("", 4f, isRtl = true))
    }

    @Test
    fun `同一超宽串 RTL 与 LTR 截断结果不同 方向分支生效`() {
        val ltr = InkChromeTextWidth.truncateToWidth("abcdef", 3.5f, isRtl = false)
        val rtl = InkChromeTextWidth.truncateToWidth("abcdef", 3.5f, isRtl = true)
        assertNotEquals(ltr, rtl)
    }

    @Test
    fun `RTL 截断不劈开代理对 emoji 整字保留或丢弃`() {
        val out = InkChromeTextWidth.truncateToWidth("ab😀cd", 2.5f, isRtl = true)
        assertFalse(out.contains("😀"))
        assertTrue(out.startsWith(InkChromeTextWidth.ELLIPSIS))
        assertTrue(InkChromeTextWidth.textWidthEm(out) <= 2.5f)
    }

    // ---- 件 1：六槽配置身份顺序（屏上镜像交 Compose Row）----

    @Test
    fun `六槽顺序固定页眉左中右 页脚左中右`() {
        assertEquals(
            listOf(
                ChromeRegion.Header to ChromeSlot.Left,
                ChromeRegion.Header to ChromeSlot.Middle,
                ChromeRegion.Header to ChromeSlot.Right,
                ChromeRegion.Footer to ChromeSlot.Left,
                ChromeRegion.Footer to ChromeSlot.Middle,
                ChromeRegion.Footer to ChromeSlot.Right,
            ),
            InkChromeSix.slots,
        )
    }

    @Test
    fun `bindingsOf 绑定顺序与 slots 一一对应`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 1, headerLeftTemplate = null,
            headerMiddle = 2, headerMiddleTemplate = null,
            headerRight = 3, headerRightTemplate = null,
            footerLeft = 4, footerLeftTemplate = null,
            footerMiddle = 5, footerMiddleTemplate = null,
            footerRight = 6, footerRightTemplate = null,
        )
        assertEquals(InkChromeSix.slots.size, bindings.size)
        InkChromeSix.slots.forEachIndexed { index, pair ->
            assertEquals(pair.first, bindings[index].region)
            assertEquals(pair.second, bindings[index].slot)
        }
    }

    // ---- 件 3：装配层不做 Locale 数字换算，真值串原样透传 ----

    @Test
    fun `阿拉伯文与希伯来文书名章节名模板原样透传`() {
        val values = ReaderInfoValues(
            bookName = "السلام عليكم",
            chapterTitle = "שלום עולם",
            page = "3",
        )
        val out = InkChromeSix.renderTemplate("{书名} · {章节}", values)
        assertEquals("السلام عليكم · שלום עולם", out)
    }

    @Test
    fun `数字占位符真值串原样透传 装配层不做数字形态换算`() {
        // 旧壳同款 `Int.toString()` 口径：页码 / 总页数 / 章节序号 / 章节总数 / 进度串在
        // 装配层不按 Locale 重排数字；真值串（含本地数字字形）原样进槽。
        val values = ReaderInfoValues(
            page = "١٢",
            totalPages = "٣٤",
            chapter = "٥",
            totalChapters = "١٢٠",
            readProgress = "٢٥٪",
        )
        val out = InkChromeSix.renderTemplate("{页码}/{总页数} {章节序号}/{章节总数} {阅读进度}", values)
        assertEquals("١٢/٣٤ ٥/١٢٠ ٢٥٪", out)
    }

    // ---- 件 4：时间格式 Locale 显式传入，输出随区域本地化 ----

    @Test
    fun `formatTime 显式 ar-EG 区域格式化 输出与英文区域不同`() {
        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val fixedMs = 1796862600000L
        val us = InkChromeValues.formatTime(fixedMs, "HH:mm", Locale.US, zone)
        val ar = InkChromeValues.formatTime(fixedMs, "HH:mm", Locale.forLanguageTag("ar-EG"), zone)
        assertNotEquals(us, ar)
        assertTrue(ar.isNotEmpty())
    }

    @Test
    fun `formatTime 显式 fa-IR 区域格式化不抛异常`() {
        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val fixedMs = 1796862600000L
        val fa = InkChromeValues.formatTime(fixedMs, "HH:mm", Locale.forLanguageTag("fa-IR"), zone)
        assertTrue(fa.isNotEmpty())
    }

    @Test
    fun `默认 HH：mm 24 小时制不带上午下午标记 宽度无附加标记`() {
        val zone = TimeZone.getTimeZone("Asia/Shanghai")
        val fixedMs = 1796862600000L
        val ar = InkChromeValues.formatTime(fixedMs, "HH:mm", Locale.forLanguageTag("ar-EG"), zone)
        assertFalse(ar.contains("ص"))
        assertFalse(ar.contains("م"))
    }
}
