package io.legado.app.core.host.skeinhankblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * skeinhankblank 测试：六种兜底各回确定对象，覆盖空缸/零深/负布/全 NaN/极巨/极微，
 * 另测路由优先级、空态汇总与幂等。
 */
class SkeinhankblankHostTest {

    private val host = SkeinhankblankHost()

    /** 兜底一：空染缸三计量全零，类别与码对齐 */
    @Test
    fun `空染缸退化全零`() {
        val r = host.emptyVat()
        assertEquals(BlankKind.EMPTY_VAT, r.kind)
        assertEquals(BlankCode.EMPTY_VAT, r.errorCode)
        assertEquals(0.0, r.surfaceArea, 1e-9)
        assertEquals(0.0, r.doDemandGrams, 1e-9)
        assertEquals(0.0, r.dyeableLength, 1e-9)
    }

    /** 兜底二：零液深保留参考缸面，但溶氧与布长为零 */
    @Test
    fun `零液深溶氧布长归零`() {
        val r = host.zeroDepth()
        assertEquals(BlankKind.ZERO_DEPTH, r.kind)
        assertTrue(r.surfaceArea > 0.0)
        assertEquals(0.0, r.doDemandGrams, 1e-9)
        assertEquals(0.0, r.dyeableLength, 1e-9)
    }

    /** 兜底三：负布量钳为零，缸体几何仍给参考值 */
    @Test
    fun `负布量钳零`() {
        val r = host.negativeCloth(-7.0)
        assertEquals(BlankKind.NEGATIVE_CLOTH, r.kind)
        assertEquals(0.0, r.clothAmount, 1e-9)
        assertTrue(r.surfaceArea > 0.0)
    }

    /** 兜底四：全 NaN 三计量全零，对象非空 */
    @Test
    fun `全 NaN 退化全零`() {
        val r = host.allNaN()
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertNotNull(r)
        assertEquals(0.0, r.surfaceArea, 1e-9)
        assertEquals(0.0, r.dyeableLength, 1e-9)
    }

    /** 兜底五：极巨钳到上限边界，计量为正而不放大 */
    @Test
    fun `极巨钳到边界`() {
        val r = host.extremeHuge()
        assertEquals(BlankKind.EXTREME_HUGE, r.kind)
        assertTrue(r.surfaceArea > 0.0)
        assertTrue(r.doDemandGrams > 0.0)
        assertTrue(r.dyeableLength > 0.0)
    }

    /** 兜底六：极微按无缸体处理，三计量全零 */
    @Test
    fun `极微退化全零`() {
        val r = host.extremeTiny()
        assertEquals(BlankKind.EXTREME_TINY, r.kind)
        assertEquals(0.0, r.surfaceArea, 1e-9)
        assertEquals(0.0, r.doDemandGrams, 1e-9)
        assertEquals(0.0, r.dyeableLength, 1e-9)
    }

