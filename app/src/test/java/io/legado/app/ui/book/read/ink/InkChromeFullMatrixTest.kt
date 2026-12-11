package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉页脚组合矩阵 v2 · 回归测试（离线 JVM，不触 Android / ReadTipConfig / ReadBook / Compose）。
 *
 * 本件为 patch248-hf-w7 既有矩阵（[InkChromeSixMatrixTest] 24 组 + [InkChromeSixFooterGateTest] 20 条）
 * 之后的**第二份全量矩阵**，覆盖既有用例未钉死的交叉维度；不复制既有用例断言。
 *
 * 矩阵分组（共 42 组）：
 *  - A 页眉 3 模式 {0 随状态栏, 1 始终, 2 隐藏} × 状态栏 {可见, 不可见} × 就绪 {是, 否} = 12 组；
 *  - B 页脚 2 模式 {0 显示, 1 隐藏} × 就绪 {是, 否} × 门禁开关 {整行, 按槽} = 8 组；
 *  - C 三槽混合 {进度在左, 进度在右, 三槽全进度, 三槽全非进度} × 按槽掩码 = 8 组；
 *  - D 极端值 {全空绑定, 全空模板, 超长模板, 纯占位符, 未知旧编号, 空串自定义模板,
 *    越界旧编号, 重复绑定, 电量 -1 哨兵, 未知占位符} = 10 组；
 *  - I 不变量 {槽数恒 3, 门禁槽空串非 null, 隐藏模式行不可见, 就绪非空模板出非空} = 4 条。
 *
 * 口径实读自 `InkChromeSix.assemble` / `footerGateMask` / `footerSlotNeedsChapterReady`：
 *  - 页眉可见 = 三槽有字 ∧ `InkChrome.headerVisible(headerMode, statusBarVisible)`；
 *  - 页脚可见（整行门禁 `gateFooterProgress=true`）= 章就绪 ∧ 三槽有字 ∧ `InkChrome.footerVisible(footerMode)`；
 *  - 页脚可见（按槽门禁 `gateFooterProgress=false`）= 三槽有字 ∧ `InkChrome.footerVisible(footerMode)`，
 *    进度类槽各自落空；
 *  - 进度类占位符 = `{阅读进度}` / `{页码}` / `{总页数}` / `{章节序号}` / `{章节总数}`
 *    （`InkChromeSix.PROGRESS_PLACEHOLDERS`）；`{时间}` / `{电量}` / `{书名}` / `{章节}` /
 *    `{剩余时长}` 不受门禁。
 */
class InkChromeFullMatrixTest {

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

    /** 六槽绑定：页眉左 / 中 / 右，页脚左 / 中 / 右；模板 `null` 回落旧类型编号模板。 */
    private fun bindings(
        hLeft: String? = null,
        hMid: String? = null,
        hRight: String? = null,
        fLeft: String? = null,
        fMid: String? = null,
        fRight: String? = null,
    ) = InkChromeSix.bindingsOf(
        0, hLeft, 0, hMid, 0, hRight,
        0, fLeft, 0, fMid, 0, fRight,
    )

    private fun headerModeName(mode: Int): String = when (mode) {
        HeaderMode.FOLLOW_STATUS_BAR -> "0随状态栏"
        HeaderMode.SHOW -> "1始终"
        HeaderMode.HIDE -> "2隐藏"
        else -> mode.toString()
    }

    private fun footerModeName(mode: Int): String = when (mode) {
        FooterMode.SHOW -> "0显示"
        FooterMode.HIDE -> "1隐藏"
        else -> mode.toString()
    }

    // ------------------------------------------------------------------ A 页眉 12 组

