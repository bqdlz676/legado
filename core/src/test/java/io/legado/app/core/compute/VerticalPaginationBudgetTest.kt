package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VerticalPaginationBudget] 竖排列高预算与分页决策单测（纯 JVM）。
 *
 * 断言回源生产件 KDoc 口径：基准字号 18px 单倍行距一字一格、行距压缩下限 0.85、
 * 插图按序落页、悬挂省格由 W14 汇总传入；数值按 `格数 = (列高 - 留白) / (字号/基准 × 行距)`
 * 现场复算，每条标注改坏推演。
 */
class VerticalPaginationBudgetTest {

    /** 基线规格：双列、列高 20 格、18px、单倍行距、留白 2 格 → 单列 18 格、每页 36 字。 */
    private fun spec(
        columns: Int = 2,
        colHeight: Int = 20,
        fontSize: Float = 18f,
        ratio: Float = 1.0f,
        header: Float = 2f,
        hanging: Float = 0f,
        images: List<Float> = emptyList(),
    ) = VerticalPageSpec(
        columnsPerPage = columns,
        columnHeightCells = colHeight,
        fontSizePx = fontSize,
        lineSpacingRatio = ratio,
        headerFooterCells = header,
        hangingSavedCells = hanging,
        imageOccupiedCells = images,
    )

    @Test
    fun `标准页双列自然容量三十六字分两页切点首尾相接`() {
        // 红点：容量公式改错（留白未扣 / 字号锚点漂移），36 字每页与切点 36、60 断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(60), spec())
        assertTrue(result is VerticalPaginationResult.Paged)
        val paged = result as VerticalPaginationResult.Paged
        assertEquals(2, paged.pages)
        assertEquals(listOf(36, 60), paged.breaks)
    }

    @Test
    fun `窄屏单列每页十八字六十词分四页`() {
        // 红点：列数未进容量公式（双列口径漏改），单列仍出 36 字每页，切点 18/36/54/60 断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(60), spec(columns = 1))
        val paged = result as VerticalPaginationResult.Paged
        assertEquals(4, paged.pages)
        assertEquals(listOf(18, 36, 54, 60), paged.breaks)
    }

    @Test
    fun `大字号单字占一格半每页二十四字六十词分三页`() {
        // 红点：字号未折算进占格（大字号仍按一字一格），页数与首切点 24 断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(60), spec(fontSize = 27f))
        val paged = result as VerticalPaginationResult.Paged
        assertEquals(3, paged.pages)
        assertEquals(listOf(24, 48, 60), paged.breaks)
    }

    @Test
    fun `插图占六格首页扣减后装三十字次页装满`() {
        // 红点：插图占格未从页容量扣减，首页仍出 36 字，切点 30 断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(60), spec(images = listOf(6f)))
        val paged = result as VerticalPaginationResult.Paged
        assertEquals(2, paged.pages)
        assertEquals(listOf(30, 60), paged.breaks)
    }

    @Test
    fun `悬挂标点省格补足缺口挤压回本页记挤压页`() {
        // 红点：悬挂省格池未参与救援（只吃行距池），45 字缺口 9 格救不回而折页，Squeezed 断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(45), spec(hanging = 3f))
        assertTrue(result is VerticalPaginationResult.Squeezed)
        val squeezed = result as VerticalPaginationResult.Squeezed
        assertEquals(1, squeezed.pages)
        assertEquals(listOf(0), squeezed.squeezedAt)
    }

    @Test
    fun `行距压缩池覆盖缺口挤压生效`() {
        // 红点：行距压缩池未按 1/0.85 上限折算，39 字在 26 字每页下救不回而折两页，Squeezed 断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(39), spec(ratio = 1.3f))
        val squeezed = result as VerticalPaginationResult.Squeezed
        assertEquals(1, squeezed.pages)
        assertEquals(listOf(0), squeezed.squeezedAt)
    }

    @Test
    fun `插图比整列还高不可解并带插图序号`() {
        // 红点：超列插图未拦截（按占格扣减硬排），结果落 Paged 而非 Unresolvable，断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(20), spec(images = listOf(25f)))
        assertTrue(result is VerticalPaginationResult.Unresolvable)
        val unresolvable = result as VerticalPaginationResult.Unresolvable
        assertEquals(0, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("超过单列可用高"))
    }

    @Test
    fun `列高为零不可解`() {
        val result = VerticalPaginationBudget.plan("字".repeat(10), spec(colHeight = 0))
        val unresolvable = result as VerticalPaginationResult.Unresolvable
        assertEquals(-1, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("列高"))
    }

    @Test
    fun `列数为零不可解`() {
        val result = VerticalPaginationBudget.plan("字".repeat(10), spec(columns = 0))
        val unresolvable = result as VerticalPaginationResult.Unresolvable
        assertEquals(-1, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("列数"))
    }

    @Test
    fun `字号为零不可解`() {
        val result = VerticalPaginationBudget.plan("字".repeat(10), spec(fontSize = 0f))
        val unresolvable = result as VerticalPaginationResult.Unresolvable
        assertEquals(-1, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("字号"))
    }

    @Test
    fun `负页眉页脚留白不可解`() {
        val result = VerticalPaginationBudget.plan("字".repeat(10), spec(header = -3f))
        val unresolvable = result as VerticalPaginationResult.Unresolvable
        assertEquals(-1, unresolvable.offset)
        assertTrue(unresolvable.reason.contains("留白"))
    }

    @Test
    fun `末页不满容量切点落在正文长度`() {
        // 红点：末页被强行凑满或漏排，末切点不等于 50、末页字数 14 断言会红。
        val result = VerticalPaginationBudget.plan("字".repeat(50), spec())
        val paged = result as VerticalPaginationResult.Paged
        assertEquals(2, paged.pages)
        assertEquals(listOf(36, 50), paged.breaks)
        assertEquals(14, paged.breaks[1] - paged.breaks[0])
    }

    @Test
    fun `同规格两次求解结果一致确定性`() {
        val first = VerticalPaginationBudget.plan("字".repeat(60), spec())
        val second = VerticalPaginationBudget.plan("字".repeat(60), spec())
        val firstPaged = first as VerticalPaginationResult.Paged
        val secondPaged = second as VerticalPaginationResult.Paged
        assertEquals(firstPaged.pages, secondPaged.pages)
        assertEquals(firstPaged.breaks, secondPaged.breaks)
    }

    @Test
    fun `空正文数据不足不兜底分页`() {
        val result = VerticalPaginationBudget.plan("", spec())
        assertTrue(result is VerticalPaginationResult.InsufficientData)
        val insufficient = result as VerticalPaginationResult.InsufficientData
        assertTrue(insufficient.reason.isNotEmpty())
    }

    @Test
    fun `行距系数非正数据不足`() {
        val result = VerticalPaginationBudget.plan("字".repeat(10), spec(ratio = 0f))
        val insufficient = result as VerticalPaginationResult.InsufficientData
        assertTrue(insufficient.reason.contains("行距系数"))
    }

    @Test
    fun `悬挂省格为负数据不足`() {
        val result = VerticalPaginationBudget.plan("字".repeat(10), spec(hanging = -1f))
        val insufficient = result as VerticalPaginationResult.InsufficientData
        assertTrue(insufficient.reason.contains("悬挂"))
    }
}
