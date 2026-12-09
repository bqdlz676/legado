package io.legado.app.core.host.trysquareblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六类兜底测试：覆盖六种原型识别、字段归一、正常态、幂等与汇总分布。
 */
class TrysquareblankHostTest {

    private val host = TrysquareblankHost()
    private val stats = TrysquareblankStats()

    @Test
    fun 斗身长为零识别为空斗身() {
        val result = host.resolve(0.0, 80.0, 12.0, 6.0)
        assertEquals(TrysquareblankArchetype.EMPTY_BODY.code, result.archetypeCode)
        assertTrue(result.handled)
        assertEquals(0.0, result.bodyLength, 1e-9)
    }

    @Test
    fun 斗身宽为零识别为空斗身() {
        val result = host.resolve(120.0, 0.0, 12.0, 6.0)
        assertEquals(TrysquareblankArchetype.EMPTY_BODY.code, result.archetypeCode)
        assertEquals(0.0, result.bodyWidth, 1e-9)
    }

    @Test
    fun 斗身长为负按空斗身兜底() {
        val result = host.resolve(-4.0, 80.0, 12.0, 6.0)
        assertEquals(TrysquareblankArchetype.EMPTY_BODY.code, result.archetypeCode)
    }

    @Test
    fun 线轮径为零识别为零线轮() {
        val result = host.resolve(120.0, 80.0, 0.0, 6.0)
        assertEquals(TrysquareblankArchetype.ZERO_REEL.code, result.archetypeCode)
        assertEquals(0.0, result.reelDiameter, 1e-9)
    }

    @Test
    fun 负墨槽深识别为负槽深并截断到零() {
        val result = host.resolve(120.0, 80.0, 12.0, -3.0)
        assertEquals(TrysquareblankArchetype.NEGATIVE_GROOVE.code, result.archetypeCode)
        assertEquals(0.0, result.grooveDepth, 1e-9)
    }

