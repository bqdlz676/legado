package io.legado.app.core.compare

import io.legado.app.core.compute.ColumnSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对照双列阅读纯数据层单测（纯 JVM，只用 org.junit）。
 *
 * 回源断言：高亮朱砂色与 8% 透明度 token；目录 / 段落 TSV 解析与残行兜底；选择器
 * 命中与空章兜底；异文判定与气泡文案；双列独立翻页互不串位且夹取边界。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class CompareParallelDataTest {

    /** 夹具目录 TSV：两行合法配对 + 注释行 + 表头行。 */
    private val catalogTsv = """
        # 这是注释行，应跳过
        id	book_zh	book_other	other_lang	segments	source_zh	source_other	license	confidence
        py001	西游记.txt	吴承恩·西游记.txt	zh	200	待核	待核	公版	medium
        py007	史记.txt	史记集解.txt	zh	120	待核	待核	公版	medium
    """.trimIndent()

    /** 夹具段落 TSV：首句异文，次句一致。 */
    private val segmentTsv = """
        # seg	zh	other	anchor_zh	anchor_other
        1	混沌未分天地乱。	诗曰混沌未分天地乱。	西游记.txt::7	吴承恩·西游记.txt::5
        2	今日芳名显。	今日芳名显。	西游记.txt::19	吴承恩·西游记.txt::39
    """.trimIndent()

    @Test
    fun `高亮朱砂色与八成透明度回源 token`() {
        // 改坏：高亮色偏离 #C23B2E 或透明度不再是 0.08 会让本用例红。
        assertEquals(0xFFC23B2EL, CompareTokens.DIVERGENCE_HIGHLIGHT_COLOR)
        assertEquals(0.08f, CompareTokens.DIVERGENCE_HIGHLIGHT_ALPHA, 1e-6f)
        assertTrue(CompareTokens.SOURCE_INK_COLOR != 0L)
        assertTrue(CompareTokens.COMPARE_STONE_BLUE_COLOR != 0L)
        assertEquals("本章无可对照", CompareTokens.NO_COMPARE_COPY)
    }

    @Test
    fun `目录解析跳过注释表头残行并保留行序`() {
        val catalog = ParallelCatalog.parseIndex(catalogTsv)
        assertEquals(2, catalog.size)
        assertEquals("py001", catalog[0].id)
        assertEquals("西游记.txt", catalog[0].sourceBook)
        assertEquals("吴承恩·西游记.txt", catalog[0].compareBook)
        assertEquals(200, catalog[0].segmentCount)
        assertEquals("py007", catalog[1].id)

        // 空串与纯注释不抛异常，返回空列表。
        assertTrue(ParallelCatalog.parseIndex("").isEmpty())
        assertTrue(ParallelCatalog.parseIndex("# 只有注释").isEmpty())
    }

    @Test
    fun `展示标题去掉文件后缀`() {
        assertEquals("西游记", ParallelCatalog.displayTitle("西游记.txt"))
        assertEquals("史记集解", ParallelCatalog.displayTitle("史记集解"))
    }

    @Test
    fun `选择器按原书命中对照书目并去重`() {
        val catalog = ParallelCatalog.parseIndex(catalogTsv)
        val options = CompareSelector.options(catalog, "西游记.txt")
        assertEquals(1, options.size)
        assertEquals("py001", options[0].id)
        assertEquals("吴承恩·西游记", options[0].title)
        assertTrue(CompareSelector.hasOptions(catalog, "西游记.txt"))
    }

    @Test
    fun `选择器空标识空目录无命中落兜底`() {
        val catalog = ParallelCatalog.parseIndex(catalogTsv)
        // 原书标识为空 → 空列表，上层出本章无可对照。
        assertTrue(CompareSelector.options(catalog, "").isEmpty())
        // 目录为空 → 空列表。
        assertTrue(CompareSelector.options(emptyList(), "西游记.txt").isEmpty())
        // 无命中原书 → 空列表。
        assertFalse(CompareSelector.hasOptions(catalog, "金瓶梅.txt"))
    }

    @Test
    fun `段落解析判异文一致句不高亮`() {
        val segments = ParallelAlignment.parseSegments(segmentTsv)
        assertEquals(2, segments.size)
        assertTrue(segments[0].divergent)
        assertFalse(segments[1].divergent)
        assertEquals("混沌未分天地乱。", segments[0].sourceText)
        assertEquals("诗曰混沌未分天地乱。", segments[0].compareText)

        assertTrue(ParallelAlignment.parseSegments("").isEmpty())
        assertTrue(ParallelAlignment.isDivergent("甚么", "什么"))
        assertFalse(ParallelAlignment.isDivergent("今日 芳名显", "今日芳名显"))
    }

    @Test
    fun `异文气泡文案带书名与对照句`() {
        val bubble = ParallelAlignment.annotation("吴承恩·西游记.txt", "诗曰混沌未分天地乱。")
        assertEquals("《吴承恩·西游记》此处作「诗曰混沌未分天地乱。」", bubble)
        // 空书名或空引文不出气泡文案。
        assertTrue(ParallelAlignment.annotation("", "引文").isEmpty())
        assertTrue(ParallelAlignment.annotation("书.txt", "").isEmpty())
    }

    @Test
    fun `左列翻页不改右列右列翻页不改左列`() {
        var state = CompareScrollState.initial(leftCount = 3, rightCount = 2)
        state = state.turn(ColumnSide.Left, PageDirection.Next)
        assertEquals(1, state.leftPage)
        assertEquals(0, state.rightPage)

        state = state.turn(ColumnSide.Right, PageDirection.Next)
        assertEquals(1, state.leftPage)
        assertEquals(1, state.rightPage)

        state = state.turn(ColumnSide.Left, PageDirection.Prev)
        assertEquals(0, state.leftPage)
        assertEquals(1, state.rightPage)
    }

    @Test
    fun `翻页夹取首页末页边界`() {
        var state = CompareScrollState.initial(leftCount = 1, rightCount = 1)
        // 单列只有一页：前后都不可翻，页码恒 0。
        assertFalse(state.canTurn(ColumnSide.Left, PageDirection.Next))
        assertFalse(state.canTurn(ColumnSide.Right, PageDirection.Prev))
        state = state.turn(ColumnSide.Left, PageDirection.Next)
        assertEquals(0, state.leftPage)

        val two = CompareScrollState.initial(leftCount = 2, rightCount = 2)
        var atLast = two.turn(ColumnSide.Right, PageDirection.Next)
        assertTrue(atLast.canTurn(ColumnSide.Right, PageDirection.Prev))
        assertFalse(atLast.canTurn(ColumnSide.Right, PageDirection.Next))
        atLast = atLast.turn(ColumnSide.Right, PageDirection.Next)
        assertEquals(1, atLast.rightPage)
    }

    @Test
    fun `无内容两侧页码固定零且不可翻`() {
        val empty = CompareScrollState.initial(leftCount = 0, rightCount = 0)
        assertFalse(empty.canTurn(ColumnSide.Left, PageDirection.Next))
        assertFalse(empty.canTurn(ColumnSide.Right, PageDirection.Next))
        val turned = empty.turn(ColumnSide.Left, PageDirection.Next)
        assertEquals(0, turned.leftPage)
        assertEquals(0, turned.rightPage)
    }
}
