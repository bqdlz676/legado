package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HorizontalPaginationBudget] 横排版心预算与图文混排分页单测（纯 JVM）。
 *
 * 基线口径：18px 单倍行距一字一格、版心 20×20 格 → 每页 20 行、每行 20 字；数值按
 * `行高格 = 字号 / 18 × 行距`、`行数 = ceil(字数 / 行宽)` 现场复算，每条标注改坏推演。
 */
class HorizontalPaginationBudgetTest {

    /** 基线规格：版心 20×20 格、18px、单倍行距、无段间距、无标点省格。 */
    private fun spec(
        width: Int = 20,
        height: Int = 20,
        fontSize: Float = 18f,
        ratio: Float = 1.0f,
        gap: Float = 0f,
        saved: Float = 0f,
        content: List<ContentBlock>,
    ) = HorizontalPageSpec(
        contentWidthCells = width,
        contentHeightCells = height,
        fontSizePx = fontSize,
        lineSpacingRatio = ratio,
        paragraphGapCells = gap,
        punctuationSavedCells = saved,
        content = content,
    )

    /** 单段段落块的便捷构造。 */
    private fun para(text: String): ContentBlock = ContentBlock.Paragraph(text)

    /** 插图块的便捷构造。 */
    private fun figure(
        width: Float,
        height: Float,
        wrap: ImageWrap = ImageWrap.FullWidth,
    ): ContentBlock = ContentBlock.Figure(InlineImage(width, height, wrap))

    @Test
    fun `标准页两段各一行全部落一页切点落在块尾`() {
        // 红点：行宽 / 行高容量公式改错（版心高未扣、字号锚点漂移），两段被折成两页，pages=2 断言会红。
        val result = HorizontalPaginationBudget.plan(
            spec(content = listOf(para("字".repeat(20)), para("字".repeat(20)))),
        )
        assertTrue(result is HorizontalPaginationResult.Paged)
        val paged = result as HorizontalPaginationResult.Paged
        assertEquals(1, paged.pages)
        assertEquals(listOf(2), paged.breaks)
    }

    @Test
    fun `通栏图首页剩余高度放不下整图移到下页`() {
        // 红点：通栏图未按整行带扣减高度（挤进首页半带），首页判可容而不出翻页，pages=1 断言会红。
        val result = HorizontalPaginationBudget.plan(spec(content = listOf(
            para("字".repeat(200)), // 10 行
            figure(10f, 12f),       // 通栏图占 12 行
            para("字".repeat(20)),  // 1 行
        )))
        val paged = result as HorizontalPaginationResult.Paged
        assertEquals(2, paged.pages)
        assertEquals(listOf(1, 3), paged.breaks)
    }

    @Test
    fun `左绕排图激活窄栏文字在图右侧并排`() {
        // 红点：绕排图未收窄行宽（按整行宽估段），30 字在 12 字窄栏应为 3 行；误按 20 字宽估成 2 行会被折页。
        val result = HorizontalPaginationBudget.plan(spec(content = listOf(
            figure(8f, 5f, ImageWrap.WrapLeft), para("字".repeat(30)),
        )))
        assertTrue(result is HorizontalPaginationResult.Paged)
        val paged = result as HorizontalPaginationResult.Paged
        assertEquals(1, paged.pages)
        assertEquals(listOf(2), paged.breaks)
    }

    @Test
    fun `右绕排图激活窄栏文字在图左侧并排`() {
        // 红点：右绕与左绕走了不同分支（右绕未算窄栏行宽），右绕页被折到第二页，pages=2 断言会红。
        val result = HorizontalPaginationBudget.plan(spec(content = listOf(
            figure(8f, 5f, ImageWrap.WrapRight), para("字".repeat(30)),
        )))
        assertTrue(result is HorizontalPaginationResult.Paged)
        val paged = result as HorizontalPaginationResult.Paged
        assertEquals(1, paged.pages)
        assertEquals(listOf(2), paged.breaks)
    }

    @Test
    fun `图片超整页按最大边等比缩放到可容仍分页`() {
        // 红点：超页图未走缩放分支（直接判不可解），结果落 Unresolvable 而非 Paged，断言会红。
        val result = HorizontalPaginationBudget.plan(spec(content = listOf(figure(30f, 30f))))
        assertTrue(result is HorizontalPaginationResult.Paged)
        val paged = result as HorizontalPaginationResult.Paged
        assertEquals(1, paged.pages)
        assertEquals(listOf(1), paged.breaks)
    }

    @Test
    fun `绕排侧宽度不足一行不可解并带块下标`() {
        // 红点：窄栏宽度未做一行下限拦截（把 0 字宽栏当合法通栏排），结果落 Paged 而非 Unresolvable。
        val result = HorizontalPaginationBudget.plan(
            spec(content = listOf(figure(19.5f, 5f, ImageWrap.WrapLeft))),
        )
        assertTrue(result is HorizontalPaginationResult.Unresolvable)
        val unresolvable = result as HorizontalPaginationResult.Unresolvable
        assertEquals(0, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("绕排"))
    }