    @Test
    fun `页眉模式0随状态栏1始终2隐藏 x 状态栏可见不可见 x 就绪是否 共12组 槽文本与行可见性`() {
        val cases = mutableListOf<HeaderCase>()
        for (mode in listOf(HeaderMode.FOLLOW_STATUS_BAR, HeaderMode.SHOW, HeaderMode.HIDE)) {
            for (bar in listOf(true, false)) {
                for (ready in listOf(true, false)) {
                    cases.add(HeaderCase(mode = mode, barVisible = bar, ready = ready))
                }
            }
        }
        assertEquals(12, cases.size)

        for (c in cases) {
            val slots = InkChromeSix.assemble(
                bindings = bindings(hLeft = "{书名}", hMid = "{阅读进度}", hRight = "{时间}"),
                values = values(),
                headerMode = c.mode,
                footerMode = FooterMode.SHOW,
                statusBarVisible = c.barVisible,
                chapterReady = c.ready,
            )
            val label = "页眉模式${headerModeName(c.mode)}_状态栏${if (c.barVisible) "可见" else "不可见"}_" +
                "就绪${if (c.ready) "是" else "否"}_槽左中右_期望书名在左进度在中时间在右"

            // 左槽 {书名} 非进度类：就绪 / 未就绪都照显。
            assertEquals(label, "红楼梦", slots.headerLeft)
            // 中槽 {阅读进度}：未就绪且页眉门禁开 → 落空串；就绪 → 出真值。
            assertEquals(label, if (c.ready) "25%" else "", slots.headerMiddle)
            // 右槽 {时间} 非进度类：未就绪照常上屏。
            assertEquals(label, "08:30", slots.headerRight)

            // 页脚全空绑定：三槽空、行不可见。
            assertEquals(label, "", slots.footerLeft)
            assertEquals(label, "", slots.footerMiddle)
            assertEquals(label, "", slots.footerRight)
            assertFalse(label, slots.footerVisible)

            val expectHeaderVisible = when (c.mode) {
                HeaderMode.HIDE -> false
                HeaderMode.SHOW -> true
                else -> !c.barVisible
            }
            assertEquals(label, expectHeaderVisible, slots.headerVisible)
        }
    }

    private data class HeaderCase(
        val mode: Int,
        val barVisible: Boolean,
        val ready: Boolean,
    )

    // ------------------------------------------------------------------ B 页脚 8 组

    @Test
    fun `页脚模式0显示1隐藏 x 就绪是否 x 门禁整行按槽 共8组 双口径可见性与槽文本`() {
        val cases = mutableListOf<FooterCase>()
        for (mode in listOf(FooterMode.SHOW, FooterMode.HIDE)) {
            for (ready in listOf(true, false)) {
                for (gate in listOf(true, false)) {
                    cases.add(FooterCase(mode = mode, ready = ready, gateRow = gate))
                }
            }
        }
        assertEquals(8, cases.size)

        for (c in cases) {
            val slots = InkChromeSix.assemble(
                bindings = bindings(fLeft = "{时间}", fMid = "{阅读进度}", fRight = "{书名}"),
                values = values(readProgress = if (c.ready) "25%" else "0%"),
                headerMode = HeaderMode.HIDE,
                footerMode = c.mode,
                statusBarVisible = false,
                chapterReady = c.ready,
                gateFooterProgress = c.gateRow,
            )
            val label = "页脚模式${footerModeName(c.mode)}_就绪${if (c.ready) "是" else "否"}_" +
                "门禁${if (c.gateRow) "整行" else "按槽"}_槽左中右"

            val modeAllows = c.mode != FooterMode.HIDE
            val expectVisible = if (c.gateRow) c.ready && modeAllows else modeAllows
            assertEquals(label, expectVisible, slots.footerVisible)

            when {
                // 就绪：三槽都渲染真值，门禁开关不影响出字。
                c.ready -> {
                    assertEquals(label, "08:30", slots.footerLeft)
                    assertEquals(label, "25%", slots.footerMiddle)
                    assertEquals(label, "红楼梦", slots.footerRight)
                }
                // 未就绪 + 整行门禁：槽文本保留真值，只收行可见性。
                c.gateRow -> {
                    assertEquals(label, "08:30", slots.footerLeft)
                    assertEquals(label, "0%", slots.footerMiddle)
                    assertEquals(label, "红楼梦", slots.footerRight)
                }
                // 未就绪 + 按槽门禁：进度槽落空，时间 / 书名照显。
                else -> {
                    assertEquals(label, "08:30", slots.footerLeft)
                    assertEquals(label, "", slots.footerMiddle)
                    assertEquals(label, "红楼梦", slots.footerRight)
                }
            }

            // 页眉全空：三槽空、行不可见。
            assertEquals(label, "", slots.headerLeft)
            assertEquals(label, "", slots.headerMiddle)
            assertEquals(label, "", slots.headerRight)
            assertFalse(label, slots.headerVisible)
        }
    }

