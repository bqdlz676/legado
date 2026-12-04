package io.legado.app.core.text.layout.pagecheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 成品页体检内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：脏页盒跳过打分、版心超大标 oversize、脏行盒跳过、负 inset 钳 0 标 clamped、
 * 行底/行右越界按量检出、页首段尾 widow / 页尾段首 orphan、跨页同段劈段回贴段号、重复序号与缺号、
 * 空页标记、统计与输入一致。每条用例标注改坏哪条生产规则会让它红。
 */
class PageCheckTest {

    /** 夹具纸面 300×400、版心 260×360；行高默认 20。 */
    private fun box(
        pageW: Float = 300f,
        pageH: Float = 400f,
        contentW: Float = 260f,
        contentH: Float = 360f,
    ) = PageBox(pageW, pageH, contentW, contentH)

    private fun line(
        index: Int,
        y: Float = 0f,
        height: Float = 20f,
        left: Float = 20f,
        right: Float = 120f,
    ) = LineBox(index, y, height, left, right)

    @Test
    fun `页面盒任一项小于等于零判 invalid 跳过`() {
        // 改坏：只查宽不查高，或 ≤0 仍参与打分 → 本用例红。
        assertTrue(box(pageW = 0f).invalid)
        assertTrue(box(pageH = -1f).invalid)
        assertTrue(box(contentW = 0f).invalid)
        assertTrue(box(contentH = -4f).invalid)
        assertFalse(box().invalid)

        // 脏页整页跳过：不数行、不出重复/孤行标记。
        val result = PageCheck.run(
            listOf(PageInput(box(pageW = 0f), listOf(line(0), line(1)), emptyList())),
        )
        assertEquals(1, result.stats.pageCount)
        assertEquals(0, result.stats.lineCount)
        assertEquals(1, result.stats.invalidCount)
        assertTrue(result.dups.isEmpty())
        assertTrue(result.widows.isEmpty())
    }

    @Test
    fun `版心大于纸标 invalid oversize`() {
        // 改坏：版心超纸仍判正常，或只判宽不判高 → 本用例红。
        val wide = box(contentW = 320f)
        val tall = box(contentH = 420f)
        assertTrue(wide.invalid && wide.oversize)
        assertTrue(tall.invalid && tall.oversize)
        assertFalse(box().oversize)

        val result = PageCheck.run(listOf(PageInput(box(contentW = 320f), emptyList())))
        assertEquals(1, result.stats.invalidCount)
        assertEquals(1, result.stats.oversizeCount)
    }

    @Test
    fun `行盒 y 小于零或行高小于等于零判 invalid 跳过该行`() {
        // 改坏：脏行仍参与越界统计，或行高 0 被当成正常行 → 本用例红。
        val topNegative = line(0, y = -1f)
        val zeroHeight = line(1, height = 0f)
        val negativeHeight = line(2, height = -5f)
        assertTrue(topNegative.invalid)
        assertTrue(zeroHeight.invalid)
        assertTrue(negativeHeight.invalid)
        assertFalse(line(3).invalid)

        val result = PageCheck.run(
            listOf(PageInput(box(), listOf(topNegative, zeroHeight, negativeHeight))),
        )
        assertEquals(3, result.stats.lineCount)
        assertEquals(3, result.stats.invalidCount)
        assertEquals(0, result.stats.overbottomCount)
        assertEquals(0, result.stats.oversideCount)
        assertEquals(0, result.stats.clampedCount)
    }

    @Test
    fun `负 inset 钳零标 clamped`() {
        // 改坏：负坐标直接参与右沿比较，或不标 clamped → 本用例红。
        val dirty = line(0, left = -4f, right = -2f)
        assertTrue(dirty.clamped)
        assertEquals(0f, dirty.left, 1e-6f)
        assertEquals(0f, dirty.right, 1e-6f)

        val result = PageCheck.run(listOf(PageInput(box(), listOf(dirty))))
        assertEquals(1, result.stats.clampedCount)
        assertEquals(0, result.stats.oversideCount)
    }

    @Test
    fun `行底超 contentH 标 overbottom`() {
        // 改坏：越界取行顶而非行底，或等于 contentH 也判越界 → 本用例红。
        val over = line(0, y = 350f, height = 20f) // 行底 370，版心高 360，越 10
        assertTrue(over.overbottom(360f))
        assertEquals(10f, over.bottomOverflow(360f), 1e-6f)
        assertFalse(line(1, y = 340f, height = 20f).overbottom(360f)) // 行底 360 贴界不判

        val result = PageCheck.run(listOf(PageInput(box(), listOf(over))))
        assertEquals(1, result.stats.overbottomCount)
        assertEquals(10f, result.stats.maxBottomOverflow, 1e-6f)
    }

