package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `InkChromeValues` 纯委托分支直接单测（离线 JVM，不触 Android / Compose / ReadBook /
 * ReadTipConfig / ReadBookConfig）。
 *
 * 背景：`InkChromeValues.of / chapterReady / bindings / slots` 是装配适配层，自身不持
 * 第二份真值；章 / 页 / 进度现读 `ReadBook`，槽位类型 / 模板现读 `ReadTipConfig`，
 * 状态栏可见性由快照 `ChromeConfigSnapshot.statusBarVisible` 注入（未传入时兜底现读
 * `ReadBookConfig.hideStatusBar`）。这三处静态源在纯 JVM 单测环境不可加载，
 * 因此本件不直连 `ReadBook` / `ReadTipConfig` / `ReadBookConfig`，而是逐条钉住
 * `InkChromeValues` 委托下去的纯协作者分支：
 *  - 章就绪口径 → [InkPageProgressCore.pageNumber1]（Values.chapterReady 第 118-120 行）；
 *  - 真值装配 → [ReaderInfoValues] + [ReaderInfoTemplate.parse]（Values.of 第 48-63 行）；
 *  - 六槽上屏快照 → [InkChromeSix.assemble]（Values.slots 第 102-109 行）；
 *  - 六槽绑定构造 → [InkChromeSix.bindingsOf] + [InkChrome.templateFor]（Values.bindings 第 67-80 行）。
 *
 * 每条用例钉一个可被改坏的纯分支：电量哨兵落空、边界电量、剩余时长空 / 有值、页眉三模式
 * × 状态栏可见性、页脚两模式、整行门禁、自定义模板与旧类型编号优先级、绑定顺序落位、
 * 快照逐字段相等、全空空态行可见性。
 */
class InkChromeValuesDirectTest {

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

    /** 满配：页眉 时间 | 空 | 电量；页脚 章节 | 空 | 页码/总页数 + 进度。 */
    private fun fullBindings() = InkChromeSix.bindingsOf(
        headerLeft = 0, headerLeftTemplate = "{时间}",
        headerMiddle = 0, headerMiddleTemplate = null,
        headerRight = 0, headerRightTemplate = "{电量}",
        footerLeft = 0, footerLeftTemplate = "{章节}",
        footerMiddle = 0, footerMiddleTemplate = null,
        footerRight = 0, footerRightTemplate = "{页码}/{总页数} {阅读进度}",
    )

    /** 全空配置：六槽类型编号 0、模板 null，全部落空串。 */
    private fun emptyBindings() = InkChromeSix.bindingsOf(
        0, null, 0, null, 0, null,
        0, null, 0, null, 0, null,
    )

    // ---- A. chapterReady 分支：委托 InkPageProgressCore.pageNumber1 ----

    @Test
    fun `总页为 0 时 1 基页码回 0 章未就绪`() {
        // pageNumber1：totalPages <= 0 → 0；Values.chapterReady 据此判 totalPages <= 0 落空态。
        assertEquals(0, InkPageProgressCore.pageNumber1(currentIndex0 = 0, totalPages = 0))
        assertEquals(0, InkPageProgressCore.pageNumber1(currentIndex0 = 5, totalPages = 0))
    }

    @Test
    fun `页码 0 与总页 12 1 基编号顺移到 1`() {
        assertEquals(1, InkPageProgressCore.pageNumber1(currentIndex0 = 0, totalPages = 12))
    }

    @Test
    fun `页码大于等于 1 1 基编号顺移`() {
        // current0=4（第 5 页），总页 12 → 1 基编号 5。
        assertEquals(5, InkPageProgressCore.pageNumber1(currentIndex0 = 4, totalPages = 12))
    }

    @Test
    fun `负页码 夹到首页 1`() {
        // current0=-3 越界到负侧，coerceIn(1, totalPages) 夹到首页 1，不出负页码。
        assertEquals(1, InkPageProgressCore.pageNumber1(currentIndex0 = -3, totalPages = 12))
    }

