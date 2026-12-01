package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndentHierarchy] 段落首行缩进与嵌套引文层级单测（纯 JVM）。
 *
 * 基线口径：一字一格、版心二十格、首行两字、引文每层两字、三层上限、最小可排四字；数值按
 * 「左缩 = 层级 × 每层档」「可用宽 = 版心宽 − 左缩 − 首行缩」现场复算，每条标注改坏推演。
 * 本件只算缩进：不断句、不分页；句读分段归 W78，分页预算归 W55，测试不触碰其口径。
 */
class IndentHierarchyTest {

    /** 基线规格便捷构造：缺省与 [IndentConfig.Default] 同值，边界用例逐项覆盖。 */
    private fun config(
        width: Int = 20,
        firstLine: Int = 2,
        quoteStep: Int = 2,
        maxLevels: Int = 3,
        minWidth: Int = 4,
    ) = IndentConfig(
        firstLineIndentChars = firstLine,
        quoteIndentChars = quoteStep,
        maxQuoteLevels = maxLevels,
        minUsableWidthChars = minWidth,
        contentWidthChars = width,
    )

    /** 段落便捷构造：正文文本给足长度，体裁 / 层级 / 标记按用例覆盖。 */
    private fun para(
        text: String = "明月松间照清泉石上流",
        kind: ParagraphKind,
        level: Int = 0,
        marker: String? = null,
    ) = IndentParagraph(text = text, kind = kind, nestLevel = level, marker = marker)

