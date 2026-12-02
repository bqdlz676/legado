package io.legado.app.core.quote

import io.legado.app.core.quote.InvalidReason.CANVAS_WIDTH_NON_POSITIVE
import io.legado.app.core.quote.InvalidReason.MAX_PAGE_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.InvalidReason.SIZE_TIER_ILLEGAL
import io.legado.app.core.quote.QuoteCardLayoutResult.Composed
import io.legado.app.core.quote.QuoteCardLayoutResult.EmptyExcerpt
import io.legado.app.core.quote.QuoteCardLayoutResult.InvalidInput
import io.legado.app.core.quote.QuoteCardLayoutResult.OverCanvas
import io.legado.app.core.quote.QuoteCardLayoutResult.Paged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteCardLayout] 存图卡片版式计算单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三档字号行高、折行整除 / 余一边界、正文上下各一行留白、
 * 盒高组成、超 120 行分页页数与起止行、空摘录 / 全空白拒入、非法字号档 / 非正画布宽拒入、
 * 署名 / 页脚超 40 字截断、单页盒高超 4096 超画布、同输入确定性、限长内不截断。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteCardLayoutTest {

    /** 夹具：按字数重复同一汉字；逐字折行模型下一字占一个字号宽。 */
    private fun repeat(ch: Char, count: Int): String = ch.toString().repeat(count)

    /** 夹具快捷构造输入；摘录 / 字号档 / 画布宽 / 页高上限可覆写，其余走常用值。 */
    private fun makeInput(
        excerpt: String = repeat('文', 30),
        bookTitle: String = "落文",
        author: String = "佚名",
        footerText: String = "",
        sizeCode: String = "medium",
        canvasWidth: Int = QuoteCardLayout.CANVAS_WIDTH_NARROW,
        maxPageHeight: Int = QuoteCardLayout.DEFAULT_MAX_PAGE_HEIGHT,
    ): QuoteCardInput = QuoteCardInput(
        excerpt = excerpt,
        bookTitle = bookTitle,
        author = author,
        footerText = footerText,
        sizeCode = sizeCode,
        canvasWidth = canvasWidth,
        maxPageHeight = maxPageHeight,
    )

    @Test
    fun `小档基准字号28行高45每行35字`() {
        // 红点：小档字号 / 行距系数取错，或每行字数算成宽除词宽，字号、行高、每行字数任一断言会红。
        val card = (QuoteCardLayout.layout(makeInput(sizeCode = "small")) as Composed).card
        assertEquals(28, card.fontSize)
        assertEquals(45, card.lineHeight)
        assertEquals(35, card.charsPerLine)
    }

    @Test
    fun `中档基准字号32行高52每行30字`() {
        // 红点：中档字号 32 与 1.6 倍行距（32×1.6=51.2 上取整 52）被改错即红。
        val card = (QuoteCardLayout.layout(makeInput(sizeCode = "medium")) as Composed).card
        assertEquals(32, card.fontSize)
        assertEquals(52, card.lineHeight)
        assertEquals(30, card.charsPerLine)
    }

    @Test
    fun `大档基准字号36行高58每行27字`() {
        // 红点：大档字号 36、行高 57.6 上取整 58、每行字数 floor(984/36)=27，任一漂移即红。
        val card = (QuoteCardLayout.layout(makeInput(sizeCode = "large")) as Composed).card
        assertEquals(36, card.fontSize)
        assertEquals(58, card.lineHeight)
        assertEquals(27, card.charsPerLine)
    }

    @Test
    fun `折行整除恰好两行`() {
        // 红点：每行 30 字、60 字整除；行数被算成 1 或 3（余一 / 整除口径错）即红。
        val card = (QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 60))) as Composed).card
        assertEquals(2, card.bodyLines)
    }

    @Test
    fun `折行余一进位三行`() {
        // 红点：30 字一行，61 字余一应进第三行；仍按 2 行折即红。
        val card = (QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 61))) as Composed).card
        assertEquals(3, card.bodyLines)
    }

    @Test
    fun `正文区上下各留白一行计入盒高`() {
        // 红点：留白行数被漏算（上下各 1 行共 2 行行高），盒高少两行行高即红。
        val card = (QuoteCardLayout.layout(makeInput()) as Composed).card
        assertEquals(1, card.bodyTopWhitespaceLines)
        assertEquals(1, card.bodyBottomWhitespaceLines)
        // 1 正文 + 2 留白 + 2 署名 + 1 页脚 = 6 行；6×52 + 上下边距 64×2 = 440。
        assertEquals(440, card.boxHeight)
    }

    @Test
    fun `盒高由正文署名页脚与上下边距组成`() {
        // 红点：署名固定 2 行、页脚固定 1 行、上下单边边距 64；任一块行数 / 边距漏算即红。
        val card = (QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 60))) as Composed).card
        assertEquals(2, card.signatureLines)
        assertEquals(1, card.footerLines)
        assertEquals(64, card.topMargin)
        assertEquals(64, card.bottomMargin)
        // 2 正文 + 2 留白 + 2 署名 + 1 页脚 = 7 行；7×52 + 128 = 492。
        assertEquals(492, card.boxHeight)
    }

    @Test
    fun `超长正文分页页数与每页起止行`() {
        // 红点：121 行 > 120 行软上限须分页；按页高折算每页 71 行，分两页：1-71、72-121。
        val out = QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 3601)))
        val paged = out as Paged
        assertEquals(121, paged.card.bodyLines)
        assertEquals(2, paged.pages.size)

        val first = paged.pages[0]
        assertEquals(1, first.pageIndex)
        assertEquals(1, first.startLine)
        assertEquals(71, first.endLine)
        assertEquals(71, first.bodyLines)

        val second = paged.pages[1]
        assertEquals(2, second.pageIndex)
        assertEquals(72, second.startLine)
        assertEquals(121, second.endLine)
        assertEquals(50, second.bodyLines)
    }

    @Test
    fun `空摘录判空摘录态`() {
        // 红点：空串若被当合法正文折行（0 行盒高），不进 EmptyExcerpt 即红。
        val out = QuoteCardLayout.layout(makeInput(excerpt = ""))
        val empty = out as EmptyExcerpt
        assertTrue(empty.detail.isNotBlank())
    }

    @Test
    fun `全空白摘录判空摘录态`() {
        // 红点：仅空格 / 换行 / 制表符的摘录 trim 后应为空；被当成有字正文即红。
        val out = QuoteCardLayout.layout(makeInput(excerpt = " 　\n\t "))
        assertTrue(out is EmptyExcerpt)
    }

    @Test
    fun `非法字号档判入参非法`() {
        // 红点：未知 code 若回退默认档而不拒入，不进 InvalidInput 即红。
        val out = QuoteCardLayout.layout(makeInput(sizeCode = "xxl"))
        val invalid = out as InvalidInput
        assertEquals(SIZE_TIER_ILLEGAL, invalid.reason)
        assertTrue(invalid.detail.isNotBlank())
    }

    @Test
    fun `画布宽非正判入参非法`() {
        // 红点：宽 0 / 负若照常算版心宽，不进 InvalidInput 即红。
        val out = QuoteCardLayout.layout(makeInput(canvasWidth = 0))
        val invalid = out as InvalidInput
        assertEquals(CANVAS_WIDTH_NON_POSITIVE, invalid.reason)
    }

    @Test
    fun `页高上限非正判入参非法`() {
        // 红点：页高上限 ≤ 0 若被当成默认 4096，不进 InvalidInput 即红。
        val out = QuoteCardLayout.layout(makeInput(maxPageHeight = 0))
        val invalid = out as InvalidInput
        assertEquals(MAX_PAGE_HEIGHT_NON_POSITIVE, invalid.reason)
    }

    @Test
    fun `书名超40字截断并标记截断`() {
        // 红点：署名超长不截断 / 不标截断，或截到别的长度，长度与标记断言会红。
        val card = (QuoteCardLayout.layout(makeInput(bookTitle = repeat('书', 45))) as Composed).card
        assertEquals(40, card.bookTitle.length)
        assertTrue(card.metaTruncated)
    }

    @Test
    fun `页脚超40字截断并标记截断`() {
        // 红点：页脚与署名同口径 40 字上限；页脚超长被整段保留或漏标截断即红。
        val card = (QuoteCardLayout.layout(makeInput(footerText = repeat('脚', 45))) as Composed).card
        assertEquals(40, card.footerText.length)
        assertTrue(card.metaTruncated)
    }

    @Test
    fun `单页盒高超4096判超画布`() {
        // 红点：大档 65 行正文盒高 4188 > 4096；若静默压字号 / 拉伸仍走 Composed 即红。
        // 大档每行 27 字，65 行需 64×27+1=1729 字；盒高 = 70×58 + 128 = 4188。
        val out = QuoteCardLayout.layout(makeInput(sizeCode = "large", excerpt = repeat('文', 1729)))
        val over = out as OverCanvas
        assertEquals(QuoteCardLayout.DEFAULT_MAX_PAGE_HEIGHT, over.maxPageHeight)
        assertEquals(4188, over.actualHeight)
        assertTrue(over.detail.isNotBlank())
    }

    @Test
    fun `同输入两次结果确定性一致`() {
        // 红点：内核若含可变状态 / 随机序 / locale 相关折行，两次快照不相等即红。
        val input = makeInput(excerpt = repeat('文', 80))
        val first = QuoteCardLayout.layout(input)
        val second = QuoteCardLayout.layout(input)
        assertEquals(first, second)
    }

    @Test
    fun `限长内署名页脚不标记截断`() {
        // 红点：40 字整恰在上限内；被误判截断即红。
        val card = (QuoteCardLayout.layout(
            makeInput(
                bookTitle = repeat('书', 40),
                author = repeat('人', 40),
                footerText = repeat('脚', 40),
            ),
        ) as Composed).card
        assertEquals(40, card.bookTitle.length)
        assertEquals(40, card.author.length)
        assertEquals(40, card.footerText.length)
        assertTrue(!card.metaTruncated)
    }

    @Test
    fun `版心宽扣除左右单边边距`() {
        // 红点：可用宽 = 画布宽 − 2×48；边距单边 / 双边算错导致可用宽漂移即红。
        val card = (QuoteCardLayout.layout(makeInput()) as Composed).card
        assertEquals(QuoteCardLayout.CANVAS_WIDTH_NARROW, card.canvasWidth)
        assertEquals(984, card.availableWidth)
    }

    @Test
    fun `宽档画布宽1440可用宽按同口径扣边距`() {
        // 红点：1440 宽档若沿用窄档版心宽，可用宽断言会红；扣边距口径须两档一致。
        val card = (QuoteCardLayout.layout(
            makeInput(canvasWidth = QuoteCardLayout.CANVAS_WIDTH_WIDE),
        ) as Composed).card
        assertEquals(1440, card.canvasWidth)
        assertEquals(1344, card.availableWidth)
    }
}
