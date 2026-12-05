package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FootnoteFlow] 脚注区排布与跨页续排单测（纯 JVM）。
 *
 * 基线口径：一行注文占一格位；容量 / 条数上限 / 正文行数按用例逐项覆盖；格位与顺延链表
 * 现场复算，每条注释标注改坏哪条生产规则会让它红。本件只做脚注区格位与跨页续排：双行小注
 * 归 W152 [VerticalInterlinearNote]、缩进层级归 W143 [IndentHierarchy]、分栏平衡归 W129
 * [ColumnFlowBalance]、正文分页落点归既有分页器，测试不触碰其口径。
 */
class FootnoteFlowTest {

    /** 规格便捷构造：缺省与 [FootnoteConfig.Default] 同值，边界用例逐项覆盖。 */
    private fun config(
        capacity: Int = 5,
        maxNotes: Int = 20,
        bodyLines: Int = 100,
    ) = FootnoteConfig(
        capacityLinesPerPage = capacity,
        maxFootnoteCount = maxNotes,
        totalBodyLines = bodyLines,
    )

    /** 标记便捷构造：序号 / 锚页 / 锚行 / 注文按用例覆盖；注文行用换行符分隔。 */
    private fun mark(
        seq: Int,
        page: Int,
        line: Int,
        text: String,
    ) = FootnoteMark(seqNo = seq, pageIndex = page, bodyLineIndex = line, noteText = text)

    /** 取 Laid 态格位序列；非 Laid 态断言会在类型检查处先红。 */
    private fun laidOf(result: FootnoteFlowResult): FootnoteFlowResult.Laid {
        assertTrue(result is FootnoteFlowResult.Laid)
        return result as FootnoteFlowResult.Laid
    }

    /** 取 Continued 态格位与顺延链表；非 Continued 态断言会在类型检查处先红。 */
    private fun continuedOf(result: FootnoteFlowResult): FootnoteFlowResult.Continued {
        assertTrue(result is FootnoteFlowResult.Continued)
        return result as FootnoteFlowResult.Continued
    }

    /** 取 Degraded 态格位；非 Degraded 态断言会在类型检查处先红。 */
    private fun degradedOf(result: FootnoteFlowResult): FootnoteFlowResult.Degraded {
        assertTrue(result is FootnoteFlowResult.Degraded)
        return result as FootnoteFlowResult.Degraded
    }

    /** 取任意有格位状态（Laid/Continued/Degraded）的 pages+carried；数据不足态回空对。 */
    private fun pagesCarriedOf(result: FootnoteFlowResult): Pair<List<FootnotePageLayout>, List<CarriedEntry>> =
        when (result) {
            is FootnoteFlowResult.Laid -> result.pages to result.carried
            is FootnoteFlowResult.Continued -> result.pages to result.carried
            is FootnoteFlowResult.Degraded -> result.pages to result.carried
            is FootnoteFlowResult.InsufficientData -> emptyList<FootnotePageLayout>() to emptyList()
        }

