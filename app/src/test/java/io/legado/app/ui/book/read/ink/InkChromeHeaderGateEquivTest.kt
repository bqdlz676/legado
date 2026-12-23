package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W46 页眉门禁开关 `gateHeaderProgress` 两档等价性单测（离线 JVM，不触 Android /
 * ReadTipConfig / ReadBook / Compose）。
 *
 * 背景（W40 审计表第 1 项）：`InkChromeSix.assemble(..., gateHeaderProgress = false)`
 * 回退档此前只在 `InkChromeSixTest.kt` 两处单点钉文本，从未在同一 `bindings` + `values`
 * 上与默认 `true` 档逐字段对照；W37 的 216 行矩阵对照的是**页脚**门禁两档
 * （`gateFooterProgress`），页眉这个开关是另一个维度，本件补齐机械等价证据。
 *
 * 两分支口径（实读 `InkChromeSix.kt:297-299`）：
 *  - `gateHeaderProgress = true`（默认）：页眉槽模板命中进度类占位符
 *    （`{阅读进度}` / `{页码}` / `{总页数}` / `{章节序号}` / `{章节总数}`）且章未就绪时，
 *    整槽落空串；非进度槽（`{书名}` / `{章节}` / `{时间}` / `{电量}` / 电量图标 /
 *    `{剩余时长}`）照常上屏；
 *  - `gateHeaderProgress = false`（回退旧行为）：页眉槽一律不做 `chapterReady` 门禁，
 *    渲染文本原样上屏；
 *  - 可见性公式两档相同：`headerVisible = headerHasText && InkChrome.headerVisible(...)`，
 *    开关不直接参与可见性裁决，只通过槽文本是否落空间接影响 `headerHasText`。
 *
 * 对照方法：同一组 `bindings` + `values` 分别以 `gateHeaderProgress = true` / `false`
 * 装配，逐字比较 `headerLeft` / `headerMiddle` / `headerRight` / `headerVisible`；
 * 等价档用 [assertEquivalent] 四字段全量逐字比对，不等价输入单独钉住现状
 * （注释标明「true/false 在此输入下不同，当前默认 true」）。
 */
class InkChromeHeaderGateEquivTest {

    private fun values(
        bookName: String = "红楼梦",
        chapterTitle: String = "第一章 风起",
        page: String = "3",
        totalPages: String = "12",
        readProgress: String = "25%",
        chapter: String = "1",
        totalChapters: String = "120",
        time: String = "08:30",
        battery: Int = 100,
        remain: String = "剩 3 分钟",
    ) = ReaderInfoValues(
        bookName = bookName,
        chapterTitle = chapterTitle,
        time = time,
        battery = battery,
        page = page,
        totalPages = totalPages,
        readProgress = readProgress,
        chapter = chapter,
        totalChapters = totalChapters,
        remain = remain,
    )

    /** 只配页眉三槽（模板串；null = 回落编号 0 空模板），页脚三槽全空。 */
    private fun headerBindings(
        left: String? = null,
        middle: String? = null,
        right: String? = null,
    ): List<ChromeBinding> = InkChromeSix.bindingsOf(
        0, left, 0, middle, 0, right,
        0, null, 0, null, 0, null,
    )

    /**
     * 同一份 `bindings` + `values` 跑两档：先默认 `true`，再回退 `false`。
     * 页脚门禁固定默认 `true`，本件只对照页眉开关维度。
     */
    private fun pair(
        bindings: List<ChromeBinding>,
        values: ReaderInfoValues = values(),
        headerMode: Int = HeaderMode.SHOW,
        statusBarVisible: Boolean = false,
        chapterReady: Boolean,
    ): Pair<ChromeSlotTexts, ChromeSlotTexts> {
        val on = InkChromeSix.assemble(
            bindings, values,
            headerMode = headerMode,
            statusBarVisible = statusBarVisible,
            chapterReady = chapterReady,
            gateHeaderProgress = true,
        )
        val off = InkChromeSix.assemble(
            bindings, values,
            headerMode = headerMode,
            statusBarVisible = statusBarVisible,
            chapterReady = chapterReady,
            gateHeaderProgress = false,
        )
        return on to off
    }