    @Test
    fun `正文段落首行缩进两字整体左不缩`() {
        // 红点：首行缩进被误算成左缩，或两字档漂移成 0 / 4，firstLine / left 断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Body),
            config(),
        )
        assertTrue(result is IndentResult.Indented)
        val line = (result as IndentResult.Indented).lines[0]
        assertEquals(0, line.leftIndentCells)
        assertEquals(2, line.firstLineIndentCells)
        assertEquals(0, line.level)
        assertEquals(LineAlignment.Justify, line.alignment)
        assertFalse(line.markerBar)
    }

    @Test
    fun `顶层引文整体左缩两格首行不缩进`() {
        // 红点：引文首行被按正文空两格，或左缩未加档，left / firstLine 断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Quote, level = 0),
            config(),
        )
        assertTrue(result is IndentResult.Indented)
        val line = (result as IndentResult.Indented).lines[0]
        assertEquals(2, line.leftIndentCells)
        assertEquals(0, line.firstLineIndentCells)
        assertEquals(0, line.level)
    }

    @Test
    fun `嵌套引文每深一层左缩再加一档`() {
        // 红点：层级差未折成缩进档（level=1 仍只左缩两格），left=4 断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Quote, level = 1),
            config(),
        )
        assertTrue(result is IndentResult.Indented)
        val line = (result as IndentResult.Indented).lines[0]
        assertEquals(4, line.leftIndentCells)
        assertEquals(1, line.level)
        assertEquals(0, line.firstLineIndentCells)
    }

    @Test
    fun `嵌套层级达上限后不再继续加级`() {
        // 红点：封顶未生效（level=5 按五层左缩十格），level=3 / left=6 断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Quote, level = 5),
            config(maxLevels = 3),
        )
        assertTrue(result is IndentResult.Collapsed)
        val line = (result as IndentResult.Collapsed).lines[0]
        assertEquals(3, line.level)
        assertEquals(6, line.leftIndentCells)
    }

    @Test
    fun `超限层级不再加级改用左侧竖线标记`() {
        // 红点：超限段未挂竖线标记，或标记被记到未超限段上，markerBar 断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Quote, level = 4),
            config(maxLevels = 3),
        )
        assertTrue(result is IndentResult.Collapsed)
        val collapsed = result as IndentResult.Collapsed
        assertTrue(collapsed.lines[0].markerBar)
        assertTrue(collapsed.reason.contains("超过上限"))
    }

    @Test
    fun `诗行词牌居中左右均不缩进`() {
        // 红点：诗行被按正文首行空两格，或左缩入引文档，居中对齐 / 缩进断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Poem),
            config(),
        )
        assertTrue(result is IndentResult.Indented)
        val line = (result as IndentResult.Indented).lines[0]
        assertEquals(LineAlignment.Center, line.alignment)
        assertEquals(0, line.leftIndentCells)
        assertEquals(0, line.firstLineIndentCells)
        assertEquals(0, line.hangingIndentCells)
    }

    @Test
    fun `列表项按标记宽度悬挂对齐`() {
        // 红点：标记宽未计入悬挂缩进，或后续行未对齐到标记之后，hanging / alignment 断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.ListItem, level = 1, marker = "1."),
            config(),
        )
        assertTrue(result is IndentResult.Indented)
        val line = (result as IndentResult.Indented).lines[0]
        assertEquals(LineAlignment.Hanging, line.alignment)
        assertEquals(2, line.hangingIndentCells)
        assertEquals(2, line.leftIndentCells)
        assertEquals(0, line.firstLineIndentCells)
    }

    @Test
    fun `对话行引号起首不额外缩进`() {
        // 红点：道白被按正文首行空两格或左缩入引文档，left / firstLine 断言会红。
        val result = IndentHierarchy.indentOne(
            para(text = "「子曰：学而时习之。」", kind = ParagraphKind.Dialogue),
            config(),
        )
        assertTrue(result is IndentResult.Indented)
        val line = (result as IndentResult.Indented).lines[0]
        assertEquals(0, line.leftIndentCells)
        assertEquals(0, line.firstLineIndentCells)
        assertEquals(LineAlignment.Justify, line.alignment)
    }

    @Test
    fun `缩进触底逐级回退并记录Clamped`() {
        // 红点：触底未回退（五级缩进压到一行剩一格仍照排），回退后 level=0 / left=0 断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Quote, level = 2),
            config(width = 5, minWidth = 4, quoteStep = 2),
        )
        assertTrue(result is IndentResult.Clamped)
        val clamped = result as IndentResult.Clamped
        val line = clamped.lines[0]
        assertEquals(0, line.level)
        assertEquals(0, line.leftIndentCells)
        assertTrue(clamped.reason.contains("触底"))
    }

    @Test
    fun `空段落拒绝落InsufficientData`() {
        // 红点：空段被补默认缩进兜底，InsufficientData 分支未命中，类型断言会红。
        val result = IndentHierarchy.indentOne(
            para(text = "", kind = ParagraphKind.Body),
            config(),
        )
        assertTrue(result is IndentResult.InsufficientData)
        assertTrue((result as IndentResult.InsufficientData).reason.contains("空白"))
    }

    @Test
    fun `纯空白段落拒绝落InsufficientData`() {
        // 红点：全空格段被当成正文排，空白闸未命中，类型断言会红。
        val result = IndentHierarchy.indentOne(
            para(text = "  　 ", kind = ParagraphKind.Body),
            config(),
        )
        assertTrue(result is IndentResult.InsufficientData)
    }

    @Test
    fun `首行缩进字数为零拒绝落InsufficientData`() {
        // 红点：规格闸放行零缩进字数并按默认两字兜底，类型断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Body),
            config(firstLine = 0),
        )
        assertTrue(result is IndentResult.InsufficientData)
        assertTrue((result as IndentResult.InsufficientData).reason.contains("首行缩进字数"))
    }

    @Test
    fun `层级上限为零拒绝落InsufficientData`() {
        // 红点：上限闸放行 0 层并把引文全部封顶在零层，类型断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Quote),
            config(maxLevels = 0),
        )
        assertTrue(result is IndentResult.InsufficientData)
        assertTrue((result as IndentResult.InsufficientData).reason.contains("层级上限"))
    }

    @Test
    fun `版心宽为零拒绝落InsufficientData`() {
        // 红点：几何闸放行零宽并照常算缩进，类型断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Body),
            config(width = 0),
        )
        assertTrue(result is IndentResult.InsufficientData)
        assertTrue((result as IndentResult.InsufficientData).reason.contains("版心宽"))
    }

    @Test
    fun `嵌套层级为负越界拒绝落InsufficientData`() {
        // 红点：负层级被当成零层排版，深度越界闸未命中，类型断言会红。
        val result = IndentHierarchy.indentOne(
            para(kind = ParagraphKind.Quote, level = -1),
            config(),
        )
        assertTrue(result is IndentResult.InsufficientData)
        assertTrue((result as IndentResult.InsufficientData).reason.contains("越界"))
    }

    @Test
    fun `同一输入两次计算结果确定性一致`() {
        // 红点：内核混入顺序依赖 / 随机档位，两次结果不等，assertEquals 会红。
        val paragraphs = listOf(
            para(kind = ParagraphKind.Body),
            para(kind = ParagraphKind.Quote, level = 1),
            para(kind = ParagraphKind.Poem),
            para(kind = ParagraphKind.ListItem, marker = "•"),
        )
        val first = IndentHierarchy.indentAll(paragraphs, config())
        val second = IndentHierarchy.indentAll(paragraphs, config())
        assertEquals(first, second)
    }
}