    @Test
    fun `行右沿超 contentW 标 overside`() {
        // 改坏：右沿按左沿比，或等于 contentW 也判越界 → 本用例红。
        val over = line(0, right = 270f) // 版心宽 260，越 10
        assertTrue(over.overside(260f))
        assertEquals(10f, over.rightOverflow(260f), 1e-6f)
        assertFalse(line(1, right = 260f).overside(260f)) // 贴界不判

        val result = PageCheck.run(listOf(PageInput(box(), listOf(over))))
        assertEquals(1, result.stats.oversideCount)
        assertEquals(10f, result.stats.maxRightOverflow, 1e-6f)
    }

    @Test
    fun `页首孤立段尾标 widowLine 页尾孤立段首标 orphanLine`() {
        // 改坏：单字段落也判孤行，或 widow/orphan 口径对调 → 本用例红。
        val pages = listOf(
            listOf(ParaLine(0, 0, isStart = true, isEnd = false)),  // 页尾段首 → orphan
            listOf(ParaLine(0, 1, isStart = false, isEnd = true)),   // 页首段尾 → widow
            listOf(ParaLine(0, 2, isStart = true, isEnd = true)),  // 单字段落 → 不判
        )
        val marks = Widow.analyze(pages)
        val orphan = marks.single { it.kind == WidowKind.ORPHAN_LINE }
        val widow = marks.single { it.kind == WidowKind.WIDOW_LINE }
        assertEquals(0, orphan.pageIndex)
        assertEquals(0, orphan.paragraphIndex)
        assertEquals(1, widow.pageIndex)
        assertEquals(1, widow.paragraphIndex)
        assertEquals(2, marks.size)
    }

    @Test
    fun `段被劈标 splitPara 回贴段号`() {
        // 改坏：劈段不看段号是否相同，或只记一页不挂后一页首行 → 本用例红。
        val pages = listOf(
            listOf(ParaLine(1, 7, isStart = false, isEnd = false)),
            listOf(ParaLine(0, 7, isStart = false, isEnd = false)),
        )
        val marks = Widow.analyze(pages)
        val split = marks.single { it.kind == WidowKind.SPLIT_PARA }
        assertEquals(1, split.pageIndex)
        assertEquals(0, split.lineIndex)
        assertEquals(7, split.paragraphIndex)
    }

    @Test
    fun `同 lineIndex 两次标 duplicateLine 缺号标 gapLine 给缺号`() {
        // 改坏：重复只数一次不回贴序号，或缺号区间不从 0 起 → 本用例红。
        val marks = Dup.check(0, listOf(0, 1, 1, 3))
        val dup = marks.single { it.kind == DupKind.DUPLICATE_LINE }
        assertEquals(1, dup.lineIndex)
        val gap = marks.single { it.kind == DupKind.GAP_LINE }
        assertEquals(listOf(2), gap.missing)

        val result = PageCheck.run(
            listOf(PageInput(box(), listOf(line(0), line(1), line(1), line(3)))),
        )
        assertEquals(1, result.stats.duplicateLineCount)
        assertEquals(1, result.stats.gapLineCount)
    }

    @Test
    fun `行数零标 emptyPage`() {
        // 改坏：空页当正常页流过，或空页计入有效行数 → 本用例红。
        val marks = Dup.check(2, emptyList())
        assertEquals(DupKind.EMPTY_PAGE, marks.single().kind)

        val result = PageCheck.run(listOf(PageInput(box(), emptyList())))
        assertEquals(1, result.stats.emptyPageCount)
        assertEquals(0, result.stats.lineCount)
    }

    @Test
    fun `统计与输入一致`() {
        // 改坏：脏页计入行数，或问题页数与命中清单对不上 → 本用例红。
        val clean = PageInput(
            box(),
            listOf(line(0), line(1, y = 20f)),
            listOf(ParaLine(0, 0, isStart = true, isEnd = true)),
        )
        val low = PageInput(box(), listOf(line(0, y = 350f, height = 20f))) // 越底 10
        val blank = PageInput(box(), emptyList())
        val dirty = PageInput(box(pageH = 0f), listOf(line(0)))

        val result = PageCheck.run(listOf(clean, low, blank, dirty))
        val s = result.stats
        assertEquals(4, s.pageCount)
        assertEquals(3, s.lineCount) // 干净 2 + 越界 1；空页 0、脏页跳过
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.oversizeCount)
        assertEquals(0, s.clampedCount)
        assertEquals(1, s.overbottomCount)
        assertEquals(0, s.oversideCount)
        assertEquals(0, s.widowLineCount)
        assertEquals(0, s.orphanLineCount)
        assertEquals(0, s.splitParaCount)
        assertEquals(0, s.duplicateLineCount)
        assertEquals(0, s.gapLineCount)
        assertEquals(1, s.emptyPageCount)
        assertEquals(10f, s.maxBottomOverflow, 1e-6f)
        assertEquals(0f, s.maxRightOverflow, 1e-6f)
        assertEquals(3, s.problemPageCount) // low / blank / dirty
    }
}