    @Test
    fun `页码越界超出末页 夹到末页总页数`() {
        // current0=99 远超总页 12，夹到末页 12，不越界出页。
        assertEquals(12, InkPageProgressCore.pageNumber1(currentIndex0 = 99, totalPages = 12))
    }

    @Test
    fun `单页章 页码 0 仍落 1`() {
        assertEquals(1, InkPageProgressCore.pageNumber1(currentIndex0 = 0, totalPages = 1))
    }

    // ---- B. of 真值装配：ReaderInfoValues + 占位符真替换 ----

    @Test
    fun `电量哨兵 -1 时 电量占位符落空串 不上屏假 100%`() {
        // rawBattery < 0：{电量} 落空串；不回落假 100%、不上屏 -1。
        assertEquals("", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = -1)))
    }

    @Test
    fun `电量 0 渲染为 0%`() {
        assertEquals("0%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 0)))
    }

    @Test
    fun `电量 1 渲染为 1%`() {
        assertEquals("1%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 1)))
    }

    @Test
    fun `电量 100 渲染为 100%`() {
        assertEquals("100%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 100)))
    }

    @Test
    fun `电量超出 100 夹取到 100%`() {
        assertEquals("100%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 120)))
    }

    @Test
    fun `剩余时长空串 占位符落空不留残字`() {
        assertEquals("", InkChromeSix.renderTemplate(ReaderInfoTemplate.REMAIN, values(remain = "")))
    }

    @Test
    fun `剩余时长正常值 原样透传上屏`() {
        assertEquals(
            "剩 3 分钟",
            InkChromeSix.renderTemplate(ReaderInfoTemplate.REMAIN, values(remain = "剩 3 分钟")),
        )
    }

    @Test
    fun `时间占位符 取真值 HH:mm 透传`() {
        assertEquals("08:30", InkChromeSix.renderTemplate(ReaderInfoTemplate.TIME, values(time = "08:30")))
    }

    @Test
    fun `默认参数快照逐字段与全字段字面量等值`() {
        // 与全字段字面量构造直接比较：工厂若忽略任一命名实参，等值即失败；
        // 不再用两次同参互比（那只能证明 data class equals 成立）。
        assertEquals(
            ReaderInfoValues(
                bookName = "红楼梦",
                chapterTitle = "第一章 风起",
                time = "08:30",
                battery = 100,
                page = "3",
                totalPages = "12",
                readProgress = "25%",
                chapter = "1",
                totalChapters = "120",
                remain = "剩 3 分钟",
            ),
            values(),
        )
    }

    @Test
    fun `电量不同的两份快照 不相等`() {
        val first = values(battery = 87)
        val second = values(battery = 72)
        assertNotEquals(first, second)
    }

    // ---- C. slots 装配：委托 InkChromeSix.assemble 模式 / 门禁 / 绑定 ----

    @Test
    fun `页眉始终显示模式 有字 行可见`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertTrue(slots.headerVisible)
        assertTrue(slots.footerVisible)
    }

    @Test
    fun `页眉始终隐藏模式 行不可见 槽文本仍渲染`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(),
            headerMode = HeaderMode.HIDE, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertFalse(slots.headerVisible)
        // 隐藏模式只收行可见性，不清槽文本（与既有口径一致）。
        assertEquals("08:30", slots.headerLeft)
        assertEquals("100%", slots.headerRight)
    }

    @Test
    fun `页眉随状态栏 状态栏可见 隐藏页眉`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR,
            statusBarVisible = true, chapterReady = true,
        )
        assertFalse(slots.headerVisible)
    }

    @Test
    fun `页眉随状态栏 状态栏隐藏 显示页眉`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR,
            statusBarVisible = false, chapterReady = true,
        )
        assertTrue(slots.headerVisible)
    }

    @Test
    fun `页脚显示模式 章就绪有字 行可见`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertTrue(slots.footerVisible)
        assertEquals("第一章 风起", slots.footerLeft)
        assertEquals("3/12 25%", slots.footerRight)
    }

    @Test
    fun `页脚隐藏模式 章就绪 行不可见`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.HIDE,
            statusBarVisible = false, chapterReady = true,
        )
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `页脚章未就绪 默认整行门禁 行不可见 槽文本保留真值`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(readProgress = "0%", page = "0", totalPages = "0"),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = false,
        )
        // 默认 gateFooterProgress=true：整行门禁，未就绪整行不可见；true 分支不做按槽收空。
        assertFalse(slots.footerVisible)
        assertEquals("第一章 风起", slots.footerLeft)
        assertEquals("0/0 0%", slots.footerRight)
    }

    @Test
    fun `六槽绑定顺序 页眉左中右 页脚左中右 字段落位`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 2, headerLeftTemplate = "{时间}",
            headerMiddle = 1, headerMiddleTemplate = null,
            headerRight = 10, headerRightTemplate = null,
            footerLeft = 4, footerLeftTemplate = null,
            footerMiddle = 5, footerMiddleTemplate = null,
            footerRight = 6, footerRightTemplate = "{页码}/{总页数}  {阅读进度}",
        )
        assertEquals(
            listOf(
                ChromeRegion.Header to ChromeSlot.Left,
                ChromeRegion.Header to ChromeSlot.Middle,
                ChromeRegion.Header to ChromeSlot.Right,
                ChromeRegion.Footer to ChromeSlot.Left,
                ChromeRegion.Footer to ChromeSlot.Middle,
                ChromeRegion.Footer to ChromeSlot.Right,
            ),
            bindings.map { it.region to it.slot },
        )
        assertEquals(2, bindings[0].legacyType)
        assertEquals("{时间}", bindings[0].customTemplate)
        assertEquals(1, bindings[1].legacyType)
        assertNull(bindings[1].customTemplate)
        assertEquals(6, bindings[5].legacyType)
    }

    @Test
    fun `自定义模板优先于旧类型编号`() {
        // legacyType=2（time 保留件模板），但给了非 null 自定义模板 → 自定义模板原样采用。
        val binding = ChromeBinding(ChromeRegion.Header, ChromeSlot.Left, 2, "{书名} · {章节}")
        assertEquals("{书名} · {章节}", InkChrome.templateFor(binding))
        val slots = InkChromeSix.assemble(listOf(binding), values(), chapterReady = true)
        assertEquals("红楼梦 · 第一章 风起", slots.headerLeft)
    }

    @Test
    fun `自定义模板缺省 null 回落旧类型编号保留件模板`() {
        // legacyType=7（bookName），模板 null → 回落 fromLegacy(7) = {书名}。
        val binding = ChromeBinding(ChromeRegion.Header, ChromeSlot.Right, 7, null)
        assertEquals(ReaderInfoTemplate.BOOK_NAME, InkChrome.templateFor(binding))
        val slots = InkChromeSix.assemble(listOf(binding), values(), chapterReady = true)
        assertEquals("红楼梦", slots.headerRight)
    }

    @Test
    fun `全空绑定 章未就绪 三槽全空 两行不可见`() {
        val slots = InkChromeSix.assemble(
            emptyBindings(), values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = false,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
        assertFalse(slots.headerVisible)
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `旧四段回落映射 空标签段落各槽落空串`() {
        // 无六槽配置回落：空标签逐槽透传为空串。六槽非空映射口径由 InkChromeSixTest.kt:186 承担
        // （S7 合并自本件旧六槽等值用例）；就绪 / 未就绪可见性分支亦在 SixTest，本件不重复断言。
        val slots = ChromeSlotTexts.fromSegments(
            InkChromeSegments(
                bookName = "",
                chapterName = "",
                pageLabel = "",
                progressLabel = "",
                remainLabel = "",
                chapterReady = true,
            ),
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }
}
