package io.legado.app.core.compute

import io.legado.app.core.compute.NumericAggregates.mergeIntervals
import io.legado.app.core.compute.NumericAggregates.normalizeProgress
import io.legado.app.core.compute.TimeInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NumericAggregates] 区间合并 / 进度归一单测（纯 JVM）。
 *
 * 断言回源生产件 KDoc：相接也合并、倒置区间交换归一、NaN 与退化区间兜底 0、越界夹紧；
 * 每条标注改坏推演。
 */
class NumericAggregatesTest {

    @Test
    fun `正常路径重叠区间合并为一条`() {
        // 红点：合并条件漏掉重叠（只判相接），[1,6] 断言会红。
        val merged = mergeIntervals(
            listOf(TimeInterval(1, 3), TimeInterval(2, 6), TimeInterval(8, 10)),
        )
        assertEquals(listOf(TimeInterval(1, 6), TimeInterval(8, 10)), merged)
    }

    @Test
    fun `边界一空区间列表返回空列表`() {
        // 红点：空列表兜底成单条空区间，isEmpty 断言会红。
        assertTrue(mergeIntervals(emptyList()).isEmpty())
    }

    @Test
    fun `边界二起止倒置区间由工厂交换归一`() {
        // 红点：工厂未交换、合并按原始起点排序，[1,5] 断言会红。
        val merged = mergeIntervals(listOf(TimeInterval.of(5, 1), TimeInterval(3, 4)))
        assertEquals(listOf(TimeInterval(1, 5)), merged)
    }

    @Test
    fun `边界三首尾相接区间合并为一条`() {
        // 红点：相接按不重叠处理保留两条，size 断言会红。
        val merged = mergeIntervals(listOf(TimeInterval(1, 2), TimeInterval(2, 4)))
        assertEquals(listOf(TimeInterval(1, 4)), merged)
    }

    @Test
    fun `反例必失败不重叠区间保持分开`() {
        // 反例：若合并口径放宽成「邻近即合并」，[1,2] 与 [4,5] 被并成一条，本用例红。
        val merged = mergeIntervals(listOf(TimeInterval(1, 2), TimeInterval(4, 5)))
        assertEquals(2, merged.size)
        assertEquals(TimeInterval(1, 2), merged[0])
        assertEquals(TimeInterval(4, 5), merged[1])
    }

    @Test
    fun `进度正常区间归一到中点`() {
        // 红点：归一化分子 / 分母写反，0.5 断言会红。
        assertEquals(0.5f, normalizeProgress(50f, 0f, 100f), 0.0001f)
    }

    @Test
    fun `进度低于下限夹取为零高于上限夹取为一`() {
        // 红点：越界未夹紧穿出 [0,1]，两端断言会红。
        assertEquals(0f, normalizeProgress(-10f, 0f, 100f), 0.0001f)
        assertEquals(1f, normalizeProgress(120f, 0f, 100f), 0.0001f)
    }

    @Test
    fun `进度退化区间与 NaN 兜底为零`() {
        // 红点：max<=min 走除零、或 NaN 传播给视觉侧，0f 断言会红。
        assertEquals(0f, normalizeProgress(5f, 10f, 10f), 0.0001f)
        assertEquals(0f, normalizeProgress(Float.NaN, 0f, 100f), 0.0001f)
        assertEquals(0f, normalizeProgress(50f, Float.NaN, 100f), 0.0001f)
    }
}
