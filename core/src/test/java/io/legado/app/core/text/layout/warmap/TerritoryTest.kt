package io.legado.app.core.text.layout.warmap

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 势力范围点包含单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩：点在多边形内 / 外判定正确，含自交多边形奇偶规则；
 * 附：点数 <3 判 degenerate。
 */
class TerritoryTest {

    private val square = listOf(
        WarPoint(0.0, 0.0),
        WarPoint(10.0, 0.0),
        WarPoint(10.0, 10.0),
        WarPoint(0.0, 10.0),
    )

    /** 凸多边形：形心在内，外侧点在外。 */
    @Test
    fun `凸多边形内与外判定正确`() {
        assertTrue(Territory.contains(square, 5.0, 5.0).inside)
        assertFalse(Territory.contains(square, 15.0, 5.0).inside)
        assertFalse(Territory.contains(square, 5.0, -3.0).inside)
    }

    /** 自交蝴蝶结多边形：按奇偶规则，两个叶瓣内、瓣外空区在外。 */
    @Test
    fun `自交多边形按奇偶规则归属`() {
        val bowtie = listOf(
            WarPoint(0.0, 0.0),
            WarPoint(10.0, 10.0),
            WarPoint(0.0, 10.0),
            WarPoint(10.0, 0.0),
        )
        // 上叶瓣、下叶瓣各算在内。
        assertTrue(Territory.contains(bowtie, 3.0, 8.0).inside)
        assertTrue(Territory.contains(bowtie, 3.0, 2.0).inside)
        // 瓣外两侧为外。
        assertFalse(Territory.contains(bowtie, 11.0, 5.0).inside)
        assertFalse(Territory.contains(bowtie, -1.0, 5.0).inside)
    }

    /** 点数 <3：不构成有效范围，返 false 并标 degenerate。 */
    @Test
    fun `退化多边形返 false 标 degenerate`() {
        val two = Territory.contains(listOf(WarPoint(0.0, 0.0), WarPoint(1.0, 1.0)), 0.5, 0.5)
        assertTrue(two.degenerate)
        assertFalse(two.inside)

        val empty = Territory.contains(emptyList(), 0.0, 0.0)
        assertTrue(empty.degenerate)
        assertFalse(empty.inside)
    }
}
