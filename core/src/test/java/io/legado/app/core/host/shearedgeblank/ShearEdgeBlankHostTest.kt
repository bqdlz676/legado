package io.legado.app.core.host.shearedgeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shearedgeblank 测试：六类兜底逐条命中、哨兵回填、确定性、幂等、空态汇总与类别分布。
 * 所有兜底路径断言结果对象非 null 且不抛异常。
 */
class ShearEdgeBlankHostTest {

    private val host = ShearEdgeBlankHost()
    private val stats = ShearEdgeBlankStats()

    @Test
    fun `空纸样归零纸样兜底`() {
        // 幅宽幅长皆零：命中 EMPTY_SAMPLE，哨兵回填中性方形。
        val r = host.resolve(BlankInput(0.0, 0.0, 1, 0.1))
        assertEquals(FallbackKind.EMPTY_SAMPLE, r.kind)
        assertEquals(BlankSpec.NEUTRAL_WIDTH_MM, r.fallbackWidthMm, 1e-9)
    }

    @Test
    fun `零折叠归零折叠兜底`() {
        // 折次为零：命中 ZERO_FOLD，单层展开口径。
        val r = host.resolve(BlankInput(100.0, 100.0, 0, 0.1))
        assertEquals(FallbackKind.ZERO_FOLD, r.kind)
        assertEquals(0, r.fallbackFold)
    }

    @Test
    fun `负层厚归负层厚兜底`() {
        // 厚度录反：命中 NEGATIVE_THICKNESS，回中性纸厚。
        val r = host.resolve(BlankInput(100.0, 100.0, 1, -0.2))
        assertEquals(FallbackKind.NEGATIVE_THICKNESS, r.kind)
        assertEquals(BlankSpec.NEUTRAL_THICK_MM, r.fallbackThicknessMm, 1e-9)
    }

    @Test
    fun `全NaN归全NaN兜底`() {
        // 宽长厚均 NaN：命中 ALL_NAN，不做任何推断乘法。
        val r = host.resolve(BlankInput(Double.NaN, Double.NaN, 1, Double.NaN))
        assertEquals(FallbackKind.ALL_NAN, r.kind)
        assertNotNull(r)
    }

    @Test
    fun `超上限归极巨兜底`() {
        // 幅宽 20000 超 MAX_DIM_MM=10000：命中 EXTREME_HUGE。
        val r = host.resolve(BlankInput(20_000.0, 100.0, 1, 0.1))
        assertEquals(FallbackKind.EXTREME_HUGE, r.kind)
    }

    @Test
    fun `低于下限归极微兜底`() {
        // 幅宽 0.1 低于 MIN_DIM_MM=0.5：命中 EXTREME_TINY。
        val r = host.resolve(BlankInput(0.1, 100.0, 1, 0.1))
        assertEquals(FallbackKind.EXTREME_TINY, r.kind)
    }

    @Test
    fun `合法入参返正常类不触发兜底`() {
        // 常规纸样：kind 为 OK，哨兵字段回填原始值。
        val r = host.resolve(BlankInput(120.0, 80.0, 2, 0.12))
        assertEquals(FallbackKind.OK, r.kind)
        assertEquals(120.0, r.fallbackWidthMm, 1e-9)
    }

    @Test
    fun `无穷大归极巨兜底不抛异常`() {
        // 正无穷宽度：先于量纲判定挡下，归极巨。
        val r = host.resolve(BlankInput(Double.POSITIVE_INFINITY, 100.0, 1, 0.1))
        assertEquals(FallbackKind.EXTREME_HUGE, r.kind)
        assertNotNull(r)
    }

    @Test
    fun `六个工厂各自返回固定哨兵对象`() {
        // 六类工厂逐条调用：类别编号对应，哨兵值统一取中性口径。
        assertTrue(host.emptySample().kind == FallbackKind.EMPTY_SAMPLE)
        assertTrue(host.zeroFold().kind == FallbackKind.ZERO_FOLD)
        assertTrue(host.negativeThickness().kind == FallbackKind.NEGATIVE_THICKNESS)
        assertTrue(host.allNaN().kind == FallbackKind.ALL_NAN)
        assertTrue(host.extremeHuge().kind == FallbackKind.EXTREME_HUGE)
        assertTrue(host.extremeTiny().kind == FallbackKind.EXTREME_TINY)
    }

    @Test
    fun `兜底对象全部确定性为真`() {
        // 工厂回填的对象 deterministic 恒 true，无随机量。
        listOf(
            host.emptySample(),
            host.zeroFold(),
            host.negativeThickness(),
            host.allNaN(),
            host.extremeHuge(),
            host.extremeTiny()
        ).forEach { assertTrue(it.deterministic) }
    }

    @Test
    fun `同入参连解两次幂等一致`() {
        // 幂等：无缓存无随机，两次解析类别与哨兵逐字段相等。
        val input = BlankInput(0.1, 100.0, 3, -0.2)
        val (first, second) = host.resolveTwice(input)
        assertEquals(first.kind, second.kind)
        assertEquals(first.fallbackWidthMm, second.fallbackWidthMm, 1e-9)
    }

