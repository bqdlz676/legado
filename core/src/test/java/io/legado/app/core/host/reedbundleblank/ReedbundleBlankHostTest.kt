package io.legado.app.core.host.reedbundleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底验收：场景归属、确定性兜底值、幂等、覆盖度统计。 */
class ReedbundleBlankHostTest {

    private val host = ReedbundleBlankHost()
    private val statsHost = ReedbundleBlankStatsHost()

    @Test
    fun `空席面缺失参数归为空席面场景`() {
        val r = host.resolve(BlankInput(null, null, null))
        assertEquals(BlankKind.EMPTY_SURFACE, r.kind)
        assertTrue(r.repaired)
    }

    @Test
    fun `零席宽归入零宽场景`() {
        val r = host.resolve(BlankInput(0.0, 80.0, 1.6))
        assertEquals(BlankKind.ZERO_WIDTH, r.kind)
    }

    @Test
    fun `负草茎径归入负径场景`() {
        val r = host.resolve(BlankInput(120.0, 80.0, -1.0))
        assertEquals(BlankKind.NEGATIVE_DIAMETER, r.kind)
    }

    @Test
    fun `参数全 NaN 归入全 NaN 场景`() {
        val r = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    @Test
    fun `超上限席宽归入极巨场景`() {
        val r = host.resolve(BlankInput(500.0, 80.0, 1.6))
        assertEquals(BlankKind.OVERSIZED, r.kind)
    }

    @Test
    fun `超上限茎径归入极巨场景`() {
        val r = host.resolve(BlankInput(120.0, 80.0, 25.0))
        assertEquals(BlankKind.OVERSIZED, r.kind)
    }

    @Test
    fun `低于下限茎径归入极微场景`() {
        val r = host.resolve(BlankInput(120.0, 80.0, 0.05))
        assertEquals(BlankKind.UNDERSIZED, r.kind)
    }

    @Test
    fun `低于下限边长归入极微场景`() {
        val r = host.resolve(BlankInput(0.5, 80.0, 1.6))
        assertEquals(BlankKind.UNDERSIZED, r.kind)
    }

    @Test
    fun `兜底面积恒为正`() {
        val r = host.resolve(BlankInput(null, null, null))
        assertTrue(r.fallbackAreaCm2 > 0.0)
    }

    @Test
    fun `兜底行数不小于一`() {
        val r = host.zeroWidth()
        assertTrue(r.fallbackRowCount >= 1)
    }

    @Test
    fun `兜底草茎总长恒为正`() {
        val r = host.allNan()
        assertTrue(r.fallbackStemLengthCm > 0.0)
    }

    @Test
    fun `同入参两次兜底一致幂等`() {
        val a = host.resolve(BlankInput(0.0, 80.0, 1.6))
        val b = host.resolve(BlankInput(0.0, 80.0, 1.6))
        assertEquals(a.kind, b.kind)
        assertEquals(a.fallbackAreaCm2, b.fallbackAreaCm2, 1e-9)
    }

    @Test
    fun `六个工厂方法各归一类且互不相同`() {
        val kinds = listOf(
            host.emptySurface().kind,
            host.zeroWidth().kind,
            host.negativeDiameter().kind,
            host.allNan().kind,
            host.oversized().kind,
            host.undersized().kind
        )
        assertEquals(6, kinds.distinct().size)
        assertEquals(BlankKind.all().toSet(), kinds.toSet())
    }

    @Test
    fun `兜底结果修复标记为真`() {
        val r = host.oversized()
        assertTrue(r.repaired)
    }

    @Test
    fun `单边 NaN 归入全失口径`() {
        val r = host.resolve(BlankInput(Double.NaN, 80.0, 1.6))
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    @Test
    fun `六类场景齐全时覆盖标记为真`() {
        val batch = listOf(
            host.emptySurface(),
            host.zeroWidth(),
            host.negativeDiameter(),
            host.allNan(),
            host.oversized(),
            host.undersized()
        )
        val s = statsHost.summarize(batch)
        assertTrue(s.allSixCovered)
        assertEquals(6, s.total)
    }

    @Test
    fun `有效入参不标记修复`() {
        val r = host.resolve(BlankInput(120.0, 80.0, 1.6))
        assertEquals(ReedbundleBlankConst.CODE_OK, r.code)
        assertFalse(r.repaired)
    }

    @Test
    fun `兜底面积均值为正`() {
        val batch = listOf(host.oversized(), host.undersized())
        val s = statsHost.summarize(batch)
        assertTrue(s.avgFallbackArea > 0.0)
    }
}
