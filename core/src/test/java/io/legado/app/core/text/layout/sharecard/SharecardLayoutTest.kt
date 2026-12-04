package io.legado.app.core.text.layout.sharecard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘录分享卡版式单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源规格：规格非法回落默认标 assumed；过窄标 tooNarrow；避头尾 punctLead；孤字 widow；
 * 截断三档 sentenceCut / commaCut / hardCut 与未截断 whole；不足三行撑高 minHeight；
 * 落款码位 clear / overlap；统计与输入一致、Empty 归零。每条用例标注「改坏哪条规则会让它红」。
 */
class SharecardLayoutTest {

    /** 合法常用规格：宽 1080、边距 72、字 40、行高 64、页边 48。 */
    private fun makeCard(
        widthPx: Int = 1080,
        paddingPx: Int = 72,
        quoteSizePx: Int = 40,
        lineHeightPx: Int = 64,
        hMarginPx: Int = 48,
    ): Card = Card.create(widthPx, paddingPx, quoteSizePx, lineHeightPx, hMarginPx)

    // ① 规格任一项 ≤0 → 整体回落默认，标 assumed。
    @Test
    fun `规格非法回落默认标assumed`() {
        // 红点：负值未回落默认、或 assumed / invalid 留痕漏标，断言会红。
        val card = Card.create(-1, 72, 40, 64, 48)
        assertTrue(card.assumed)
        assertTrue(card.invalid)
        assertFalse(card.tooNarrow)
        assertEquals(Card.DEFAULT_WIDTH_PX, card.widthPx)
        assertEquals(Card.DEFAULT_PADDING_PX, card.paddingPx)
        assertEquals(Card.DEFAULT_QUOTE_SIZE_PX, card.quoteSizePx)
        assertEquals(Card.DEFAULT_LINE_HEIGHT_PX, card.lineHeightPx)
        assertEquals(Card.DEFAULT_H_MARGIN_PX, card.hMarginPx)
    }

    // ② 卡宽 < 2×页边 + 字宽 → tooNarrow。
    @Test
    fun `卡宽过窄标tooNarrow`() {
        // 红点：窄档判据方向写反、或 tooNarrow 未置 invalid，断言会红。
        val card = Card.create(100, 72, 40, 64, 48)
        assertTrue(card.tooNarrow)
        assertTrue(card.invalid)
        assertFalse(card.assumed)
    }

    // ③ 避头尾：换行点落在标点前，标点提前一行，不顶行首。
    @Test
    fun `标点不许落行首punctLead提前一字`() {
        // 红点：标点被放到下一行行首、或 punctLead 漏标，断言会红。
        val result = Line.lines("春眠，处处", availWidth = 80, sizePx = 40)
        assertFalse(result.invalid)
        assertTrue(result.punctLead)
        assertEquals("春眠，", result.lines.first())
        assertTrue(result.lines.none { it.firstOrNull() in Line.NO_LEAD_CHARS })
    }

    // ④ 末行只剩一字 → widow。
    @Test
    fun `末行孤字标widow`() {
        // 红点：孤字判定漏标、或单行一字也误标 widow，断言会红。
        val result = Line.lines("一二三四五六七", availWidth = 80, sizePx = 40)
        assertEquals(4, result.lineCount)
        assertTrue(result.widow)

        val single = Line.lines("一", availWidth = 80, sizePx = 40)
        assertFalse(single.widow)
    }

    // ⑤ 截断优先句末：命中句末标点即截到该标点。
    @Test
    fun `截断优先句末标sentenceCut`() {
        // 红点：句末落点被改到逗号 / 硬截、或档位留痕错，断言会红。
        val lines = listOf("床前明月光，", "疑是地上霜。", "举头望明月，")
        val result = Trim.trim(lines, maxLines = 2)
        assertEquals(TrimMode.SENTENCE_CUT, result.mode)
        assertTrue(result.text.endsWith("。"))
    }

    // ⑥ 无句末标点 → 退逗号落点。
    @Test
    fun `无句末退逗号标commaCut`() {
        // 红点：逗号落点被改成硬截、或档位留痕错，断言会红。
        val lines = listOf("红豆生南国，", "春来发几枝", "愿君多采撷，")
        val result = Trim.trim(lines, maxLines = 2)
        assertEquals(TrimMode.COMMA_CUT, result.mode)
        assertTrue(result.text.endsWith("，"))
    }

    // ⑦ 句末 / 逗号都无 → 硬截并补省略号。
    @Test
    fun `都无停顿硬截加省略号标hardCut`() {
        // 红点：硬截未补省略号、或档位留痕错，断言会红。
        val lines = listOf("一二三四五", "六七八九十", "十一十二")
        val result = Trim.trim(lines, maxLines = 2)
        assertEquals(TrimMode.HARD_CUT, result.mode)
        assertTrue(result.text.endsWith("…"))
    }