    private data class FooterCase(
        val mode: Int,
        val ready: Boolean,
        val gateRow: Boolean,
    )

    // ------------------------------------------------------------------ C 三槽混合 8 组

    @Test
    fun `三槽混合进度在左在右全进度全非进度 x 按槽掩码 共8组 掩码与未就绪槽口径`() {
        val layouts = listOf(
            FooterLayout(
                name = "进度在左",
                fLeft = "{阅读进度}", fMid = "{时间}", fRight = "{书名}",
                mask = listOf(true, false, false),
            ),
            FooterLayout(
                name = "进度在右",
                fLeft = "{书名}", fMid = "{时间}", fRight = "{阅读进度}",
                mask = listOf(false, false, true),
            ),
            FooterLayout(
                name = "三槽全进度",
                fLeft = "{页码}/{总页数}", fMid = "{阅读进度}", fRight = "{章节序号}/{章节总数}",
                mask = listOf(true, true, true),
            ),
            FooterLayout(
                name = "三槽全非进度",
                fLeft = "{书名}", fMid = "{时间}", fRight = "{电量}",
                mask = listOf(false, false, false),
            ),
        )
        val cases = mutableListOf<Pair<FooterLayout, Boolean>>()
        for (layout in layouts) {
            for (gate in listOf(true, false)) {
                cases.add(layout to gate)
            }
        }
        assertEquals(8, cases.size)

        for ((layout, gate) in cases) {
            val slotBindings = bindings(fLeft = layout.fLeft, fMid = layout.fMid, fRight = layout.fRight)
            // 按槽掩码：行门禁开（rowGate=true）时逐槽推导，进度槽置真。
            assertEquals(layout.name, layout.mask, InkChromeSix.footerGateMask(slotBindings, rowGate = true))

            val slots = InkChromeSix.assemble(
                bindings = slotBindings,
                values = values(page = "0", totalPages = "0", readProgress = "0%", chapter = "0", totalChapters = "0"),
                footerMode = FooterMode.SHOW,
                chapterReady = false,
                gateFooterProgress = gate,
            )
            val label = "${layout.name}_门禁${if (gate) "整行" else "按槽"}_未就绪"

            if (gate) {
                // 整行门禁：未就绪整行不可见（槽文本保留真值，不在此组断言收空）。
                assertFalse(label, slots.footerVisible)
            } else {
                // 按槽门禁：进度槽落空；非进度槽照显；全进度布局三槽皆空 → 行不可见。
                val expectVisible = layout.name != "三槽全进度"
                assertEquals(label, expectVisible, slots.footerVisible)
                when (layout.name) {
                    "进度在左" -> {
                        assertEquals(label, "", slots.footerLeft)
                        assertEquals(label, "08:30", slots.footerMiddle)
                        assertEquals(label, "红楼梦", slots.footerRight)
                    }
                    "进度在右" -> {
                        assertEquals(label, "红楼梦", slots.footerLeft)
                        assertEquals(label, "08:30", slots.footerMiddle)
                        assertEquals(label, "", slots.footerRight)
                    }
                    "三槽全进度" -> {
                        assertEquals(label, "", slots.footerLeft)
                        assertEquals(label, "", slots.footerMiddle)
                        assertEquals(label, "", slots.footerRight)
                    }
                    else -> {
                        assertEquals(label, "红楼梦", slots.footerLeft)
                        assertEquals(label, "08:30", slots.footerMiddle)
                        assertEquals(label, "100%", slots.footerRight)
                    }
                }
            }
        }
    }