    @Test
    fun `全 NaN 识别为全空兜底`() {
        val result = host.resolve(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(TrysquareblankArchetype.ALL_NAN.code, result.archetypeCode)
        assertEquals(0.0, result.bodyLength, 1e-9)
        assertEquals(0.0, result.reelDiameter, 1e-9)
    }

    @Test
    fun `单项 NaN 优先归入全空原型`() {
        val result = host.resolve(120.0, Double.NaN, 12.0, 6.0)
        assertEquals(TrysquareblankArchetype.ALL_NAN.code, result.archetypeCode)
    }

    @Test
    fun 超上限识别为极巨并截断到上限() {
        val result = host.resolve(20000.0, 80.0, 12.0, 6.0)
        assertEquals(TrysquareblankArchetype.OVERSIZE.code, result.archetypeCode)
        assertTrue(result.bodyLength <= TrysquareblankConst.MAX_DIM)
    }

    @Test
    fun 低于下限识别为极微并托底到下限() {
        val result = host.resolve(1e-9, 80.0, 12.0, 6.0)
        assertEquals(TrysquareblankArchetype.UNDERSIZE.code, result.archetypeCode)
        assertTrue(result.bodyLength >= TrysquareblankConst.MIN_DIM)
    }

    @Test
    fun 齐备参数返回正常态且不标记兜底() {
        val result = host.resolve(120.0, 80.0, 12.0, 6.0)
        assertEquals(TrysquareblankArchetype.NORMAL.code, result.archetypeCode)
        assertFalse(result.handled)
        assertFalse(result.isFallback)
    }

    @Test
    fun `六种兜底结果字段均为有限值无 null 逃逸`() {
        val cases = listOf(
            host.emptyBody(0.0, 0.0, 2.0, 1.0),
            host.zeroReel(120.0, 80.0, 0.0, 6.0),
            host.negativeGroove(120.0, 80.0, 12.0, -1.0),
            host.allNan(),
            host.oversize(20000.0, 90000.0, 12.0, 6.0),
            host.undersize(1e-9, 1e-9, 1e-9, 1e-9)
        )
        for (result in cases) {
            assertTrue(result.bodyLength.isFinite())
            assertTrue(result.bodyWidth.isFinite())
            assertTrue(result.reelDiameter.isFinite())
            assertTrue(result.grooveDepth.isFinite())
            assertTrue(result.note.isNotBlank())
        }
        assertEquals(6, cases.size)
    }

    @Test
    fun 同一输入重复兜底结果一致() {
        val first = host.resolve(20000.0, 80.0, 12.0, 6.0)
        val second = host.resolve(20000.0, 80.0, 12.0, 6.0)
        assertEquals(first.archetypeCode, second.archetypeCode)
        assertEquals(first.bodyLength, second.bodyLength, 1e-9)
    }

    @Test
    fun 空批次汇总返回零值() {
        val batch = stats.summarize(emptyList())
        assertEquals(0, batch.total)
        assertEquals(0.0, stats.fallbackRatio(batch), 1e-9)
        assertFalse(stats.hasArchetype(batch, TrysquareblankArchetype.ALL_NAN))
    }

    @Test
    fun 批次按原型分布计数() {
        val results = listOf(
            host.resolve(0.0, 80.0, 12.0, 6.0),
            host.resolve(120.0, 80.0, 0.0, 6.0),
            host.resolve(120.0, 80.0, 12.0, -3.0),
            host.resolve(Double.NaN, Double.NaN, Double.NaN, Double.NaN),
            host.resolve(20000.0, 80.0, 12.0, 6.0),
            host.resolve(1e-9, 80.0, 12.0, 6.0),
            host.resolve(120.0, 80.0, 12.0, 6.0)
        )
        val batch = stats.summarize(results)
        assertEquals(7, batch.total)
        assertEquals(6, batch.fallbackCount)
        assertEquals(1, batch.normalCount)
        assertEquals(1, stats.countOf(batch, TrysquareblankArchetype.EMPTY_BODY))
        assertEquals(1, stats.countOf(batch, TrysquareblankArchetype.ZERO_REEL))
        assertEquals(1, stats.countOf(batch, TrysquareblankArchetype.NEGATIVE_GROOVE))
        assertEquals(1, stats.countOf(batch, TrysquareblankArchetype.ALL_NAN))
        assertEquals(1, stats.countOf(batch, TrysquareblankArchetype.OVERSIZE))
        assertEquals(1, stats.countOf(batch, TrysquareblankArchetype.UNDERSIZE))
        assertTrue(stats.hasArchetype(batch, TrysquareblankArchetype.OVERSIZE))
    }

    @Test
    fun 兜底占比按批次总数计算() {
        val results = listOf(
            host.resolve(0.0, 80.0, 12.0, 6.0),
            host.resolve(120.0, 80.0, 12.0, 6.0)
        )
        val batch = stats.summarize(results)
        assertEquals(0.5, stats.fallbackRatio(batch), 1e-9)
    }

    @Test
    fun 极巨原型各字段都不超过上限() {
        val result = host.oversize(99999.0, 99999.0, 99999.0, 99999.0)
        assertTrue(result.bodyLength <= TrysquareblankConst.MAX_DIM)
        assertTrue(result.bodyWidth <= TrysquareblankConst.MAX_DIM)
        assertTrue(result.reelDiameter <= TrysquareblankConst.MAX_DIM)
        assertTrue(result.grooveDepth <= TrysquareblankConst.MAX_DIM)
    }

    @Test
    fun 极微原型各字段都不低于下限() {
        val result = host.undersize(0.0, 0.0, 0.0, 0.0)
        assertTrue(result.bodyLength >= TrysquareblankConst.MIN_DIM)
        assertTrue(result.reelDiameter >= TrysquareblankConst.MIN_DIM)
    }
}
