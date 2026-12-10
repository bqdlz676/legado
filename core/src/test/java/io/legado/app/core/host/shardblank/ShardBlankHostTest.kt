package io.legado.app.core.host.shardblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试层：六种坏输入逐条命中分类，断言兜底快照字段齐备、派生量取零、不抛异常。

class ShardBlankHostTest {

    private val host = ShardBlankHost()

    @Test
    fun `全 NaN 归入 ALL_NAN 且快照非空`() {
        val stats = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, stats.kind)
        assertNotNull(stats.note)
        assertTrue(stats.fallback)
    }

    @Test
    fun `三尺寸全零归入 EMPTY 空态`() {
        val state = host.evaluate(0.0, 0.0, 0.0)
        assertTrue(state is ShardBlankState.Empty)
    }

    @Test
    fun `长为负归入 NEGATIVE 失败态`() {
        val state = host.evaluate(-1.0, 6.0, 3.0)
        assertTrue(state is ShardBlankState.Failed)
        assertEquals(BlankKind.NEGATIVE, (state as ShardBlankState.Failed).kind)
    }

    @Test
    fun `拱高为负仍归 NEGATIVE 而不是零拱`() {
        val state = host.evaluate(10.0, 6.0, -2.0)
        assertTrue(state is ShardBlankState.Failed)
        assertEquals(BlankKind.NEGATIVE, (state as ShardBlankState.Failed).kind)
    }

    @Test
    fun `零拱高归入 ZERO_ARCH 降级态`() {
        val state = host.evaluate(10.0, 6.0, 0.0)
        assertTrue(state is ShardBlankState.Degraded)
        assertEquals(BlankKind.ZERO_ARCH, (state as ShardBlankState.Degraded).stats.kind)
    }

    @Test
    fun `极巨尺寸归入 HUGE 降级态`() {
        val state = host.evaluate(200000.0, 6.0, 3.0)
        assertTrue(state is ShardBlankState.Degraded)
        assertEquals(BlankKind.HUGE, (state as ShardBlankState.Degraded).stats.kind)
    }

    @Test
    fun `极微尺寸归入 TINY 降级态`() {
        val state = host.evaluate(10.0, 0.5, 3.0)
        assertTrue(state is ShardBlankState.Degraded)
        assertEquals(BlankKind.TINY, (state as ShardBlankState.Degraded).stats.kind)
    }

    @Test
    fun `正常尺寸归入 VALID 就绪态`() {
        val state = host.evaluate(10.0, 6.0, 3.0)
        assertTrue(state is ShardBlankState.Ready)
        val stats = (state as ShardBlankState.Ready).stats
        assertFalse(stats.fallback)
        assertTrue(stats.capacity > 0.0)
    }

    @Test
    fun `六种坏输入 resolve 都返回确定快照`() {
        val cases = listOf(
            host.resolve(Double.NaN, Double.NaN, Double.NaN),
            host.resolve(0.0, 0.0, 0.0),
            host.resolve(-1.0, 6.0, 3.0),
            host.resolve(10.0, 6.0, 0.0),
            host.resolve(200000.0, 6.0, 3.0),
            host.resolve(10.0, 0.5, 3.0)
        )
        for (stats in cases) {
            assertNotNull(stats.kind)
            assertTrue(stats.fallback)
        }
    }

    @Test
    fun `同一入参两次 resolve 快照同值幂等`() {
        val first = host.resolve(10.0, 6.0, 3.0)
        val second = host.resolve(10.0, 6.0, 3.0)
        assertEquals(first, second)
    }

    @Test
    fun `坏路径派生量一律取零`() {
        val stats = host.resolve(200000.0, 6.0, 3.0)
        assertEquals(0.0, stats.capacity, 1e-9)
        assertEquals(0.0, stats.uniformity, 1e-9)
        assertEquals(0.0, stats.stressIndex, 1e-9)
    }

    @Test
    fun `拱高单独为 NaN 也兜底不崩`() {
        val stats = host.resolve(10.0, 6.0, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, stats.kind)
        assertEquals(0.0, stats.capacity, 1e-9)
    }

    @Test
    fun `无穷尺寸归入非有限兜底`() {
        val stats = host.resolve(10.0, Double.POSITIVE_INFINITY, 3.0)
        assertEquals(BlankKind.ALL_NAN, stats.kind)
    }

    @Test
    fun `失败态原因串非空`() {
        val state = host.evaluate(-1.0, 6.0, 3.0)
        assertTrue((state as ShardBlankState.Failed).reason.isNotEmpty())
    }

    @Test
    fun `零拱快照均匀度记零`() {
        val stats = host.resolve(10.0, 6.0, 0.0)
        assertEquals(BlankKind.ZERO_ARCH, stats.kind)
        assertEquals(0.0, stats.uniformity, 1e-9)
    }

    @Test
    fun `正常路径均匀度落在 0 到 100`() {
        val stats = host.resolve(10.0, 6.0, 3.0)
        assertTrue(stats.uniformity >= 0.0)
        assertTrue(stats.uniformity <= 100.0)
    }

    @Test
    fun `兜底默认件字段齐备`() {
        val empty = ShardBlankStats.Empty
        assertEquals(BlankKind.EMPTY, empty.kind)
        assertTrue(empty.fallback)
    }

    @Test
    fun `极微路径说明串写明下限口径`() {
        val stats = host.resolve(10.0, 0.5, 3.0)
        assertTrue(stats.note.contains("下限"))
    }

    // 主路径：正常路径派生量按几何口径折算出具体值。
    @Test
    fun `valid path derives concrete geometry values`() {
        val stats = host.resolve(10.0, 6.0, 3.0)
        assertEquals(3.0, stats.wallHeight, 1e-9)
        assertEquals(50.0, stats.uniformity, 1e-9)
        assertEquals(0.12, stats.stressIndex, 1e-9)
    }

    // 边界：长度等于砌筑下限 1.0 不算极微，按正常入参通过。
    @Test
    fun `tiny floor equal lower bound passes valid`() {
        val stats = host.resolve(1.0, 6.0, 3.0)
        assertEquals(BlankKind.VALID, stats.kind)
    }
}