    @Test
    fun `孤行控制跨页拆分次页保留至少两行`() {
        // 红点：寡行规则未生效（次页只剩 1 行仍放行）；本测试锁拆分切点落在段下标、页序列表为 [0,1]。
        val result = HorizontalPaginationBudget.plan(
            spec(height = 2, content = listOf(para("字".repeat(42)))),
        )
        val paged = result as HorizontalPaginationResult.Paged
        assertEquals(2, paged.pages)
        assertEquals(listOf(0, 1), paged.breaks)
    }

    @Test
    fun `段间距占行把第二段挤出首页`() {
        // 红点：段间距未折算成行高进预算（两段各 1 行在 2 行页内直接挤一页），pages=1 断言会红。
        val result = HorizontalPaginationBudget.plan(spec(
            height = 2, gap = 1f,
            content = listOf(para("字".repeat(20)), para("字".repeat(20))),
        ))
        val paged = result as HorizontalPaginationResult.Paged
        assertEquals(2, paged.pages)
        assertEquals(listOf(1, 2), paged.breaks)
    }

    @Test
    fun `版心宽为零不可解`() {
        val result = HorizontalPaginationBudget.plan(
            spec(width = 0, content = listOf(para("字".repeat(10)))),
        )
        val unresolvable = result as HorizontalPaginationResult.Unresolvable
        assertEquals(-1, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("版心宽"))
    }

    @Test
    fun `字号为零不可解`() {
        val result = HorizontalPaginationBudget.plan(
            spec(fontSize = 0f, content = listOf(para("字".repeat(10)))),
        )
        val unresolvable = result as HorizontalPaginationResult.Unresolvable
        assertEquals(-1, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("字号"))
    }

    @Test
    fun `负段间距不可解`() {
        val result = HorizontalPaginationBudget.plan(
            spec(gap = -1f, content = listOf(para("字".repeat(10)))),
        )
        val unresolvable = result as HorizontalPaginationResult.Unresolvable
        assertEquals(-1, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("段间距"))
    }

    @Test
    fun `空正文数据不足不兜底分页`() {
        val result = HorizontalPaginationBudget.plan(spec(content = emptyList()))
        assertTrue(result is HorizontalPaginationResult.InsufficientData)
        val insufficient = result as HorizontalPaginationResult.InsufficientData
        assertTrue(insufficient.reason.isNotEmpty())
    }

    @Test
    fun `标点挤压省格覆盖缺口挤压回本页记挤压态`() {
        // 红点：省格池未折算成可多排行数（只按自然容量折页），两段 4 行在 2 行页被拆两页，落 Paged 而非 Squeezed。
        val result = HorizontalPaginationBudget.plan(spec(
            height = 2, saved = 40f,
            content = listOf(para("字".repeat(40)), para("字".repeat(21))),
        ))
        assertTrue(result is HorizontalPaginationResult.Squeezed)
        val squeezed = result as HorizontalPaginationResult.Squeezed
        assertEquals(1, squeezed.pages)
        assertTrue(squeezed.reason.contains("挤压"))
    }

    @Test
    fun `同规格两次求解结果一致确定性`() {
        val content = listOf(
            para("字".repeat(40)), figure(10f, 8f), para("字".repeat(20)),
        )
        val first = HorizontalPaginationBudget.plan(spec(content = content))
        val second = HorizontalPaginationBudget.plan(spec(content = content))
        val firstPaged = first as HorizontalPaginationResult.Paged
        val secondPaged = second as HorizontalPaginationResult.Paged
        assertEquals(firstPaged.pages, secondPaged.pages)
        assertEquals(firstPaged.breaks, secondPaged.breaks)
    }

    @Test
    fun `图片大于整页且缩放低于可读下限不可解`() {
        // 红点：超页图在缩放比低于下限仍强行缩图落 Paged，可读性事故被静默放行；应判 Unresolvable。
        val result = HorizontalPaginationBudget.plan(
            spec(content = listOf(figure(100f, 100f))),
        )
        assertTrue(result is HorizontalPaginationResult.Unresolvable)
        val unresolvable = result as HorizontalPaginationResult.Unresolvable
        assertEquals(0, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("大于整页"))
    }

    @Test
    fun `段落全为空白且无插图数据不足`() {
        val result = HorizontalPaginationBudget.plan(
            spec(content = listOf(para("   "), para("\n\t"))),
        )
        assertTrue(result is HorizontalPaginationResult.InsufficientData)
        val insufficient = result as HorizontalPaginationResult.InsufficientData
        assertTrue(insufficient.reason.contains("空白"))
    }
}
