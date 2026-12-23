package io.legado.app.core.cardpost

import io.legado.app.core.cardpost.layout.CardPostFrame
import io.legado.app.core.cardpost.layout.CardPostLayout
import io.legado.app.core.cardpost.layout.CardPostLayoutResult
import io.legado.app.core.cardpost.layout.CardPostSpec
import io.legado.app.core.cardpost.layout.CardPostTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CardPostLayout] 卡片排版决策单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：版心扣边距、每行字数 / 每栏行数折算、行高比例、超长按段
 * 留痕、空白占位、几何非法各闸、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class LayoutTest {

    /** 标准画布：20×28 格，边距 2 格，版心 16×24。 */
    private fun frame(w: Float = 20f, h: Float = 28f, m: Float = 2f) = CardPostFrame(w, h, m)

    /** 标准字体档：18px 基准字号，单倍行距。 */
    private fun typography(fs: Float = 18f, ls: Float = 1f) = CardPostTypography(fs, ls)

    private fun spec(
        body: String,
        frame: CardPostFrame = frame(),
        typography: CardPostTypography = typography(),
    ) = CardPostSpec(body, frame, typography)

    @Test
    fun `短文排入 Laid 快照回传画布原值`() {
        // 红点：短文被误判溢出 / 占位，或画布原值被改写，分支与回传断言会红。
        val result = CardPostLayout.plan(spec("第一段摘录正文"))
        assertTrue(result is CardPostLayoutResult.Laid)
        val laid = result as CardPostLayoutResult.Laid
        assertEquals(20f, laid.snapshot.frame.widthCells, 1e-6f)
        assertEquals(28f, laid.snapshot.frame.heightCells, 1e-6f)
        assertEquals(2f, laid.snapshot.frame.marginCells, 1e-6f)
    }

    @Test
    fun `版心宽高双边扣减边距`() {
        // 红点：边距只扣单边或扣反，版心宽高断言会红。
        val laid = CardPostLayout.plan(spec("正文")) as CardPostLayoutResult.Laid
        assertEquals(16f, laid.snapshot.innerWidthCells, 1e-6f)
        assertEquals(24f, laid.snapshot.innerHeightCells, 1e-6f)
    }

    @Test
    fun `每行字数按版心宽整格折算`() {
        // 红点：每行字数按字号 px 误算或向上取整，charsPerLine 断言会红。
        val laid = CardPostLayout.plan(spec("正文")) as CardPostLayoutResult.Laid
        assertEquals(16, laid.snapshot.charsPerLine)
    }

    @Test
    fun `每栏行数按版心高与行高折算`() {
        // 红点：行数未扣行高或按像素折算，linesPerColumn 断言会红。
        val laid = CardPostLayout.plan(spec("正文")) as CardPostLayoutResult.Laid
        assertEquals(24, laid.snapshot.linesPerColumn)
    }

    @Test
    fun `行高等于字号基准比乘行距系数`() {
        // 红点：行高漏乘行距系数或基准锚点错，lineHeightCells 断言会红。
        val laid = CardPostLayout.plan(spec("正文")) as CardPostLayoutResult.Laid
        assertEquals(1f, laid.snapshot.lineHeightCells, 1e-6f)
    }

    @Test
    fun `行距系数一点五行高同比放大`() {
        // 红点：行距系数被忽略，行高不随系数放大，断言会红。
        val laid = CardPostLayout.plan(
            spec("正文", typography = typography(ls = 1.5f)),
        ) as CardPostLayoutResult.Laid
        assertEquals(1.5f, laid.snapshot.lineHeightCells, 1e-6f)
    }

    @Test
    fun `超长按段留痕排不下整段标 carriedOver`() {
        // 红点：溢出段被拦腰硬切，或留痕标记丢失，段数 / 标记 / 序号断言会红。
        val paragraphs = List(25) { "字".repeat(16) }
        val result = CardPostLayout.plan(spec(paragraphs.joinToString("\n")))
        assertTrue(result is CardPostLayoutResult.Laid)
        val laid = result as CardPostLayoutResult.Laid
        assertTrue(laid.snapshot.truncated)
        assertEquals(25, laid.snapshot.slices.size)
        assertTrue(laid.snapshot.slices[0].carriedOver.not())
        assertEquals(24, laid.snapshot.slices[24].index)
        assertTrue(laid.snapshot.slices[24].carriedOver)
        val carriedCount = laid.snapshot.slices.count { it.carriedOver }
        assertEquals(1, carriedCount)
    }

    @Test
    fun `连续换行折叠为非空段落`() {
        // 红点：空段占行槽，或段落顺序颠倒，段数断言会红。
        val laid = CardPostLayout.plan(spec("第一段\n\n第二段\n")) as CardPostLayoutResult.Laid
        assertEquals(2, laid.snapshot.slices.size)
        assertEquals("第一段", laid.snapshot.slices[0].text)
        assertEquals("第二段", laid.snapshot.slices[1].text)
    }

    @Test
    fun `空正文走占位分支给占位文案不崩`() {
        // 红点：空串被兜底成空 Laid 版面，或抛异常，分支与文案断言会红。
        val result = CardPostLayout.plan(spec(""))
        assertTrue(result is CardPostLayoutResult.Placeholder)
        val placeholder = result as CardPostLayoutResult.Placeholder
        assertEquals(CardPostLayout.PLACEHOLDER_TEXT, placeholder.placeholderText)
        assertTrue(placeholder.reason.isNotEmpty())
    }

    @Test
    fun `纯空白正文同样走占位分支`() {
        // 红点：纯空白被当成有效正文排下去，分支断言会红。
        val result = CardPostLayout.plan(spec("   \n\t  "))
        assertTrue(result is CardPostLayoutResult.Placeholder)
    }

    @Test
    fun `画布宽非正走数据不足分支`() {
        // 红点：零宽画布被按 0 宽兜底排下去，分支断言会红。
        val result = CardPostLayout.plan(spec("正文", frame = frame(w = 0f)))
        assertTrue(result is CardPostLayoutResult.InsufficientData)
    }

    @Test
    fun `画布高非正走数据不足分支`() {
        // 红点：零高画布被兜底排入，分支断言会红。
        val result = CardPostLayout.plan(spec("正文", frame = frame(h = 0f)))
        assertTrue(result is CardPostLayoutResult.InsufficientData)
    }

    @Test
    fun `负边距走数据不足分支`() {
        // 红点：负边距被钳成 0 静默兜底，分支断言会红。
        val result = CardPostLayout.plan(spec("正文", frame = frame(m = -1f)))
        assertTrue(result is CardPostLayoutResult.InsufficientData)
    }

    @Test
    fun `双边留白超短边走数据不足分支`() {
        // 红点：超宽边距被压缩版心硬排，分支断言会红。
        val result = CardPostLayout.plan(spec("正文", frame = frame(w = 4f, h = 4f, m = 3f)))
        assertTrue(result is CardPostLayoutResult.InsufficientData)
    }

    @Test
    fun `字号非正走数据不足分支`() {
        // 红点：零字号被按基准字号兜底，分支断言会红。
        val result = CardPostLayout.plan(spec("正文", typography = typography(fs = 0f)))
        assertTrue(result is CardPostLayoutResult.InsufficientData)
    }

    @Test
    fun `行距系数非正走数据不足分支`() {
        // 红点：零行距被兜底成单倍行距，分支断言会红。
        val result = CardPostLayout.plan(spec("正文", typography = typography(ls = 0f)))
        assertTrue(result is CardPostLayoutResult.InsufficientData)
    }

    @Test
    fun `版心容不下一行一字走数据不足分支`() {
        // 红点：不足一字宽被按 0 宽排入，分支断言会红。
        val result = CardPostLayout.plan(spec("正文", frame = frame(w = 0.5f, h = 4f, m = 0f)))
        assertTrue(result is CardPostLayoutResult.InsufficientData)
    }

    @Test
    fun `同输入两次推演逐位一致确定性可复现`() {
        // 红点：版面混入随机抖动导致两次结果发散，相等断言会红。
        val input = spec("第一段\n第二段")
        assertEquals(CardPostLayout.plan(input), CardPostLayout.plan(input))
    }
}