    /** 等价断言：页眉三槽文本逐字相等 + 可见性相等，四字段缺一不可。 */
    private fun assertEquivalent(label: String, on: ChromeSlotTexts, off: ChromeSlotTexts) {
        assertEquals("$label · headerLeft", on.headerLeft, off.headerLeft)
        assertEquals("$label · headerMiddle", on.headerMiddle, off.headerMiddle)
        assertEquals("$label · headerRight", on.headerRight, off.headerRight)
        assertEquals("$label · headerVisible", on.headerVisible, off.headerVisible)
    }

    // ---- A. 章就绪：门禁不生效，两档对任意输入等价 ----

    @Test
    fun `就绪 全空配置 两档四字段等价`() {
        val (on, off) = pair(headerBindings(), chapterReady = true)
        assertEquivalent("就绪/全空/SHOW", on, off)
        assertEquals("", on.headerLeft)
        assertFalse(on.headerVisible)
    }

    @Test
    fun `就绪 纯进度槽 两档均原样上屏 等价`() {
        val (on, off) = pair(headerBindings(left = "{阅读进度}"), chapterReady = true)
        assertEquivalent("就绪/纯进度/SHOW", on, off)
        assertEquals("25%", on.headerLeft)
        assertTrue(on.headerVisible)
    }

    @Test
    fun `就绪 书名页码混排槽 两档均原样上屏 等价`() {
        val (on, off) = pair(headerBindings(left = "{书名} {页码}"), chapterReady = true)
        assertEquivalent("就绪/混排/SHOW", on, off)
        assertEquals("红楼梦 3", on.headerLeft)
    }

    @Test
    fun `就绪 纯非进度时间槽 两档等价`() {
        val (on, off) = pair(headerBindings(middle = "{时间}"), chapterReady = true)
        assertEquivalent("就绪/纯非进度/SHOW", on, off)
        assertEquals("08:30", on.headerMiddle)
    }

    @Test
    fun `就绪 纯进度槽 随状态栏模式 状态栏隐藏 两档等价`() {
        val (on, off) = pair(
            headerBindings(right = "{页码}/{总页数}"),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR,
            statusBarVisible = false,
            chapterReady = true,
        )
        assertEquivalent("就绪/纯进度/FOLLOW 栏隐", on, off)
        assertEquals("3/12", on.headerRight)
        assertTrue(on.headerVisible)
    }

    @Test
    fun `就绪 混排槽 始终隐藏模式 两档可见性均为假 等价`() {
        val (on, off) = pair(
            headerBindings(left = "{书名} {阅读进度}"),
            headerMode = HeaderMode.HIDE,
            chapterReady = true,
        )
        assertEquivalent("就绪/混排/HIDE", on, off)
        assertFalse(on.headerVisible)
    }

    @Test
    fun `就绪 三槽满配 时间 书名 页码 两档逐字段等价`() {
        val bindings = headerBindings(
            left = "{时间}",
            middle = "{书名}",
            right = "{页码}/{总页数}",
        )
        val (on, off) = pair(bindings, chapterReady = true)
        assertEquivalent("就绪/满配/SHOW", on, off)
        assertEquals("08:30", on.headerLeft)
        assertEquals("红楼梦", on.headerMiddle)
        assertEquals("3/12", on.headerRight)
        assertTrue(on.headerVisible)
    }

