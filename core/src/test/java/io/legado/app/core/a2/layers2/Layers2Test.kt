package io.legado.app.core.a2.layers2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * layers2 三件（Order / Hit / LayersStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：次序按 z 升序、同 z 稳定保序；命中自顶向下取首个非透明层，
 * 全透明或空清单标 empty；画像收口层数/tie/empty 计数与平均 z。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Layers2Test {

    /** 正常：次序按 z 升序排列。 */
    @Test
    fun sortAscendingByZ() {
        val nodes = listOf(
            LayerNode("b", 2),
            LayerNode("a", 1),
            LayerNode("c", 3),
        )
        val sorted = Order.sort(nodes)
        assertEquals(listOf("a", "b", "c"), sorted.map { it.id })
    }

    /** 边界：同 z 保持输入先后，不按 id 二次打乱（稳定排序）。 */
    @Test
    fun sameZKeepsInputOrder() {
        val nodes = listOf(
            LayerNode("x", 2),
            LayerNode("y", 2),
            LayerNode("z", 1),
        )
        val sorted = Order.sort(nodes)
        assertEquals(listOf("z", "x", "y"), sorted.map { it.id })
    }

    /** 正常：乱序输入一次性排到升序位。 */
    @Test
    fun mixedInputFullyOrdered() {
        val nodes = listOf(
            LayerNode("d", 4),
            LayerNode("a", 1),
            LayerNode("c", 3),
            LayerNode("b", 2),
        )
        assertEquals(listOf("a", "b", "c", "d"), Order.sort(nodes).map { it.id })
    }

    /** 边界：空清单排序返空表，不抛异常。 */
    @Test
    fun emptySortReturnsEmpty() {
        assertTrue(Order.sort(emptyList()).isEmpty())
    }

    /** 正常：自顶向下，z 大者且非透明先被命中。 */
    @Test
    fun topmostOpaqueWins() {
        val nodes = listOf(
            HitNode("low", 5, opaque = true),
            HitNode("high", 10, opaque = true),
        )
        val result = Hit.firstOpaque(nodes)
        assertTrue(result.hit)
        assertFalse(result.empty)
        assertEquals("high", result.layer?.id)
    }

    /** 穿透：上层透明不承接，命中落到下层非透明层。 */
    @Test
    fun transparentTopLayerIsPierced() {
        val nodes = listOf(
            HitNode("low", 5, opaque = true),
            HitNode("high", 10, opaque = false),
        )
        val result = Hit.firstOpaque(nodes)
        assertTrue(result.hit)
        assertEquals("low", result.layer?.id)
    }

    /** 非法边界：全部透明，标 empty，hit=false 且不返回透明层。 */
    @Test
    fun allTransparentMarksEmpty() {
        val nodes = listOf(
            HitNode("a", 5, opaque = false),
            HitNode("b", 3, opaque = false),
        )
        val result = Hit.firstOpaque(nodes)
        assertFalse(result.hit)
        assertTrue(result.empty)
        assertNull(result.layer)
    }

    /** 边界：空清单同样标 empty，不凭空造层。 */
    @Test
    fun emptyListMarksEmpty() {
        val result = Hit.firstOpaque(emptyList())
        assertFalse(result.hit)
        assertTrue(result.empty)
        assertNull(result.layer)
    }

    /** 边界：同 z 按输入先后考察，先列出的非透明层先被命中。 */
    @Test
    fun sameZPrefersListedFirst() {
        val nodes = listOf(
            HitNode("first", 5, opaque = true),
            HitNode("second", 5, opaque = true),
        )
        val result = Hit.firstOpaque(nodes)
        assertEquals("first", result.layer?.id)
    }

    /** 正常：画像收口层次总数。 */
    @Test
    fun statsCountLayers() {
        val nodes = listOf(
            LayerNode("a", 1),
            LayerNode("b", 2),
            LayerNode("c", 3),
        )
        val stats = LayersStatsBuilder.build(nodes, emptyList())
        assertEquals(3, stats.layers)
    }

    /** 正常：同 z 组内每一层都计入 tie，独 z 层不计。 */
    @Test
    fun statsCountTiesInSharedZGroups() {
        val nodes = listOf(
            LayerNode("a", 1),
            LayerNode("b", 1),
            LayerNode("c", 2),
        )
        val stats = LayersStatsBuilder.build(nodes, emptyList())
        assertEquals(2, stats.ties)
    }

    /** 正常：平均 z 按全部层次摊算。 */
    @Test
    fun statsAverageZ() {
        val nodes = listOf(
            LayerNode("a", 1),
            LayerNode("b", 1),
            LayerNode("c", 2),
        )
        val stats = LayersStatsBuilder.build(nodes, emptyList())
        assertEquals(4.0 / 3.0, stats.averageZ, 1e-9)
    }

    /** 正常：全透明命中次数计入 emptyHits 账。 */
    @Test
    fun statsCountEmptyHits() {
        val hits = listOf(
            Hit.firstOpaque(listOf(HitNode("a", 1, opaque = true))),
            Hit.firstOpaque(emptyList()),
            Hit.firstOpaque(listOf(HitNode("b", 2, opaque = false))),
        )
        val stats = LayersStatsBuilder.build(emptyList(), hits)
        assertEquals(2, stats.emptyHits)
    }

    /** 边界：空清单画像归零，平均 z 不除零。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        val stats = LayersStatsBuilder.build(emptyList(), emptyList())
        assertEquals(LayersStats.Empty, stats)
        assertEquals(0.0, stats.averageZ, 1e-9)
    }
}