    /** 路由：缸径 NaN 归全 NaN 兜底，优先级最高 */
    @Test
    fun `路由 NaN 缸径归脏值`() {
        val r = host.resolve(Double.NaN, 0.5, 1.0)
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    /** 路由：液深 NaN 同样归脏值 */
    @Test
    fun `路由 NaN 液深归脏值`() {
        val r = host.resolve(2.0, Double.NaN, 1.0)
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    /** 路由：布量 NaN 归脏值，不把 NaN 带进钳零逻辑 */
    @Test
    fun `路由 NaN 布量归脏值`() {
        val r = host.resolve(2.0, 0.5, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    /** 路由：缸径为 0 归空染缸 */
    @Test
    fun `路由零缸径归空缸`() {
        val r = host.resolve(0.0, 0.5, 1.0)
        assertEquals(BlankKind.EMPTY_VAT, r.kind)
    }

    /** 路由：液深为 0 归零液深 */
    @Test
    fun `路由零液深`() {
        val r = host.resolve(2.0, 0.0, 1.0)
        assertEquals(BlankKind.ZERO_DEPTH, r.kind)
    }

    /** 路由：布量为负归负布量，缸径液深仍为正 */
    @Test
    fun `路由负布量`() {
        val r = host.resolve(2.0, 0.5, -1.0)
        assertEquals(BlankKind.NEGATIVE_CLOTH, r.kind)
    }

    /** 路由：缸径超上限归极巨 */
    @Test
    fun `路由超上限归极巨`() {
        val r = host.resolve(9.0, 0.5, 1.0)
        assertEquals(BlankKind.EXTREME_HUGE, r.kind)
    }

    /** 路由：缸径低于下限归极微 */
    @Test
    fun `路由低于下限归极微`() {
        val r = host.resolve(0.01, 0.5, 1.0)
        assertEquals(BlankKind.EXTREME_TINY, r.kind)
    }

    /** 路由：无穷大归入极巨，钳到边界而不是放大 */
    @Test
    fun `路由无穷归极巨`() {
        val r = host.resolve(Double.POSITIVE_INFINITY, 0.5, 1.0)
        assertEquals(BlankKind.EXTREME_HUGE, r.kind)
    }

    /** 正常入参：码为 0，几何计量为正，未触发兜底 */
    @Test
    fun `正常入参不触发兜底`() {
        val r = host.resolve(1.0, 0.3, 2.0)
        assertEquals(0, r.errorCode)
        assertTrue(r.surfaceArea > 0.0)
        assertTrue(r.dyeableLength > 0.0)
    }

    /** 空态：空列表汇总六类计数全零，不抛异常 */
    @Test
    fun `空列表汇总为零`() {
        val stats = SkeinhankblankStats().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(6, stats.perKind.size)
    }

    /** 分类汇总：六种兜底各一条，每类计数为 1，兜底数为 6 */
    @Test
    fun `六类分别计数`() {
        val results = listOf(
            host.emptyVat(),
            host.zeroDepth(),
            host.negativeCloth(-1.0),
            host.allNaN(),
            host.extremeHuge(),
            host.extremeTiny()
        )
        val stats = SkeinhankblankStats().summarize(results)
        assertEquals(6, stats.total)
        assertEquals(6, stats.fallbackCount)
        assertEquals(1, SkeinhankblankStats().countOf(stats, BlankKind.ALL_NAN))
        assertEquals(1, SkeinhankblankStats().countOf(stats, BlankKind.EXTREME_TINY))
    }

    /** 幂等：同一入参连路由两次，类别与计量一致 */
    @Test
    fun `重复路由结果一致`() {
        val a = host.resolve(2.0, 0.0, -1.0)
        val b = host.resolve(2.0, 0.0, -1.0)
        assertEquals(a.kind, b.kind)
        assertEquals(a.surfaceArea, b.surfaceArea, 1e-9)
        assertEquals(a.errorCode, b.errorCode)
    }

    /** 非空保证：六个工厂方法返回对象均非 null */
    @Test
    fun `工厂结果均非空`() {
        assertNotNull(host.emptyVat())
        assertNotNull(host.zeroDepth())
        assertNotNull(host.negativeCloth(0.0))
        assertNotNull(host.allNaN())
        assertNotNull(host.extremeHuge())
        assertNotNull(host.extremeTiny())
    }

    // 主路径：直径 0.05、深度 0.01 为下界等号合法，不触发兜底，errorCode=0。
    @Test
    fun `lower bound equal dimensions resolve normal`() {
        val r = host.resolve(BlankLimits.DIAMETER_MIN, BlankLimits.DEPTH_MIN, 1.0)
        assertEquals(0, r.errorCode)
        assertTrue(r.surfaceArea > 0.0)
        assertTrue(r.dyeableLength > 0.0)
    }

    // 边界：直径 4.0、深度 1.5 为上界等号合法，不触发极巨兜底，errorCode=0。
    @Test
    fun `upper bound equal dimensions resolve normal`() {
        val r = host.resolve(BlankLimits.DIAMETER_MAX, BlankLimits.DEPTH_MAX, 1.0)
        assertEquals(0, r.errorCode)
        assertTrue(r.surfaceArea > 0.0)
        assertTrue(r.dyeableLength > 0.0)
    }
}
