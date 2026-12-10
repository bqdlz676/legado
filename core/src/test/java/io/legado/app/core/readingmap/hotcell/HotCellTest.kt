package io.legado.app.core.readingmap.hotcell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hotcell 子包单测：落格累加、重复叠加、越界 / 非法样本留痕、边界坐标与空输入兜底。
 * 纯 JVM；只写不跑，编译留待云端 CI。坐标折算为整数下标，无浮点等值比较；
 * 若后续引入浮点输出，断言侧用 1e-9 容差。
 */
class HotCellTest {

    private val shape = CellShape(4, 3)

    @Test
    fun `合法采样落格入桶`() {
        val map = CellAccumulator.accumulate(shape, listOf(CellPoint(0.2, 0.3, 120L, 1000L)))
        assertEquals(1, map.buckets.size)
        assertEquals(0, map.dropped.size)
        val b = map.buckets.first()
        assertEquals(0, b.col)            // 0.2*4=0.8 向下取整 → 0
        assertEquals(0, b.row)            // 0.3*3=0.9 向下取整 → 0
        assertEquals(1, b.count)
        assertEquals(120L, b.totalWeight)
        assertEquals(1000L, b.lastMs)
    }

    @Test
    fun `同格重复采样累加不取最大`() {
        val map = CellAccumulator.accumulate(shape, listOf(
            CellPoint(0.2, 0.3, 120L, 1000L),
            CellPoint(0.23, 0.32, 80L, 2000L),
            CellPoint(0.22, 0.31, 50L, 1500L),
        ))
        // 点2 (0.25,0.35) 折算 col1/row1 落另一格，共两格；首格 (0,0) 由点1、点3 累加。
        assertEquals(2, map.buckets.size)
        val b = map.buckets.first()
        assertEquals(2, b.count)
        assertEquals(170L, b.totalWeight)
        assertEquals(1500L, b.lastMs)     // 取最近时间戳，不取权重最大者
    }

    @Test
    fun `不同坐标分落不同格`() {
        val map = CellAccumulator.accumulate(shape, listOf(
            CellPoint(0.1, 0.1, 10L, 1L),
            CellPoint(0.9, 0.9, 20L, 2L),
        ))
        assertEquals(2, map.buckets.size)
        assertEquals(0, map.buckets[0].col)
        assertEquals(3, map.buckets[1].col)
    }

    @Test
    fun `横向越界样本丢弃留痕 OOB`() {
        val map = CellAccumulator.accumulate(shape, listOf(CellPoint(1.2, 0.5, 10L, 1L)))
        assertTrue(map.buckets.isEmpty())
        assertEquals(1, map.dropped.size)
        assertEquals(CellAccumulator.REASON_OOB, map.dropped.first().reason)
    }

    @Test
    fun `纵向越界与负值坐标留痕`() {
        val map = CellAccumulator.accumulate(shape, listOf(
            CellPoint(0.5, -0.1, 10L, 1L),
            CellPoint(0.5, 1.1, 10L, 1L),
        ))
        assertEquals(2, map.dropped.size)
        assertTrue(map.dropped.all { it.reason == CellAccumulator.REASON_OOB })
    }

    @Test
    fun `非有限坐标留痕 NOT_FINITE`() {
        val map = CellAccumulator.accumulate(shape, listOf(
            CellPoint(Double.NaN, 0.5, 10L, 1L),
            CellPoint(0.5, Double.POSITIVE_INFINITY, 10L, 1L),
        ))
        assertEquals(2, map.dropped.size)
        assertTrue(map.dropped.all { it.reason == CellAccumulator.REASON_NOT_FINITE })
    }

    @Test
    fun `负权重留痕 NEG_WEIGHT 且不归零入库`() {
        val map = CellAccumulator.accumulate(shape, listOf(CellPoint(0.5, 0.5, -5L, 1L)))
        assertTrue(map.buckets.isEmpty())
        assertEquals(CellAccumulator.REASON_NEG_WEIGHT, map.dropped.first().reason)
    }

    @Test
    fun `负时间戳留痕 NEG_MS`() {
        val map = CellAccumulator.accumulate(shape, listOf(CellPoint(0.5, 0.5, 5L, -1L)))
        assertEquals(1, map.dropped.size)
        assertEquals(CellAccumulator.REASON_NEG_MS, map.dropped.first().reason)
    }

    @Test
    fun `边缘闭区间坐标合法落格`() {
        val map = CellAccumulator.accumulate(shape, listOf(
            CellPoint(0.0, 0.0, 1L, 1L),
            CellPoint(1.0, 1.0, 2L, 2L),
        ))
        assertEquals(2, map.buckets.size)
        assertEquals(0, map.buckets[0].col)
        assertEquals(0, map.buckets[0].row)
        assertEquals(3, map.buckets[1].col)
        assertEquals(2, map.buckets[1].row)
    }

    @Test
    fun `零权重采样合法计数累加`() {
        val map = CellAccumulator.accumulate(shape, listOf(CellPoint(0.5, 0.5, 0L, 1L)))
        assertEquals(1, map.buckets.first().count)
        assertEquals(0L, map.buckets.first().totalWeight)
    }

    @Test
    fun `空输入双表皆空`() {
        val map = CellAccumulator.accumulate(shape, emptyList())
        assertTrue(map.buckets.isEmpty())
        assertTrue(map.dropped.isEmpty())
    }

    @Test
    fun `形状几何折算与默认尺寸`() {
        assertEquals(4, CellShape(4, 3).cols)
        assertEquals(3, CellShape(4, 3).rows)
        assertEquals(8, CellShape.DEFAULT.cols)
        assertEquals(12, CellShape.DEFAULT.rows)
        assertNull(CellShape(4, 3).cellOf(0.5, 1.5))
    }
}
