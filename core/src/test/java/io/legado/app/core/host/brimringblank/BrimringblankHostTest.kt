package io.legado.app.core.host.brimringblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底单测：每类场景返回确定对象、安全值落位、不抛异常；
 * 另覆盖批量同序、空态汇总、枚举解析兜底与幂等。
 */
class BrimringblankHostTest {

    private val host = BrimringblankHost()
    private val stats = BrimringblankStats()

    @Test
    fun `空笠面回中性默认值`() {
        val o = host.handle(BlankRequest(BlankKind.EMPTY_SURFACE, 0.0, 0.0, 0))
        assertTrue(o.handled)
        assertEquals(BlankLimits.CODE_EMPTY, o.fallbackCode)
        assertEquals(BlankLimits.DEFAULT_DIAMETER, o.safeDiameter, 1e-12)
        assertEquals(BlankLimits.DEFAULT_RIBS, o.safeRibs)
    }

    @Test
    fun `零笠径钳制到最小笠径`() {
        val o = host.handle(BlankRequest(BlankKind.ZERO_DIAMETER, 0.0, 18.0, 16))
        assertEquals(BlankLimits.DIAMETER_MIN, o.safeDiameter, 1e-12)
        assertEquals(BlankLimits.CODE_ZERO_DIAMETER, o.fallbackCode)
    }

    @Test
    fun `负竹骨数钳制到最小骨数`() {
        val o = host.handle(BlankRequest(BlankKind.NEGATIVE_RIBS, 42.0, 18.0, -6))
        assertEquals(BlankLimits.RIBS_MIN, o.safeRibs)
        assertEquals(BlankLimits.CODE_NEGATIVE_RIBS, o.fallbackCode)
    }

    @Test
    fun `全NaN整体回中性默认`() {
        val o = host.handle(
            BlankRequest(BlankKind.ALL_NAN, Double.NaN, Double.NaN, 0)
        )
        assertTrue(o.handled)
        assertEquals(BlankLimits.DEFAULT_DIAMETER, o.safeDiameter, 1e-12)
        assertEquals(BlankLimits.DEFAULT_HEIGHT, o.safeHeight, 1e-12)
        assertEquals(BlankLimits.CODE_ALL_NAN, o.fallbackCode)
    }

    @Test
    fun `极巨输入钳制到上限`() {
        val o = host.handle(BlankRequest(BlankKind.OVERSIZED, 9999.0, 999.0, 999))
        assertEquals(BlankLimits.DIAMETER_MAX, o.safeDiameter, 1e-12)
        assertEquals(BlankLimits.HEIGHT_MAX, o.safeHeight, 1e-12)
        assertEquals(BlankLimits.RIBS_MAX, o.safeRibs)
        assertEquals(BlankLimits.CODE_OVERSIZED, o.fallbackCode)
    }

    @Test
    fun `极微输入钳制到下限`() {
        val o = host.handle(BlankRequest(BlankKind.UNDERSIZED, 0.0, 0.0, 0))
        assertEquals(BlankLimits.DIAMETER_MIN, o.safeDiameter, 1e-12)
        assertEquals(BlankLimits.HEIGHT_MIN, o.safeHeight, 1e-12)
        assertEquals(BlankLimits.RIBS_MIN, o.safeRibs)
        assertEquals(BlankLimits.CODE_UNDERSIZED, o.fallbackCode)
    }

    @Test
    fun `兜底产物字段全部确定无空指针`() {
        val o = host.handle(BlankRequest(BlankKind.EMPTY_SURFACE, 0.0, 0.0, 0))
        assertTrue(o.kindLabel.isNotEmpty())
        assertTrue(o.note.isNotEmpty())
    }

    @Test
    fun `零笠径时笠高沿用合法值`() {
        val o = host.handle(BlankRequest(BlankKind.ZERO_DIAMETER, 0.0, 12.0, 10))
        assertEquals(12.0, o.safeHeight, 1e-12)
    }

    @Test
    fun `负骨数时笠径沿用并钳制`() {
        val o = host.handle(BlankRequest(BlankKind.NEGATIVE_RIBS, 30.0, 12.0, -3))
        assertEquals(30.0, o.safeDiameter, 1e-12)
    }

    @Test
    fun `相同请求两次兜底幂等`() {
        val a = host.handle(BlankRequest(BlankKind.OVERSIZED, 9999.0, 999.0, 999))
        val b = host.handle(BlankRequest(BlankKind.OVERSIZED, 9999.0, 999.0, 999))
        assertEquals(a.safeDiameter, b.safeDiameter, 1e-12)
        assertEquals(a.safeRibs, b.safeRibs)
    }

    @Test
    fun `空汇总全零不抛异常`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, s.averageSafeDiameter, 1e-12)
    }

    @Test
    fun `六类兜底计数齐全`() {
        val requests = listOf(
            BlankRequest(BlankKind.EMPTY_SURFACE, 0.0, 0.0, 0),
            BlankRequest(BlankKind.ZERO_DIAMETER, 0.0, 0.0, 0),
            BlankRequest(BlankKind.NEGATIVE_RIBS, 0.0, 0.0, 0),
            BlankRequest(BlankKind.ALL_NAN, Double.NaN, Double.NaN, 0),
            BlankRequest(BlankKind.OVERSIZED, 9999.0, 999.0, 999),
            BlankRequest(BlankKind.UNDERSIZED, 0.0, 0.0, 0)
        )
        val outcomes = host.handleAll(requests)
        val s = stats.summarize(outcomes)
        assertEquals(6, s.total)
        assertEquals(1, s.countEmpty)
        assertEquals(1, s.countZeroDiameter)
        assertEquals(1, s.countNegativeRibs)
        assertEquals(1, s.countAllNan)
        assertEquals(1, s.countOversized)
        assertEquals(1, s.countUndersized)
    }

    @Test
    fun `全部兜底产物均已落定`() {
        val outcomes = host.handleAll(
            listOf(
                BlankRequest(BlankKind.ALL_NAN, Double.NaN, Double.NaN, 0),
                BlankRequest(BlankKind.UNDERSIZED, 0.0, 0.0, 0)
            )
        )
        assertTrue(stats.allHandled(outcomes))
    }

    @Test
    fun `钳制到上限的样本可统计`() {
        val outcomes = host.handleAll(
            listOf(
                BlankRequest(BlankKind.OVERSIZED, 9999.0, 999.0, 999),
                BlankRequest(BlankKind.UNDERSIZED, 0.0, 0.0, 0)
            )
        )
        assertEquals(1, stats.clampedToMax(outcomes))
    }

    @Test
    fun `枚举名未知按空笠面兜底`() {
        val kind = BlankKind.byName("不存在场景")
        assertEquals(BlankKind.EMPTY_SURFACE, kind)
    }

    @Test
    fun `批量兜底结果与入参同序`() {
        val requests = listOf(
            BlankRequest(BlankKind.ZERO_DIAMETER, 0.0, 0.0, 0),
            BlankRequest(BlankKind.NEGATIVE_RIBS, 0.0, 0.0, 0),
            BlankRequest(BlankKind.OVERSIZED, 9999.0, 999.0, 999)
        )
        val outcomes = host.handleAll(requests)
        assertEquals(BlankLimits.CODE_ZERO_DIAMETER, outcomes[0].fallbackCode)
        assertEquals(BlankLimits.CODE_NEGATIVE_RIBS, outcomes[1].fallbackCode)
        assertEquals(BlankLimits.CODE_OVERSIZED, outcomes[2].fallbackCode)
    }
}