    @Test
    fun `单条注文整条装入锚页脚注区`() {
        // 红点：注文被误拆成多段，或格位行数 / 序号漂移，status / lines 断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(mark(1, page = 0, line = 3, text = "注文第一行\n注文第二行")),
            config = config(capacity = 5),
        )
        val laid = laidOf(result)
        assertEquals(1, laid.pages.size)
        val slot = laid.pages[0].slots.single()
        assertEquals(1, slot.seqNo)
        assertEquals(3, slot.anchorLineIndex)
        assertEquals(SlotStatus.Complete, slot.status)
        assertEquals(listOf("注文第一行", "注文第二行"), slot.lines)
        assertEquals(2, laid.pages[0].usedLines)
        assertTrue(laid.carried.isEmpty())
    }

    @Test
    fun `多条注文同页整条装入按标记原序`() {
        // 红点：同页多条被错序排列，或容量累加漏行，slots 顺序 / usedLines 断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 0, line = 2, text = "甲注一行"),
                mark(2, page = 0, line = 7, text = "乙注一行"),
            ),
            config = config(capacity = 5),
        )
        val laid = laidOf(result)
        val slots = laid.pages[0].slots
        assertEquals(listOf(1, 2), slots.map { it.seqNo })
        assertTrue(slots.all { it.status == SlotStatus.Complete })
        assertEquals(2, laid.pages[0].usedLines)
    }

    @Test
    fun `注文超容量按行拆分首段落本页余段续下页`() {
        // 红点：超容量注文被整条顺延或硬塞溢出，首段行数 / 续排段状态断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 0, line = 1, text = "一行\n二行\n三行"),
                mark(2, page = 1, line = 4, text = "次页短注"),
            ),
            config = config(capacity = 2),
        )
        val continued = continuedOf(result)
        assertEquals(2, continued.pages.size)
        val firstSlot = continued.pages[0].slots.single()
        assertEquals(SlotStatus.SplitFirst, firstSlot.status)
        assertEquals(listOf("一行", "二行"), firstSlot.lines)
        assertEquals(1, continued.pages[0].pendingCarriedCount)
        val secondSlots = continued.pages[1].slots
        assertEquals(SlotStatus.Continued, secondSlots[0].status)
        assertEquals(listOf("三行"), secondSlots[0].lines)
        assertEquals(SlotStatus.Complete, secondSlots[1].status)
    }

    @Test
    fun `拆分余段顺延到下一页脚注区首部排在锚定标记之前`() {
        // 红点：续排段被排到本页锚定标记之后，页内格位顺序断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 0, line = 1, text = "甲一\n甲二\n甲三"),
                mark(2, page = 1, line = 5, text = "乙注"),
            ),
            config = config(capacity = 2),
        )
        val continued = continuedOf(result)
        val nextPageSlots = continued.pages[1].slots
        assertEquals(1, nextPageSlots[0].seqNo)
        assertEquals(SlotStatus.Continued, nextPageSlots[0].status)
        assertEquals(2, nextPageSlots[1].seqNo)
        assertEquals(SlotStatus.Complete, nextPageSlots[1].status)
    }

    @Test
    fun `跨页续排保留同一序号不重排编号`() {
        // 红点：续排段被另编新号，或顺延链表序号与原注文脱钩，seqNo 断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(7, page = 0, line = 2, text = "七注一\n七注二\n七注三"),
                mark(8, page = 1, line = 6, text = "八注"),
            ),
            config = config(capacity = 2),
        )
        val continued = continuedOf(result)
        val continuedSlot = continued.pages[1].slots.first()
        assertEquals(7, continuedSlot.seqNo)
        assertEquals(7, continued.carried.single().seqNo)
        assertEquals(0, continued.carried.single().anchorPage)
        assertEquals(1, continued.carried.single().destinationPage)
    }

    @Test
    fun `最小片段不足整条顺延并登记到下一页`() {
        // 红点：容量为零时整条被硬塞半行，或顺延链表漏登，状态 / 顺延条目断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 0, line = 1, text = "甲注两行\n甲注二行"),
                mark(2, page = 0, line = 4, text = "乙注一行"),
                mark(3, page = 1, line = 9, text = "丙注"),
            ),
            config = config(capacity = 2),
        )
        val degraded = degradedOf(result)
        assertEquals(2, degraded.pages.size)
        // 本页：甲注整条占满，乙注连一行都放不下，整条顺延。
        assertEquals(SlotStatus.Complete, degraded.pages[0].slots[0].status)
        assertEquals(1, degraded.pages[0].pendingCarriedCount)
        // 次页首部先落顺延的乙注，再落锚定的丙注。
        val nextSlots = degraded.pages[1].slots
        assertEquals(2, nextSlots[0].seqNo)
        assertEquals(SlotStatus.Continued, nextSlots[0].status)
        assertEquals(3, nextSlots[1].seqNo)
        val deferred = degraded.carried.filter { it.kind == DeferralKind.WholeDeferred }
        assertEquals(1, deferred.size)
        assertEquals(2, deferred.single().seqNo)
        assertEquals(1, deferred.single().destinationPage)
    }

    @Test
    fun `多页多注按锚页归组逐页落位`() {
        // 红点：跨页标记被错归到同一页，或页序颠倒，pages 页序 / 归属断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 0, line = 1, text = "首页注"),
                mark(2, page = 1, line = 3, text = "中页注"),
                mark(3, page = 2, line = 6, text = "末页注"),
            ),
            config = config(capacity = 5),
        )
        val laid = laidOf(result)
        assertEquals(listOf(0, 1, 2), laid.pages.map { it.pageIndex })
        assertEquals(listOf(1), laid.pages[0].slots.map { it.seqNo })
        assertEquals(listOf(2), laid.pages[1].slots.map { it.seqNo })
        assertEquals(listOf(3), laid.pages[2].slots.map { it.seqNo })
    }

    @Test
    fun `容量为零拒绝落数据不足`() {
        // 红点：容量 ≤0 被当空容量放行，结果类型 / 原因断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(mark(1, page = 0, line = 1, text = "注文")),
            config = config(capacity = 0),
        )
        assertTrue(result is FootnoteFlowResult.InsufficientData)
        assertTrue((result as FootnoteFlowResult.InsufficientData).reason.contains("容量"))
    }

    @Test
    fun `标记序号重复拒绝落数据不足`() {
        // 红点：同号两条被放行成两条格位，结果类型 / 原因断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(5, page = 0, line = 1, text = "甲注"),
                mark(5, page = 0, line = 2, text = "乙注"),
            ),
            config = config(),
        )
        assertTrue(result is FootnoteFlowResult.InsufficientData)
        assertTrue((result as FootnoteFlowResult.InsufficientData).reason.contains("重复"))
    }

    @Test
    fun `锚行越界拒绝落数据不足`() {
        // 红点：负行号 / 超正文末行被放行，回链落点不存在；两次调用结果类型断言会红。
        val beyond = FootnoteFlow.layout(
            marks = listOf(mark(1, page = 0, line = 100, text = "注文")),
            config = config(bodyLines = 100),
        )
        assertTrue(beyond is FootnoteFlowResult.InsufficientData)
        assertTrue((beyond as FootnoteFlowResult.InsufficientData).reason.contains("越界"))
        val negative = FootnoteFlow.layout(
            marks = listOf(mark(1, page = 0, line = -1, text = "注文")),
            config = config(bodyLines = 100),
        )
        assertTrue(negative is FootnoteFlowResult.InsufficientData)
        assertTrue((negative as FootnoteFlowResult.InsufficientData).reason.contains("越界"))
    }

    @Test
    fun `页码倒序拒绝落数据不足`() {
        // 红点：页序回退被放行，脚注区装配顺序错乱；结果类型 / 原因断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 1, line = 1, text = "次页注"),
                mark(2, page = 0, line = 2, text = "首页注"),
            ),
            config = config(),
        )
        assertTrue(result is FootnoteFlowResult.InsufficientData)
        assertTrue((result as FootnoteFlowResult.InsufficientData).reason.contains("倒序"))
    }

    @Test
    fun `注文空白拒绝落数据不足`() {
        // 红点：空串 / 全空白注文被放行成空格位，结果类型 / 原因断言会红。
        val blank = FootnoteFlow.layout(
            marks = listOf(mark(1, page = 0, line = 1, text = "   ")),
            config = config(),
        )
        assertTrue(blank is FootnoteFlowResult.InsufficientData)
        assertTrue((blank as FootnoteFlowResult.InsufficientData).reason.contains("空"))
        val empty = FootnoteFlow.layout(
            marks = listOf(mark(1, page = 0, line = 1, text = "")),
            config = config(),
        )
        assertTrue(empty is FootnoteFlowResult.InsufficientData)
    }

    @Test
    fun `注文条数超上限拒绝落数据不足`() {
        // 红点：超限注文被静默裁尾放行，结果类型 / 原因断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 0, line = 1, text = "甲"),
                mark(2, page = 0, line = 2, text = "乙"),
                mark(3, page = 0, line = 3, text = "丙"),
            ),
            config = config(maxNotes = 2),
        )
        assertTrue(result is FootnoteFlowResult.InsufficientData)
        assertTrue((result as FootnoteFlowResult.InsufficientData).reason.contains("上限"))
    }

    @Test
    fun `同输入两次调用逐页格位一致确定性`() {
        // 红点：归组 / 择优 tie-break 不稳定，两次结果格位归属不一致，逐页映射断言会红。
        val marks = listOf(
            mark(1, page = 0, line = 1, text = "甲一\n甲二"),
            mark(2, page = 0, line = 3, text = "乙注"),
            mark(3, page = 1, line = 5, text = "丙一\n丙二\n丙三"),
        )
        val first = FootnoteFlow.layout(marks, config = config(capacity = 2))
        val second = FootnoteFlow.layout(marks, config = config(capacity = 2))
        val (firstPages, firstCarried) = pagesCarriedOf(first)
        val (secondPages, secondCarried) = pagesCarriedOf(second)
        assertEquals(
            firstPages.map { it.slots.map { slot -> slot.seqNo to slot.lines } },
            secondPages.map { it.slots.map { slot -> slot.seqNo to slot.lines } },
        )
        assertEquals(
            firstCarried.map { it.seqNo to it.remainingLineCount },
            secondCarried.map { it.seqNo to it.remainingLineCount },
        )
    }

    @Test
    fun `末页顺延无下页登记未决尾段不静默丢弃`() {
        // 红点：末页排不下的余段被静默丢掉，或漏登未决尾段；状态 / 顺延去向断言会红。
        val result = FootnoteFlow.layout(
            marks = listOf(
                mark(1, page = 0, line = 1, text = "甲一\n甲二"),
                mark(2, page = 0, line = 4, text = "乙一\n乙二"),
            ),
            config = config(capacity = 1),
        )
        val degraded = degradedOf(result)
        assertEquals(1, degraded.pages.size)
        val unresolved = degraded.carried.filter { it.kind == DeferralKind.UnresolvedTail }
        assertEquals(2, unresolved.size)
        assertTrue(unresolved.all { it.destinationPage == null })
        assertTrue(degraded.reason.contains("未决"))
        // 已落位首段如实保留，序号与行不丢；末页无下页，后续段落去向记 null。
        assertEquals(1, degraded.pages[0].slots[0].seqNo)
        assertEquals(SlotStatus.SplitFirst, degraded.pages[0].slots[0].status)
        assertNull(degraded.pages[0].slots[0].nextPartPage)
    }
}