    private data class FooterLayout(
        val name: String,
        val fLeft: String,
        val fMid: String,
        val fRight: String,
        val mask: List<Boolean>,
    )

    // ------------------------------------------------------------------ D 极端值 10 组

    @Test
    fun `极端值_全空绑定_六槽全空两行均不可见`() {
        val slotBindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, null,
            0, null, 0, null, 0, null,
        )
        val slots = InkChromeSix.assemble(slotBindings, values(), chapterReady = false)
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
    fun `极端值_全空模板空串_六槽落空两行均不可见`() {
        val slotBindings = InkChromeSix.bindingsOf(
            0, "", 0, "", 0, "",
            0, "", 0, "", 0, "",
        )
        val slots = InkChromeSix.assemble(slotBindings, values(), chapterReady = true)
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
    fun `极端值_超长模板_全串等值 前缀正文书名后缀逐字钉死`() {
        val template = "前缀" + "文".repeat(190) + "{书名}后缀"
        val expected = "前缀" + "文".repeat(190) + "红楼梦" + "后缀"
        assertEquals(198, template.length)
        val slots = InkChromeSix.assemble(bindings(hLeft = template), values())
        assertEquals(expected.length, slots.headerLeft.length)
        assertEquals(expected, slots.headerLeft)
    }

    @Test
    fun `极端值_纯占位符模板_就绪出进度未就绪按槽落空`() {
        val slotBindings = bindings(fMid = "{阅读进度}")
        val ready = InkChromeSix.assemble(
            slotBindings, values(), chapterReady = true, gateFooterProgress = false,
        )
        assertEquals("25%", ready.footerMiddle)
        val notReady = InkChromeSix.assemble(
            slotBindings, values(readProgress = "0%"), chapterReady = false, gateFooterProgress = false,
        )
        assertEquals("", notReady.footerMiddle)
    }

    @Test
    fun `极端值_未知旧类型编号999_回落空串不需门禁不崩`() {
        val binding = ChromeBinding(ChromeRegion.Footer, ChromeSlot.Middle, 999, null)
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(binding))
        val slots = InkChromeSix.assemble(listOf(binding), values())
        assertEquals("", slots.footerMiddle)
    }

    @Test
    fun `极端值_自定义模板空串_覆盖旧类型编号槽落空`() {
        // legacyType=7 回落 {书名}；自定义模板 "" 非 null 优先采用 → 空串模板落空槽。
        val binding = ChromeBinding(ChromeRegion.Header, ChromeSlot.Left, 7, "")
        val slots = InkChromeSix.assemble(listOf(binding), values())
        assertEquals("", slots.headerLeft)
        assertFalse(slots.headerVisible)
    }