    @Test
    fun `就绪 旧类型编号回落模板 进度编号 两档等价`() {
        // 编号 5 = totalProgress，回落模板 `{阅读进度}`（ReaderInfoTemplate.fromLegacy）。
        val bindings = listOf(
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Left, 5, null),
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Middle, 0, null),
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Right, 0, null),
        )
        val (on, off) = pair(bindings, chapterReady = true)
        assertEquivalent("就绪/编号回落/SHOW", on, off)
        assertEquals("25%", on.headerLeft)
    }

    // ---- B. 章未就绪 + 空槽 / 纯非进度槽：两档等价 ----

    @Test
    fun `未就绪 全空配置 两档四字段等价 均不可见`() {
        val (on, off) = pair(headerBindings(), chapterReady = false)
        assertEquivalent("未就绪/全空/SHOW", on, off)
        assertFalse(on.headerVisible)
    }

    @Test
    fun `未就绪 全空配置 随状态栏模式 两档等价`() {
        val (on, off) = pair(
            headerBindings(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR,
            statusBarVisible = false,
            chapterReady = false,
        )
        assertEquivalent("未就绪/全空/FOLLOW 栏隐", on, off)
    }

    @Test
    fun `未就绪 全空配置 始终隐藏模式 两档等价`() {
        val (on, off) = pair(
            headerBindings(),
            headerMode = HeaderMode.HIDE,
            chapterReady = false,
        )
        assertEquivalent("未就绪/全空/HIDE", on, off)
    }

    @Test
    fun `未就绪 纯时间槽 两档均照显 等价`() {
        val (on, off) = pair(headerBindings(left = "{时间}"), chapterReady = false)
        assertEquivalent("未就绪/时间/SHOW", on, off)
        assertEquals("08:30", on.headerLeft)
        assertTrue(on.headerVisible)
    }

    @Test
    fun `未就绪 纯电量槽 两档均照显 等价`() {
        val (on, off) = pair(headerBindings(middle = "{电量}"), chapterReady = false)
        assertEquivalent("未就绪/电量/SHOW", on, off)
        assertEquals("100%", on.headerMiddle)
    }

    @Test
    fun `未就绪 纯书名槽 随状态栏模式 两档等价`() {
        val (on, off) = pair(
            headerBindings(right = "{书名}"),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR,
            statusBarVisible = false,
            chapterReady = false,
        )
        assertEquivalent("未就绪/书名/FOLLOW 栏隐", on, off)
        assertEquals("红楼梦", on.headerRight)
        assertTrue(on.headerVisible)
    }

    @Test
    fun `未就绪 纯章节标题槽 始终隐藏模式 两档可见性均假 等价`() {
        val (on, off) = pair(
            headerBindings(left = "{章节}"),
            headerMode = HeaderMode.HIDE,
            chapterReady = false,
        )
        assertEquivalent("未就绪/章节标题/HIDE", on, off)
        assertFalse(on.headerVisible)
    }

    @Test
    fun `未就绪 电量图标槽 随状态栏模式 状态栏可见 两档均不可见 等价`() {
        val (on, off) = pair(
            headerBindings(left = "{电量图标}"),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR,
            statusBarVisible = true,
            chapterReady = false,
        )
        assertEquivalent("未就绪/电量图标/FOLLOW 栏显", on, off)
        assertFalse(on.headerVisible)
    }

    @Test
    fun `未就绪 书名加时间非进度混排 两档均照显 等价`() {
        val (on, off) = pair(headerBindings(left = "{书名} {时间}"), chapterReady = false)
        assertEquivalent("未就绪/非进度混排/SHOW", on, off)
        assertEquals("红楼梦 08:30", on.headerLeft)
    }

    @Test
    fun `未就绪 空模板与纯空白模板 两档均落空 等价`() {
        val bindings = headerBindings(left = "", middle = "   ", right = null)
        val (on, off) = pair(bindings, chapterReady = false)
        assertEquivalent("未就绪/空白模板/SHOW", on, off)
        assertFalse(on.headerVisible)
    }

    // ---- C. 章未就绪 + 进度类槽：存在不等价输入（钉住现状，当前默认 true） ----
    //
    // 以下用例 true/false 在此输入下不同，当前默认 true：true 档进度槽落空串、整行
    // 可能随之不可见；false 档回退旧行为，进度 / 页码文本原样上屏。这是设计内的回退
    // 口径，不是渲染事故；断言按现状钉死，后续若删开关或改默认需同步改这批用例。

    @Test
    fun `未就绪 纯阅读进度槽 true 落空 false 原样上屏 可见性随有字翻转`() {
        val (on, off) = pair(headerBindings(left = "{阅读进度}"), chapterReady = false)
        // true：进度槽落空，三槽无字 → 行不可见。
        assertEquals("", on.headerLeft)
        assertFalse(on.headerVisible)
        // false：回退旧行为，"25%" 原样上屏 → 行可见。两档不同，当前默认 true。
        assertEquals("25%", off.headerLeft)
        assertTrue(off.headerVisible)
    }

    @Test
    fun `未就绪 页码总页数槽 true 落空 false 原样上屏`() {
        val (on, off) = pair(headerBindings(middle = "{页码}/{总页数}"), chapterReady = false)
        assertEquals("", on.headerMiddle)
        assertEquals("3/12", off.headerMiddle)
        assertTrue(off.headerVisible)
    }

    @Test
    fun `未就绪 书名页码混排槽 true 整槽落空 false 书名页码原样保留`() {
        val (on, off) = pair(headerBindings(right = "{书名} {页码}"), chapterReady = false)
        // 保守口径：混排槽含任一进度占位符即整槽落空，不做半槽保留。
        assertEquals("", on.headerRight)
        assertFalse(on.headerVisible)
        assertEquals("红楼梦 3", off.headerRight)
        assertTrue(off.headerVisible)
    }

    @Test
    fun `未就绪 章节序号章节总数槽 true 落空 false 原样上屏`() {
        val (on, off) = pair(headerBindings(left = "{章节序号}/{章节总数}"), chapterReady = false)
        assertEquals("", on.headerLeft)
        assertEquals("1/120", off.headerLeft)
    }

    @Test
    fun `未就绪 进度槽与非进度槽并存 进度槽不等价 时间槽等价 行均可见`() {
        val bindings = headerBindings(left = "{阅读进度}", middle = "{时间}")
        val (on, off) = pair(bindings, chapterReady = false)
        // 左槽（进度）：true 落空 / false 上屏；中槽（时间）两档一致。
        assertEquals("", on.headerLeft)
        assertEquals("25%", off.headerLeft)
        assertEquals(on.headerMiddle, off.headerMiddle)
        assertEquals("08:30", on.headerMiddle)
        // 时间槽托底，两档行均可见，可见性不翻转。
        assertTrue(on.headerVisible)
        assertTrue(off.headerVisible)
    }

    @Test
    fun `未就绪 混排槽 随状态栏模式 栏隐 槽不等价且可见性翻转`() {
        val (on, off) = pair(
            headerBindings(left = "{书名} {页码}"),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR,
            statusBarVisible = false,
            chapterReady = false,
        )
        assertEquals("", on.headerLeft)
        assertFalse(on.headerVisible)
        assertEquals("红楼梦 3", off.headerLeft)
        assertTrue(off.headerVisible)
    }

    @Test
    fun `未就绪 纯进度槽 始终隐藏模式 可见性均假 槽文本仍不等价`() {
        val (on, off) = pair(
            headerBindings(left = "{阅读进度}"),
            headerMode = HeaderMode.HIDE,
            chapterReady = false,
        )
        // 模式禁止上屏：两档 headerVisible 都是 false；但槽文本口径仍不同。
        assertFalse(on.headerVisible)
        assertFalse(off.headerVisible)
        assertEquals("", on.headerLeft)
        assertEquals("25%", off.headerLeft)
    }

    @Test
    fun `未就绪 进度真值为空 渲染落空串 两档等价 边界`() {
        // 边界：差异只在 false 档渲染文本非空时出现；进度真值本身为空时两档都落空。
        val emptyValues = values(readProgress = "", page = "", totalPages = "", chapter = "", totalChapters = "")
        val (on, off) = pair(headerBindings(left = "{阅读进度}"), emptyValues, chapterReady = false)
        assertEquivalent("未就绪/进度真值空/SHOW", on, off)
        assertEquals("", on.headerLeft)
    }

    @Test
    fun `未就绪 旧类型编号回落进度编号 true 落空 false 原样上屏`() {
        val bindings = listOf(
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Right, 5, null),
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Left, 0, null),
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Middle, 0, null),
        )
        val (on, off) = pair(bindings, chapterReady = false)
        assertEquals("", on.headerRight)
        assertEquals("25%", off.headerRight)
    }

    @Test
    fun `未就绪 书名加阅读进度混排槽 true 整槽落空 false 书名与进度保留`() {
        val (on, off) = pair(headerBindings(middle = "{书名} {阅读进度}"), chapterReady = false)
        assertEquals("", on.headerMiddle)
        assertEquals("红楼梦 25%", off.headerMiddle)
    }

    @Test
    fun `未就绪 页眉开关不污染页脚 两档页脚口径一致`() {
        val bindings = headerBindings(left = "{阅读进度}", middle = "{时间}")
        val (on, off) = pair(bindings, chapterReady = false)
        // 页脚三槽全空：两档 footerLeft/Middle/Right 与 footerVisible 都应一致。
        assertEquals(on.footerLeft, off.footerLeft)
        assertEquals(on.footerMiddle, off.footerMiddle)
        assertEquals(on.footerRight, off.footerRight)
        assertEquals(on.footerVisible, off.footerVisible)
    }
}