    @Test
    fun `空批次汇总全零不除零`() {
        // 空态：汇总全零，确定性结论为 true，兜底占比兜底为 0。
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.fallbackCount)
        assertTrue(s.allDeterministic)
        assertEquals(0.0, stats.fallbackRatio(emptyList()), 1e-9)
    }

    @Test
    fun `批量解析顺序一致单条兜底不拖垮批次`() {
        // 合法与六类兜底混排：批次条数与入参一致，顺序不串。
        val inputs = listOf(
            BlankInput(100.0, 100.0, 1, 0.1),
            BlankInput(0.0, 0.0, 1, 0.1),
            BlankInput(0.1, 100.0, 1, 0.1)
        )
        val batch = host.resolveBatch(inputs)
        assertEquals(3, batch.size)
        assertEquals(FallbackKind.OK, batch[0].kind)
        assertEquals(FallbackKind.EMPTY_SAMPLE, batch[1].kind)
        assertEquals(FallbackKind.EXTREME_TINY, batch[2].kind)
    }

    @Test
    fun `类别分组计数与单类计数一致`() {
        // 两条极巨、一条负厚：分组与单类计数互相印证。
        val results = listOf(
            host.resolve(BlankInput(20_000.0, 100.0, 1, 0.1)),
            host.resolve(BlankInput(30_000.0, 100.0, 1, 0.1)),
            host.resolve(BlankInput(100.0, 100.0, 1, -0.3))
        )
        assertEquals(2, stats.countKind(results, FallbackKind.EXTREME_HUGE))
        assertEquals(1, stats.countKind(results, FallbackKind.NEGATIVE_THICKNESS))
    }

    @Test
    fun `兜底占比与正常占比互补`() {
        // 两条兜底一条正常：兜底占比 2/3，正常占比 1/3。
        val results = listOf(
            host.resolve(BlankInput(0.0, 0.0, 1, 0.1)),
            host.resolve(BlankInput(Double.NaN, 1.0, 1, 0.1)),
            host.resolve(BlankInput(100.0, 100.0, 1, 0.1))
        )
        assertEquals(2.0 / 3.0, stats.fallbackRatio(results), 1e-9)
        assertEquals(1.0 / 3.0, stats.okRatio(results), 1e-9)
    }

    @Test
    fun `确定性条数等于样本总数`() {
        // 本包所有出参确定性为真；确定性条数应等于总数。
        val results = host.resolveBatch(
            listOf(
                BlankInput(100.0, 100.0, 1, 0.1),
                BlankInput(-1.0, 100.0, 1, 0.1),
                BlankInput(0.1, 100.0, 0, 0.1)
            )
        )
        assertEquals(results.size, stats.deterministicCount(results))
    }

    @Test
    fun `六类全覆盖判定命中与未命中均可判`() {
        // 补齐六类样本：全覆盖为 true；缺一类时为 false。
        val all = listOf(
            host.emptySample(),
            host.zeroFold(),
            host.negativeThickness(),
            host.allNaN(),
            host.extremeHuge(),
            host.extremeTiny()
        )
        assertTrue(stats.allKindsCovered(all))
        val missing = all.drop(1)
        assertTrue(!stats.allKindsCovered(missing))
    }

    @Test
    fun `主导兜底类别取条数最多者`() {
        // 三条极微、一条空纸样：主导为极微。
        val results = listOf(
            host.extremeTiny(),
            host.extremeTiny(),
            host.extremeTiny(),
            host.emptySample()
        )
        assertEquals("极微", stats.dominantFallback(results))
    }

    @Test
    fun `空纸样优先于极微判定不被吞并`() {
        // 零幅面先于极微命中：避免空纸样被极微兜底吞并，两类分别可追溯。
        val r = host.resolve(BlankInput(0.0, 0.0, 0, 0.1))
        assertEquals(FallbackKind.EMPTY_SAMPLE, r.kind)
    }

    @Test
    fun `负厚度与零折并存时按优先级归零折叠`() {
        // 优先级写死：零折叠先于负层厚；该组合命中 ZERO_FOLD 而非负厚。
        val r = host.resolve(BlankInput(100.0, 100.0, 0, -0.2))
        assertEquals(FallbackKind.ZERO_FOLD, r.kind)
    }

    // 主路径：两条合法入参的宽长均值按 OK 条目折算。
    @Test
    fun `average ok dimension over clean entries`() {
        val results = listOf(
            host.resolve(BlankInput(120.0, 80.0, 2, 0.12)),
            host.resolve(BlankInput(100.0, 100.0, 1, 0.1))
        )
        assertEquals(100.0, stats.averageOkDimension(results), 1e-9)
    }

    // 边界：幅宽等于极微下限 0.5 不算极微，按合法入参通过。
    @Test
    fun `tiny floor equal lower bound passes ok`() {
        val r = host.resolve(BlankInput(0.5, 100.0, 1, 0.1))
        assertEquals(FallbackKind.OK, r.kind)
    }
}
