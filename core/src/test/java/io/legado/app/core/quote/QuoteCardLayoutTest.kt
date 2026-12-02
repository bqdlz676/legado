package io.legado.app.core.quote

import io.legado.app.core.quote.InvalidReason.BACKGROUND_ILLEGAL
import io.legado.app.core.quote.InvalidReason.CANVAS_WIDTH_NON_POSITIVE
import io.legado.app.core.quote.InvalidReason.DIRECTION_ILLEGAL
import io.legado.app.core.quote.InvalidReason.MAX_PAGE_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.QuoteCardLayoutResult.Composed
import io.legado.app.core.quote.QuoteCardLayoutResult.EmptyExcerpt
import io.legado.app.core.quote.QuoteCardLayoutResult.InvalidInput
import io.legado.app.core.quote.QuoteCardLayoutResult.OverCanvas
import io.legado.app.core.quote.QuoteCardLayoutResult.Paged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteCardLayout] 存图卡片版式计算单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：正文 18sp / 出处 10sp 行高、横排按宽折行 / 竖排按高推进、
 * 同可用宽下横竖折行差异、方向 / 背景非法拒入、四背景透传且不参与盒高、正文上下各一行留白、
 * 盒高组成、超 120 行分页页数与起止行、空摘录 / 全空白拒入、非正画布宽 / 非正页高拒入、
 * 出处超 40 字截断、固定块超上限 / 正文超上限两路过画布、同输入确定性、限长内不截断。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteCardLayoutTest {

    /** 夹具：按字数重复同一汉字；逐字折行模型下一字占一个字号宽。 */
    private fun repeat(ch: Char, count: Int): String = ch.toString().repeat(count)

    /** 夹具快捷构造输入；摘录 / 出处 / 方向 / 背景 / 画布宽 / 页高上限可覆写，其余走常用值。 */
    private fun makeInput(
        excerpt: String = repeat('文', 30),
        attribution: String = "佚名",
        directionCode: String = "horizontal",
        backgroundCode: String = "paperWhite",
        canvasWidth: Int = QuoteCardLayout.CANVAS_WIDTH_NARROW,
        maxPageHeight: Int = QuoteCardLayout.DEFAULT_MAX_PAGE_HEIGHT,
    ): QuoteCardInput = QuoteCardInput(
        excerpt = excerpt,
        attribution = attribution,
        directionCode = directionCode,
        backgroundCode = backgroundCode,
        canvasWidth = canvasWidth,
        maxPageHeight = maxPageHeight,
    )

    @Test
    fun `正文字号18行高29`() {
        // 红点：正文字号 / 1.6 倍行距取错（18×1.6=28.8 上取整 29），字号或行高任一断言会红。
        val card = (QuoteCardLayout.layout(makeInput()) as Composed).card
        assertEquals(18, card.fontSize)
        assertEquals(29, card.lineHeight)
    }

    @Test
    fun `出处字号10行高16`() {
        // 红点：出处字号 10 与行高 10×1.6=16 被改错，或出处行数不是一行，断言会红。
        val card = (QuoteCardLayout.layout(makeInput()) as Composed).card
        assertEquals(10, card.sourceFontSize)
        assertEquals(16, card.sourceLineHeight)
        assertEquals(1, card.sourceLines)
    }

    @Test
    fun `横排每行54字按可用宽折行`() {
        // 红点：横排每行字数 = 可用宽 984 / 字号 18 = 54；按词宽或按竖排容量折算即红。
        val card = (QuoteCardLayout.layout(makeInput()) as Composed).card
        assertEquals(QuoteDirection.HORIZONTAL, card.direction)
        assertEquals(54, card.charsPerLine)
        assertEquals(1, card.bodyLines)
    }

    @Test
    fun `竖排每列134字按可用高推进`() {
        // 红点：竖排每列字数按页高容量 134 折算；若仍按可用宽 54 计列容量，charsPerLine 断言会红。
        val card = (QuoteCardLayout.layout(makeInput(directionCode = "vertical")) as Composed).card
        assertEquals(QuoteDirection.VERTICAL, card.direction)
        assertEquals(134, card.charsPerLine)
        assertEquals(1, card.bodyLines)
    }

    @Test
    fun `横竖同可用宽折行结果不同`() {
        // 红点：80 字横排 2 行（每行 54）、竖排 1 列（每列 134）；可用宽两边一致 984。
        // 方向区分若被抹平（横竖同容量），bodyLines / charsPerLine 差异断言会红。
        val horizontal = (QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 80))) as Composed).card
        val vertical = (QuoteCardLayout.layout(
            makeInput(excerpt = repeat('文', 80), directionCode = "vertical"),
        ) as Composed).card
        assertEquals(984, horizontal.availableWidth)
        assertEquals(984, vertical.availableWidth)
        assertEquals(54, horizontal.charsPerLine)
        assertEquals(134, vertical.charsPerLine)
        assertEquals(2, horizontal.bodyLines)
        assertEquals(1, vertical.bodyLines)
    }

    @Test
    fun `方向非法判入参非法`() {
        // 红点：未知方向码若回退默认横排而不拒入，不进 InvalidInput 即红。
        val out = QuoteCardLayout.layout(makeInput(directionCode = "xxl"))
        val invalid = out as InvalidInput
        assertEquals(DIRECTION_ILLEGAL, invalid.reason)
        assertTrue(invalid.detail.isNotBlank())
    }

    @Test
    fun `背景非法判入参非法`() {
        // 红点：未知背景码若回退默认纸白而不拒入，不进 InvalidInput 即红。
        val out = QuoteCardLayout.layout(makeInput(backgroundCode = "neon"))
        val invalid = out as InvalidInput
        assertEquals(BACKGROUND_ILLEGAL, invalid.reason)
        assertTrue(invalid.detail.isNotBlank())
    }

    @Test
    fun `四背景透传且不参与盒高`() {
        // 红点：背景枚举若没原样透传到快照，code 断言会红；背景若参与盒高计算，四套盒高不等即红。
        val backgrounds = listOf("paperWhite", "dark", "eyeCare", "xuanPaper")
        val heights = backgrounds.map { code ->
            val card = (QuoteCardLayout.layout(makeInput(backgroundCode = code)) as Composed).card
            assertEquals(code, card.background.code)
            card.boxHeight
        }
        assertEquals(heights.first(), heights.last())
        assertTrue(heights.all { it == heights.first() })
    }

    @Test
    fun `折行整除恰好两行`() {
        // 红点：每行 54 字、108 字整除；行数被算成 1 或 3（余一 / 整除口径错）即红。
        val card = (QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 108))) as Composed).card
        assertEquals(2, card.bodyLines)
    }

    @Test
    fun `折行余一进位三行`() {
        // 红点：54 字一行，109 字余一应进第三行；仍按 2 行折即红。
        val card = (QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 109))) as Composed).card
        assertEquals(3, card.bodyLines)
    }

    @Test
    fun `正文区上下各留白一行计入盒高`() {
        // 红点：留白行数被漏算（上下各 1 行共 2 行行高），盒高少两行行高即红。
        val card = (QuoteCardLayout.layout(makeInput()) as Composed).card
        assertEquals(1, card.bodyTopWhitespaceLines)
        assertEquals(1, card.bodyBottomWhitespaceLines)
        // 1 正文 + 2 留白 + 1 出处 = 4 行正文行高口径；4×29 + 出处行差 (16−29) + 金点 8 + 边距 128 = 239。
        assertEquals(239, card.boxHeight)
    }

    @Test
    fun `盒高由正文出处金点边距组成`() {
        // 红点：出处固定 1 行、金点 8dp 占位、上下单边边距 64；任一块漏算即红。
        val card = (QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 60))) as Composed).card
        assertEquals(1, card.sourceLines)
        assertEquals(8, card.goldDotDp)
        assertEquals(64, card.topMargin)
        assertEquals(64, card.bottomMargin)
        // 2 正文 + 2 留白 = 4×29 + 出处 16 + 金点 8 + 边距 128 = 268。
        assertEquals(268, card.boxHeight)
    }

    @Test
    fun `超长正文分页页数与每页起止行`() {
        // 红点：121 行 > 120 行软上限须分页；按页高折算每页 120 行，分两页：1-120、121-121。
        val out = QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 6534)))
        val paged = out as Paged
        assertEquals(121, paged.card.bodyLines)
        assertEquals(2, paged.pages.size)

        val first = paged.pages[0]
        assertEquals(1, first.pageIndex)
        assertEquals(1, first.startLine)
        assertEquals(120, first.endLine)
        assertEquals(120, first.bodyLines)

        val second = paged.pages[1]
        assertEquals(2, second.pageIndex)
        assertEquals(121, second.startLine)
        assertEquals(121, second.endLine)
        assertEquals(1, second.bodyLines)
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
    fun `出处超40字截断并标记截断`() {
        // 红点：出处超长不截断 / 不标截断，或截到别的长度，长度与标记断言会红。
        val card = (QuoteCardLayout.layout(makeInput(attribution = repeat('书', 45))) as Composed).card
        assertEquals(40, card.attribution.length)
        assertTrue(card.metaTruncated)
    }

    @Test
    fun `限长内出处不标记截断`() {
        // 红点：40 字整恰在上限内；被误判截断即红。
        val card = (QuoteCardLayout.layout(makeInput(attribution = repeat('人', 40))) as Composed).card
        assertEquals(40, card.attribution.length)
        assertTrue(!card.metaTruncated)
    }

    @Test
    fun `固定块已超页高判超画布无快照`() {
        // 红点：非正文固定高度 210 已超页高上限 200；若仍压出正文快照或走 Composed 即红。
        val out = QuoteCardLayout.layout(makeInput(maxPageHeight = 200))
        val over = out as OverCanvas
        assertNull(over.card)
        assertEquals(200, over.maxPageHeight)
        assertEquals(210, over.actualHeight)
        assertTrue(over.detail.isNotBlank())
    }

    @Test
    fun `单页正文盒高超上限判超画布`() {
        // 红点：页高上限 300，正文 4 行盒高 326 > 300；若静默压字号 / 拉伸仍走 Composed 即红。
        val out = QuoteCardLayout.layout(makeInput(excerpt = repeat('文', 200), maxPageHeight = 300))
        val over = out as OverCanvas
        assertTrue(over.card != null)
        assertEquals(300, over.maxPageHeight)
        assertEquals(326, over.actualHeight)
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
