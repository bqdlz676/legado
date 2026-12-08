package io.legado.app.core.host.duneblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 空态包测试：六种退化输入各返回确定对象，不返回 null、不崩，并覆盖批次统计。
class DuneBlankHostTest {

    private val host = DuneBlankHost()
    private val statsHost = DuneBlankStatsHost()

    @Test
    fun `空序列判为 EMPTY 且中心退化为原点`() {
        val out = host.normalize(emptyList())
        assertEquals(DuneBlankCase.EMPTY, out.case)
        assertEquals(0.0, out.fallbackLat, 1e-9)
        assertEquals(0.0, out.fallbackLon, 1e-9)
    }

    @Test
    fun `单点判为 SINGLE_POINT`() {
        val out = host.normalize(listOf(DuneBlankPoint(30.0, 120.0)))
        assertEquals(DuneBlankCase.SINGLE_POINT, out.case)
        assertEquals(30.0, out.fallbackLat, 1e-9)
    }

    @Test
    fun `共线多点判为 DEGENERATE_LINE`() {
        val pts = listOf(
            DuneBlankPoint(0.0, 0.0),
            DuneBlankPoint(1.0, 1.0),
            DuneBlankPoint(2.0, 2.0)
        )
        assertEquals(DuneBlankCase.DEGENERATE_LINE, host.normalize(pts).case)
    }

    @Test
    fun `全 NaN 判为 ALL_NAN`() {
        val pts = listOf(
            DuneBlankPoint(Double.NaN, 0.0),
            DuneBlankPoint(0.0, Double.NaN)
        )
        val out = host.normalize(pts)
        assertEquals(DuneBlankCase.ALL_NAN, out.case)
        assertTrue(!out.hasValidPoint)
    }

    @Test
    fun `全无穷判为非有限值`() {
        val pts = listOf(
            DuneBlankPoint(Double.POSITIVE_INFINITY, 0.0),
            DuneBlankPoint(0.0, Double.NEGATIVE_INFINITY)
        )
        assertEquals(DuneBlankCase.ALL_NAN, host.normalize(pts).case)
    }

    @Test
    fun `极大数值判为 HUGE`() {
        val pts = listOf(DuneBlankPoint(1e16, 0.0), DuneBlankPoint(1e16, 1.0), DuneBlankPoint(1.0, 1e16))
        assertEquals(DuneBlankCase.HUGE, host.normalize(pts).case)
    }

    @Test
    fun `极小数值判为 TINY`() {
        val pts = listOf(
            DuneBlankPoint(1e-10, 1e-10),
            DuneBlankPoint(2e-10, 1e-10),
            DuneBlankPoint(1e-10, 2e-10)
        )
        assertEquals(DuneBlankCase.TINY, host.normalize(pts).case)
    }

    @Test
    fun `有效三角形判为 NORMAL`() {
        val pts = listOf(
            DuneBlankPoint(30.0, 120.0),
            DuneBlankPoint(31.0, 120.0),
            DuneBlankPoint(30.0, 121.0)
        )
        val out = host.normalize(pts)
        assertEquals(DuneBlankCase.NORMAL, out.case)
        assertTrue(out.hasValidPoint)
    }

    @Test
    fun `混入 NaN 但有有效点时不判全 NaN`() {
        val pts = listOf(
            DuneBlankPoint(Double.NaN, Double.NaN),
            DuneBlankPoint(30.0, 120.0),
            DuneBlankPoint(31.0, 120.0),
            DuneBlankPoint(30.0, 121.0)
        )
        assertTrue(host.normalize(pts).hasValidPoint)
    }

    @Test
    fun `任何输入结果都非空`() {
        val out = host.normalize(emptyList())
        assertNotNull(out)
        assertNotNull(out.note)
    }

    @Test
    fun `同一输入两次归一化一致即幂等`() {
        val pts = listOf(DuneBlankPoint(30.0, 120.0), DuneBlankPoint(31.0, 120.0), DuneBlankPoint(30.0, 121.0))
        val a = host.normalize(pts)
        val b = host.normalize(pts)
        assertEquals(a.case, b.case)
        assertEquals(a.fallbackLat, b.fallbackLat, 1e-12)
    }