    // ⑧ 未超行数 → whole，原文不动。
    @Test
    fun `未截断标whole`() {
        // 红点：未超行也误判截断、或文本被改动，断言会红。
        val lines = listOf("独坐幽篁里", "弹琴复长啸")
        val result = Trim.trim(lines, maxLines = 3)
        assertEquals(TrimMode.WHOLE, result.mode)
        assertFalse(result.truncated)
        assertEquals(lines.joinToString(""), result.text)
    }

    // ⑨ 正文不足三行 → 按三行算正文区高，标 minHeight。
    @Test
    fun `不足三行按三行算高标minHeight`() {
        // 红点：短摘录按实际一行算高、或 minHeight 漏标，断言会红。
        val layout = Layout.layout(makeCard(), listOf("一行短诗"))
        assertEquals(Layout.MIN_BODY_LINES, layout.bodyLineCount)
        assertTrue(layout.minHeight)
        assertFalse(layout.overlap)
        assertTrue(layout.clear)
    }

    // ⑩ 落款 / 码位侵入正文 → overlap 抬卡高不压字；未侵入 → clear。
    @Test
    fun `落款码位侵入抬卡高不压字`() {
        // 红点：侵入时压缩正文行高、或 overlap / clear 留痕反了，断言会红。
        val narrowFooter = Layout.layout(makeCard(paddingPx = 10), listOf("一", "二", "三"))
        assertTrue(narrowFooter.overlap)
        assertFalse(narrowFooter.clear)
        // 正文区高不被压：三行行高合计不变；卡高在名义高之上补差额。
        assertEquals(64 * 3, narrowFooter.bodyBlockHeightPx)
        assertTrue(narrowFooter.cardHeightPx > narrowFooter.bodyBlockHeightPx)

        val normal = Layout.layout(makeCard(), listOf("一", "二", "三"))
        assertTrue(normal.clear)
        assertFalse(normal.overlap)
    }

    // ⑪ 统计与输入一致；Empty 归零；空批统计与 Empty 同口径。
    @Test
    fun `统计与输入一致Empty归零`() {
        // 红点：任一类计数 / 均值 / 最大值与采样不符，或空批出现非零值，断言会红。
        val records = listOf(
            ShareCardRecord(
                invalid = false, assumed = false, tooNarrow = false,
                punctLead = false, widow = false, trimMode = TrimMode.WHOLE,
                minHeight = false, clear = true, overlap = false,
                bodyLineCount = 3, cardHeightPx = 464,
            ),
            ShareCardRecord(
                invalid = true, assumed = true, tooNarrow = false,
                punctLead = true, widow = true, trimMode = TrimMode.SENTENCE_CUT,
                minHeight = true, clear = false, overlap = true,
                bodyLineCount = 1, cardHeightPx = 398,
            ),
            ShareCardRecord(
                invalid = false, assumed = false, tooNarrow = true,
                punctLead = false, widow = false, trimMode = TrimMode.HARD_CUT,
                minHeight = false, clear = true, overlap = false,
                bodyLineCount = 2, cardHeightPx = 400,
            ),
        )
        val stats = ShareStats.of(records)
        assertEquals(3, stats.cardCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.tooNarrowCount)
        assertEquals(1, stats.punctLeadCount)
        assertEquals(1, stats.widowCount)
        assertEquals(1, stats.sentenceCutCount)
        assertEquals(0, stats.commaCutCount)
        assertEquals(1, stats.hardCutCount)
        assertEquals(1, stats.wholeCount)
        assertEquals(1, stats.minHeightCount)
        assertEquals(2, stats.clearCount)
        assertEquals(1, stats.overlapCount)
        assertEquals((3 + 1 + 2).toDouble() / 3, stats.averageLines, 1e-9)
        assertEquals((464 + 398 + 400).toDouble() / 3, stats.averageCardHeightPx, 1e-9)
        assertEquals(464, stats.maxCardHeightPx)

        val empty = ShareStats.of(emptyList())
        assertEquals(ShareStats.Empty, empty)
        assertEquals(0, empty.cardCount)
        assertEquals(0.0, empty.averageLines, 1e-9)
        assertEquals(0, empty.maxCardHeightPx)
    }

    // 附：版心宽 / 字号非正 → Line 非法返空。
    @Test
    fun `折行非法返空`() {
        val badWidth = Line.lines("正文", availWidth = 0, sizePx = 40)
        assertTrue(badWidth.invalid)
        assertTrue(badWidth.lines.isEmpty())
        val badSize = Line.lines("正文", availWidth = 120, sizePx = 0)
        assertTrue(badSize.invalid)
        assertTrue(badSize.lines.isEmpty())
    }
}
