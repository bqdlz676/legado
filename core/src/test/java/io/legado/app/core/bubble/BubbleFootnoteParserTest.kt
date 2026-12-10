package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleFootnoteParser] 气泡内脚注引用点识别与定义配对单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 覆盖：单引用单定义、同注号多引用共用配对、方括号 / 圈号 / 上标三形式、定义缺失孤立计数、
 * 定义重复拒绝并列号、空 / 纯空白 / 超长拒绝、注号超上限拒绝、引用超上限截断回报总数、无脚注态、
 * 下标升序、幂等、中英混排、圈号方括号混用、全角括号与全角数字、大样本抽样、确定序不依赖 hash、
 * 孤立留痕跨度。每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleFootnoteParserTest {

    /** 取已配对态；非 Paired 直接判红，便于后续取配对清单断言。 */
    private fun paired(state: BubbleFootnoteState): BubbleFootnoteState.Paired {
        assertTrue("应为已配对态，实际 $state", state is BubbleFootnoteState.Paired)
        return state as BubbleFootnoteState.Paired
    }

    /** 取拒绝态；非 Rejected 直接判红，便于断言原因码。 */
    private fun rejected(state: BubbleFootnoteState): BubbleFootnoteState.Rejected {
        assertTrue("应为拒绝态，实际 $state", state is BubbleFootnoteState.Rejected)
        return state as BubbleFootnoteState.Rejected
    }

    @Test
    fun `单引用单定义 方括号按注号配对`() {
        val text = "晋郑同盟[1]。\n[1] 践土，郑地。"
        val state = paired(BubbleFootnoteParser.parse(text))
        assertEquals(1, state.pairings.size)
        assertEquals(0, state.orphanCount)
        val pairing = state.pairings.single()
        assertEquals(1, pairing.noteNumber)
        assertEquals("践土，郑地。", pairing.definition.body)
        assertEquals(1, pairing.citations.size)
        assertEquals(FootnoteForm.BRACKET, pairing.citations.single().form)
    }

    @Test
    fun `同注号多引用 共用同一配对`() {
        val text = "见[1]，又见[1]。\n[1] 注文一则。"
        val state = paired(BubbleFootnoteParser.parse(text))
        assertEquals(1, state.pairings.size)
        val pairing = state.pairings.single()
        assertEquals(2, pairing.citations.size)
        assertEquals(2, state.totalCitations)
        assertTrue(pairing.citations.zipWithNext { a, b -> a.start <= b.start }.all { it })
    }

    @Test
    fun `圈号形式识别 归一注号`() {
        val text = "盟于践土①。\n① 会盟之地。"
        val pairing = paired(BubbleFootnoteParser.parse(text)).pairings.single()
        assertEquals(1, pairing.noteNumber)
        assertEquals(FootnoteForm.CIRCLED, pairing.citations.single().form)
        assertEquals("①", pairing.citations.single().raw)
    }

    @Test
    fun `上标数字形式识别 按位解码注号`() {
        val text = "春秋⁴年。\n⁴ 四年，鲁隐公四年。"
        val pairing = paired(BubbleFootnoteParser.parse(text)).pairings.single()
        assertEquals(4, pairing.noteNumber)
        assertEquals(FootnoteForm.SUPERSCRIPT, pairing.citations.single().form)
        assertEquals("⁴", pairing.citations.single().raw)
    }

    @Test
    fun `定义缺失 孤立引用计数回报不丢弃`() {
        val state = paired(BubbleFootnoteParser.parse("其言[2]未详。"))
        assertEquals(0, state.pairings.size)
        assertEquals(1, state.orphans.size)
        assertEquals(1, state.orphanCount)
        assertEquals(1, state.totalCitations)
        assertEquals(2, state.orphans.single().noteNumber)
    }

    @Test
    fun `定义重复 拒绝并列出重复注号`() {
        val state = rejected(BubbleFootnoteParser.parse("[1] 注甲。\n[1] 注乙。"))
        assertEquals(FootnoteRejectReason.DUPLICATE_DEFINITION, state.reason)
        assertEquals(listOf(1), state.duplicateNumbers)
    }

    @Test
    fun `空文本 拒绝 EMPTY_TEXT`() {
        val r = rejected(BubbleFootnoteParser.parse(""))
        assertEquals(FootnoteRejectReason.EMPTY_TEXT, r.reason)
        assertEquals(0, r.length)
    }

    @Test
    fun `纯空白文本 拒绝 EMPTY_TEXT`() {
        val r = rejected(BubbleFootnoteParser.parse("   \n\t "))
        assertEquals(FootnoteRejectReason.EMPTY_TEXT, r.reason)
    }

    @Test
    fun `超文本上限 拒绝 TEXT_TOO_LONG`() {
        val longText = "字".repeat(FootnoteBudget.MAX_TEXT_LENGTH + 1)
        val r = rejected(BubbleFootnoteParser.parse(longText))
        assertEquals(FootnoteRejectReason.TEXT_TOO_LONG, r.reason)
        assertEquals(FootnoteBudget.MAX_TEXT_LENGTH + 1, r.length)
    }

    @Test
    fun `引用超上限 截断回报真实总数`() {
        val body = "[1] ".repeat(FootnoteBudget.MAX_CITATIONS + 5)
        val text = body + "\n[1] 注文一则。"
        val state = paired(BubbleFootnoteParser.parse(text))
        assertEquals(FootnoteBudget.MAX_CITATIONS + 5, state.totalCitations)
        assertEquals(FootnoteBudget.MAX_CITATIONS, state.pairings.single().citations.size)
    }

    @Test
    fun `注号超上限 拒绝 NOTE_NUMBER_TOO_LARGE`() {
        val r = rejected(BubbleFootnoteParser.parse("见[1000]。"))
        assertEquals(FootnoteRejectReason.NOTE_NUMBER_TOO_LARGE, r.reason)
    }

    @Test
    fun `纯叙述文本 无脚注态`() {
        val state = BubbleFootnoteParser.parse("今天天气很好，山路平缓")
        assertTrue(state is BubbleFootnoteState.NoFootnote)
    }

    @Test
    fun `多引用 配对按注号升序稳定输出`() {
        val text = "见[3]与[1]及[2]。\n[1] 注一。\n[2] 注二。\n[3] 注三。"
        val state = paired(BubbleFootnoteParser.parse(text))
        assertEquals(listOf(1, 2, 3), state.pairings.map { it.noteNumber })
        assertEquals(3, state.totalCitations)
    }

    @Test
    fun `同输入两次解析 幂等逐字段一致`() {
        val text = "盟约[1]，地名[2]，纪年①。\n[1] 践土。\n[2] 郑地。\n① 会盟。"
        assertEquals(BubbleFootnoteParser.parse(text), BubbleFootnoteParser.parse(text))
    }

    @Test
    fun `中英混排 引用点不被英文打断`() {
        val pairing = paired(BubbleFootnoteParser.parse("The treaty[1] 盟约于践土。\n[1] Treaty site."))
            .pairings.single()
        assertEquals(1, pairing.noteNumber)
        assertEquals("[1]", pairing.citations.single().raw)
    }

    @Test
    fun `圈号与方括号混用 各自归形式`() {
        val state = paired(BubbleFootnoteParser.parse("见①与[2]。\n① 注一。\n[2] 注二。"))
        assertEquals(listOf(1, 2), state.pairings.map { it.noteNumber })
        val byNumber = state.pairings.associateBy { it.noteNumber }
        assertEquals(FootnoteForm.CIRCLED, byNumber.getValue(1).citations.single().form)
        assertEquals(FootnoteForm.BRACKET, byNumber.getValue(2).citations.single().form)
    }

    @Test
    fun `全角方括号与全角数字 归一注号`() {
        val pairing = paired(BubbleFootnoteParser.parse("见［１２］。\n［１２］ 注十二。"))
            .pairings.single()
        assertEquals(12, pairing.noteNumber)
        assertEquals(FootnoteForm.BRACKET, pairing.citations.single().form)
    }

    @Test
    fun `大样本抽样 引用有序且跨度不越界`() {
        val body = (1..10).joinToString("，") { "见[$it]" }
        val defs = (1..10).joinToString("\n") { "[$it] 注文$it。" }
        val state = paired(BubbleFootnoteParser.parse("$body\n$defs"))
        val citations = state.pairings.flatMap { it.citations }
        assertEquals(10, citations.size)
        assertTrue(citations.zipWithNext { a, b -> a.start <= b.start }.all { it })
        assertTrue(citations.all { it.start >= 0 && it.end <= body.length + 1 + defs.length && it.end > it.start })
    }

    @Test
    fun `定义逆序登记 输出仍按注号确定序 不依赖 hash`() {
        val defs = (10 downTo 1).joinToString("\n") { "[$it] 注文$it。" }
        val text = (1..10).joinToString("，") { "见[$it]" } + "\n" + defs
        val state = paired(BubbleFootnoteParser.parse(text))
        assertEquals((1..10).toList(), state.pairings.map { it.noteNumber })
    }

    @Test
    fun `孤立引用留痕 跨度与原文片段`() {
        val state = paired(BubbleFootnoteParser.parse("未详[7]。"))
        val orphan = state.orphans.single()
        assertEquals("[7]", orphan.raw)
        assertTrue(orphan.start >= 0 && orphan.end == orphan.start + orphan.raw.length)
        assertTrue(orphan.end <= "未详[7]。".length)
    }

    @Test
    fun `括号开而不闭 不入引用点 落无脚注`() {
        val state = BubbleFootnoteParser.parse("见[12 未闭括号。")
        assertTrue(state is BubbleFootnoteState.NoFootnote)
    }
}
