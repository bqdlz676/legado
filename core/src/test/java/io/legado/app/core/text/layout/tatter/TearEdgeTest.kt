package io.legado.app.core.text.layout.tatter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 撕裂边单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑥采样数 <2 钳到 2 标 clamped；⑦抖动幅度 0 退化直线标 flat。
 * 夹具沿边长 300，撕裂深度 30。
 */
class TearEdgeTest {

    private fun spec(depth: Double = 30.0) =
        WearSpec.of(holeCount = 0, holeRadiusPx = 0.0, tearDepthPx = depth, cornerCutPx = 0.0, 300.0, 480.0)

    // ⑥ samples <2 钳到 2 并标 clamped；正常采样数不标。
    @Test
    fun `samples below two clamped to two`() {
        val zero = TearEdge.edge(spec(), TearSide.TOP, 300.0, samples = 0, seed = 3L)
        assertEquals(2, zero.points.size)
        assertTrue(zero.clamped)
        assertFalse(zero.flat)

        val one = TearEdge.edge(spec(), TearSide.TOP, 300.0, samples = 1, seed = 3L)
        assertEquals(2, one.points.size)
        assertTrue(one.clamped)

        val normal = TearEdge.edge(spec(), TearSide.TOP, 300.0, samples = 5, seed = 3L)
        assertEquals(5, normal.points.size)
        assertFalse(normal.clamped)
    }

    // ⑦ 抖动幅度 0：退化为直线标 flat，法向偏移全 0，沿边坐标均匀。
    @Test
    fun `zero depth degrades to straight line flagged flat`() {
        val edge = TearEdge.edge(spec(depth = 0.0), TearSide.TOP, 300.0, samples = 5, seed = 9L)
        assertTrue(edge.flat)
        assertFalse(edge.clamped)

        edge.points.forEach { p -> assertEquals(0.0, p.y, 1e-9) }
        assertEquals(0.0, edge.points.first().x, 1e-9)
        assertEquals(300.0, edge.points.last().x, 1e-9)
    }

    // 同 seed 两次派生逐字段相等：撕裂边翻页重绘不跳动。
    @Test
    fun `same seed yields identical edge`() {
        val first = TearEdge.edge(spec(), TearSide.LEFT, 480.0, samples = 4, seed = 11L)
        val second = TearEdge.edge(spec(), TearSide.LEFT, 480.0, samples = 4, seed = 11L)
        assertEquals(first.points, second.points)
        assertEquals(first.flat, second.flat)
        assertEquals(first.clamped, second.clamped)
    }
}