    @Test
    fun `极端值_旧类型编号越界负一_回落空串不需门禁不崩`() {
        val binding = ChromeBinding(ChromeRegion.Footer, ChromeSlot.Left, -1, null)
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(binding))
        val slots = InkChromeSix.assemble(listOf(binding), values())
        assertEquals("", slots.footerLeft)
    }

    @Test
    fun `极端值_同一槽重复绑定_后写覆盖先写`() {
        val slotBindings = listOf(
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Left, 0, "{时间}"),
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Left, 0, "{书名}"),
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Middle, 0, null),
            ChromeBinding(ChromeRegion.Header, ChromeSlot.Right, 0, null),
            ChromeBinding(ChromeRegion.Footer, ChromeSlot.Left, 0, null),
            ChromeBinding(ChromeRegion.Footer, ChromeSlot.Middle, 0, null),
            ChromeBinding(ChromeRegion.Footer, ChromeSlot.Right, 0, null),
        )
        val slots = InkChromeSix.assemble(slotBindings, values())
        assertEquals("红楼梦", slots.headerLeft)
    }

    @Test
    fun `极端值_电量负一不可用哨兵_电量槽落空不出假百分百`() {
        val slots = InkChromeSix.assemble(
            bindings(hLeft = "{电量}", hMid = "{电量图标}", hRight = "{电量图标数值}"),
            values(battery = -1),
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
    }

    @Test
    fun `极端值_未知占位符_原样保留不吞字不改写`() {
        val slots = InkChromeSix.assemble(bindings(hLeft = "{未知占位}"), values())
        assertEquals("{未知占位}", slots.headerLeft)
    }

    // ------------------------------------------------------------------ I 不变量 4 条

    @Test
    fun `不变量_任意组合输出槽数恒为三_六槽文本均可按区域槽位取到`() {
        assertEquals(3, InkChromeSix.slots.size)
        val combos = listOf(
            bindings(hLeft = "{书名}", fMid = "{阅读进度}"),
            bindings(fLeft = "{时间}"),
            InkChromeSix.bindingsOf(0, null, 0, null, 0, null, 0, null, 0, null, 0, null),
        )
        for (slotBindings in combos) {
            for (mode in listOf(HeaderMode.FOLLOW_STATUS_BAR, HeaderMode.SHOW, HeaderMode.HIDE)) {
                for (ready in listOf(true, false)) {
                    val slots = InkChromeSix.assemble(
                        slotBindings, values(), headerMode = mode, chapterReady = ready,
                    )
                    assertEquals(slots.headerLeft, slots.text(ChromeRegion.Header, ChromeSlot.Left))
                    assertEquals(slots.headerMiddle, slots.text(ChromeRegion.Header, ChromeSlot.Middle))
                    assertEquals(slots.headerRight, slots.text(ChromeRegion.Header, ChromeSlot.Right))
                    assertEquals(slots.footerLeft, slots.text(ChromeRegion.Footer, ChromeSlot.Left))
                    assertEquals(slots.footerMiddle, slots.text(ChromeRegion.Footer, ChromeSlot.Middle))
                    assertEquals(slots.footerRight, slots.text(ChromeRegion.Footer, ChromeSlot.Right))
                }
            }
        }
    }

    @Test
    fun `不变量_未就绪需门禁槽必为空串且不是null`() {
        val header = InkChromeSix.assemble(
            bindings(hMid = "{阅读进度}"), values(readProgress = "0%"), chapterReady = false,
        )
        assertNotNull(header.headerMiddle)
        assertEquals("", header.headerMiddle)

        val footer = InkChromeSix.assemble(
            bindings(fMid = "{阅读进度}"), values(readProgress = "0%"),
            chapterReady = false, gateFooterProgress = false,
        )
        assertNotNull(footer.footerMiddle)
        assertEquals("", footer.footerMiddle)
    }

    @Test
    fun `不变量_隐藏模式页眉页脚行均不可见`() {
        val slotBindings = bindings(hLeft = "{书名}", fLeft = "{时间}")
        for (bar in listOf(true, false)) {
            for (ready in listOf(true, false)) {
                val header = InkChromeSix.assemble(
                    slotBindings, values(),
                    headerMode = HeaderMode.HIDE, statusBarVisible = bar, chapterReady = ready,
                )
                assertFalse(header.headerVisible)
                val footer = InkChromeSix.assemble(
                    slotBindings, values(),
                    footerMode = FooterMode.HIDE, chapterReady = ready,
                )
                assertFalse(footer.footerVisible)
            }
        }
    }

    @Test
    fun `不变量_已就绪非空模板必出非空串_模板本身为空串除外`() {
        val templates = listOf(
            "{书名}", "{章节}", "{时间}", "{电量}",
            "{阅读进度}", "{页码}/{总页数}", "{章节序号}/{章节总数}",
        )
        for (template in templates) {
            val slots = InkChromeSix.assemble(bindings(hLeft = template), values(), chapterReady = true)
            assertTrue(template, slots.headerLeft.isNotEmpty())
        }
        // 除外口径：模板本身为空串 → 落空串（不产出空白占位）。
        val empty = InkChromeSix.assemble(bindings(hLeft = ""), values(), chapterReady = true)
        assertEquals("", empty.headerLeft)
    }
}
