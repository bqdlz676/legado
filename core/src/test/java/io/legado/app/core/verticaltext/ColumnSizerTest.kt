package io.legado.app.core.verticaltext

import io.legado.app.core.verticaltext.column.ColumnFallback
import io.legado.app.core.verticaltext.column.ColumnMargin
import io.legado.app.core.verticaltext.column.ColumnPlan
import io.legado.app.core.verticaltext.column.ColumnSizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * column 子包几何规则验收：列数下限、列宽取整、gap 夹紧、边距不改列数、非法回单列。
 */
class ColumnSizerTest {

    @Test
    fun `列数至少为1且列宽为可用宽除以列数向下取整`() {
        val plan = ColumnSizer.plan(width = 100, glyphSize = 24f)
        assertTrue("列数至少 1", plan.columns >= 1)
        assertEquals("列宽 = 100 / 列数 向下取整", 100 / plan.columns, plan.columnWidth)
    }

    @Test
    fun `gapRatio 上超出1时夹紧为1`() {
        val plan = ColumnSizer.plan(width = 100, glyphSize = 24f, gapRatio = 1.5f)
        assertEquals("夹紧后 gap 占满列宽", plan.columnWidth, plan.columnGap)
    }

    @Test
    fun `gapRatio 下低于0时夹紧为0`() {
        val plan = ColumnSizer.plan(width = 100, glyphSize = 24f, gapRatio = -0.5f)
        assertEquals("夹紧后间距为 0", 0, plan.columnGap)
    }

    @Test
    fun `默认 gapRatio 为0点2且间距非负`() {
        val plan = ColumnSizer.plan(width = 100, glyphSize = 24f)
        assertTrue("间距非负", plan.columnGap >= 0)
        assertEquals("0.2 × 列宽四舍五入", 5, plan.columnGap)
    }

    @Test
    fun `窄宽度下列数仍至少1且列宽非负`() {
        val plan = ColumnSizer.plan(width = 3, glyphSize = 24f)
        assertTrue("窄宽列数至少 1", plan.columns >= 1)
        assertTrue("窄宽列宽非负", plan.columnWidth >= 0)
    }

    @Test
    fun `宽度为0时退化为单列`() {
        val plan = ColumnSizer.plan(width = 0, glyphSize = 24f)
        assertEquals("零宽单列", 1, plan.columns)
        assertEquals("零宽列宽 0", 0, plan.columnWidth)
    }

    @Test
    fun `字形尺寸原样保留`() {
        val plan = ColumnSizer.plan(width = 100, glyphSize = 24f)
        assertEquals("glyphSize 保留", 24f, plan.glyphSize, 0f)
    }

    @Test
    fun `边距裁剪不改变列数且收窄列宽`() {
        val plan = ColumnPlan(columns = 4, columnGap = 5, glyphSize = 24f, columnWidth = 25)
        val inset = ColumnMargin.inset(plan, marginRatio = 0.08f)
        assertEquals("边距后列数不变", 4, inset.columns)
        assertEquals("左右各扣 8% 后列宽", 21, inset.columnWidth)
    }

    @Test
    fun `边距比例为0时列宽不变`() {
        val plan = ColumnPlan(columns = 2, columnGap = 2, glyphSize = 24f, columnWidth = 40)
        val inset = ColumnMargin.inset(plan, marginRatio = 0f)
        assertEquals("零边距列宽不变", 40, inset.columnWidth)
    }

    @Test
    fun `列数非法回退单列且列宽至少1`() {
        val fallback = ColumnFallback.ensure(ColumnPlan(columns = 0, columnGap = 0, glyphSize = 24f, columnWidth = 0))
        assertEquals("回退单列", 1, fallback.columns)
        assertTrue("回退列宽至少 1", fallback.columnWidth >= 1)
    }

    @Test
    fun `字形尺寸非法时使用最小可读尺寸`() {
        val fallback = ColumnFallback.ensure(ColumnPlan(columns = -1, columnGap = 3, glyphSize = -1f, columnWidth = 10))
        assertEquals("兜底字形尺寸", 12f, fallback.glyphSize, 0f)
        assertEquals("兜底间距归零", 0, fallback.columnGap)
    }
}