    @Test
    fun `批次统计各情形计数`() {
        val outs = listOf(
            host.normalize(emptyList()),
            host.normalize(listOf(DuneBlankPoint(30.0, 120.0))),
            host.normalize(listOf(DuneBlankPoint(30.0, 120.0), DuneBlankPoint(31.0, 120.0), DuneBlankPoint(30.0, 121.0)))
        )
        val batch = statsHost.summarize(outs)
        assertEquals(3, batch.total)
        assertEquals(1, statsHost.countOf(batch, DuneBlankCase.EMPTY))
        assertEquals(1, statsHost.countOf(batch, DuneBlankCase.SINGLE_POINT))
        assertEquals(1, statsHost.countOf(batch, DuneBlankCase.NORMAL))
    }

    @Test
    fun `主导退化类型被找出`() {
        val outs = listOf(
            host.normalize(emptyList()),
            host.normalize(emptyList()),
            host.normalize(listOf(DuneBlankPoint(30.0, 120.0)))
        )
        val batch = statsHost.summarize(outs)
        assertEquals(DuneBlankCase.EMPTY, statsHost.dominantDegenerate(batch))
    }

    @Test
    fun `兜底中心列表全部非空`() {
        val outs = listOf(host.normalize(emptyList()), host.normalize(listOf(DuneBlankPoint(30.0, 120.0))))
        val centers = statsHost.fallbackCenters(outs)
        assertEquals(2, centers.size)
        assertNotNull(centers.first())
    }

    @Test
    fun `存在退化样本时标记为真`() {
        val batch = statsHost.summarize(listOf(host.normalize(emptyList())))
        assertTrue(statsHost.hasDegenerate(batch))
    }

    @Test
    fun `有效率与退化率互补`() {
        val outs = listOf(
            host.normalize(listOf(DuneBlankPoint(30.0, 120.0), DuneBlankPoint(31.0, 120.0), DuneBlankPoint(30.0, 121.0))),
            host.normalize(emptyList())
        )
        val batch = statsHost.summarize(outs)
        assertEquals(0.5, batch.validRatio, 1e-9)
        assertEquals(0.5, statsHost.degenerateRatio(batch), 1e-9)
    }

    @Test
    fun `重复单点去重后判单点`() {
        val pts = listOf(DuneBlankPoint(5.0, 5.0), DuneBlankPoint(5.0, 5.0), DuneBlankPoint(5.0, 5.0))
        assertEquals(DuneBlankCase.SINGLE_POINT, host.normalize(pts).case)
    }

    @Test
    fun `单点有效性平面距离可渲染性与标签`() {
        assertTrue(host.isValidPoint(DuneBlankPoint(30.0, 120.0)))
        assertTrue(!host.isValidPoint(DuneBlankPoint(95.0, 120.0)))
        assertTrue(!host.isValidPoint(DuneBlankPoint(30.0, 200.0)))
        val empty = host.normalize(emptyList())
        val single = host.normalize(listOf(DuneBlankPoint(30.0, 120.0)))
        // 空态中心原点 (0,0) 到孤点 (30,120)：sqrt(30²+120²)=sqrt(15300)（DuneBlankHost:150-153）
        assertEquals(123.69316876852982, host.centerDistance(empty, single), 1e-9)
        val normal = host.normalize(listOf(DuneBlankPoint(30.0, 120.0), DuneBlankPoint(31.0, 120.0), DuneBlankPoint(30.0, 121.0)))
        assertTrue(host.isRenderable(normal))
        assertTrue(!host.isRenderable(empty))
        assertEquals("有效轮廓", host.caseLabel(normal))
    }

    @Test
    fun `正常条数退化清单标签与平均中心`() {
        val normal = host.normalize(listOf(DuneBlankPoint(30.0, 120.0), DuneBlankPoint(31.0, 120.0), DuneBlankPoint(30.0, 121.0)))
        val empty = host.normalize(emptyList())
        val batch = statsHost.summarize(listOf(normal, empty))
        assertEquals(1, statsHost.cleanCount(batch))
        assertEquals(1, statsHost.degenerateOutcomes(listOf(normal, empty)).size)
        assertEquals(listOf("空序列"), statsHost.activeDegenerateLabels(batch))
        // normal 中心纬度 (30+31+30)/3=91/3≈30.3333，与空态 0 取均值 91/6≈15.1667（DuneBlankStats:93-95）
        assertEquals(15.166666666666666, statsHost.averageFallbackLat(listOf(empty, normal)), 1e-9)
    }

    @Test
    fun `全退化判定计数行数量与中心范围`() {
        val allBad = statsHost.summarize(listOf(host.normalize(emptyList())))
        assertTrue(statsHost.allDegenerate(allBad))
        assertEquals(7, statsHost.caseRows(allBad).size)
        assertTrue(statsHost.centersInRange(listOf(host.normalize(emptyList()))))
    }
}
