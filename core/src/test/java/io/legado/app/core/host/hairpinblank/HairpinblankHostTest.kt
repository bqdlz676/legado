package io.legado.app.core.host.hairpinblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hairpinblank 测试：覆盖六类兜底（空尺寸 / 零格数 / 负径 / 全 NaN / 极巨 / 极微）、
 * 健康档、有限性保证、幂等、空态与统计画像；兜底条目断言全字段有限、不崩。
 */
class HairpinblankHostTest {

    private val host = HairpinblankHost()

    @Test
    fun `健康输入归 Healthy 且 safe 为真`() {
        val m = host.inspect(2.0, 1.0, 4, 0.5)
        assertEquals(HairpinGuard.Healthy, m.guard)
        assertTrue(m.safe)
        assertEquals(HairpinblankStage.Ready, m.stage)
        assertTrue(m.totalVolume > 0.0)
    }

    @Test
    fun `径高皆零归 EmptySize`() {
        val m = host.inspect(0.0, 0.0, 4, 0.0)
        assertEquals(HairpinGuard.EmptySize, m.guard)
        assertFalse(m.safe)
    }

    @Test
    fun `零格数归 ZeroCells`() {
        val m = host.inspect(2.0, 1.0, 0, 0.0)
        assertEquals(HairpinGuard.ZeroCells, m.guard)
    }

    @Test
    fun `负径归 NegativeDiameter`() {
        val m = host.inspect(-2.0, 1.0, 4, 0.0)
        assertEquals(HairpinGuard.NegativeDiameter, m.guard)
    }

    @Test
    fun `全 NaN 归 AllNaN 且输出全有限`() {
        val m = host.inspect(Double.NaN, Double.NaN, 4, Double.NaN)
        assertEquals(HairpinGuard.AllNaN, m.guard)
        assertTrue(m.diameter.isFinite())
        assertTrue(m.height.isFinite())
        assertTrue(m.filledVolume.isFinite())
        assertTrue(m.totalVolume.isFinite())
    }

    @Test
    fun `超极巨阈值归 ExtremeHuge`() {
        val m = host.inspect(1e16, 1.0, 4, 0.0)
        assertEquals(HairpinGuard.ExtremeHuge, m.guard)
        assertTrue(m.totalVolume == 0.0)
    }

    @Test
    fun `低于极微阈值归 ExtremeTiny`() {
        val m = host.inspect(1e-10, 1.0, 1, 0.0)
        assertEquals(HairpinGuard.ExtremeTiny, m.guard)
    }

    @Test
    fun `兜底结果对象恒非 null`() {
        val cases = listOf(
            host.inspect(0.0, 0.0, 0, 0.0),
            host.inspect(-1.0, -1.0, -2, -1.0),
            host.inspect(Double.NaN, Double.NaN, 0, Double.NaN),
            host.inspect(1e20, 1e20, 1, 1e20),
            host.inspect(1e-12, 1e-12, 1, 1e-12)
        )
        assertEquals(5, cases.size)
        cases.forEach { assertFalse(it.safe) }
    }

    @Test
    fun `负高归 NegativeHeight`() {
        val m = host.inspect(2.0, -3.0, 4, 0.0)
        assertEquals(HairpinGuard.NegativeHeight, m.guard)
    }

    @Test
    fun `单值无穷并入极巨兜底且输出有限`() {
        val m = host.inspect(Double.POSITIVE_INFINITY, 1.0, 4, 0.0)
        assertEquals(HairpinGuard.ExtremeHuge, m.guard)
        assertTrue(m.diameter.isFinite())
        assertTrue(m.fillRatio.isFinite())
    }

    @Test
    fun `极巨条目填充率不出现 NaN`() {
        val m = host.inspect(1e18, 1e18, 100, 1e18)
        assertTrue(m.fillRatio.isFinite())
        assertFalse(m.fillRatio.isNaN())
    }

    @Test
    fun `同一入参两次体检幂等相等`() {
        assertEquals(host.inspect(2.0, 1.0, 4, 0.5), host.inspect(2.0, 1.0, 4, 0.5))
    }

    @Test
    fun `负径优先于空尺寸判定`() {
        // d=-1、h=0 同时像负径与空尺寸，按归因顺序应先记负径
        val m = host.inspect(-1.0, 0.0, 4, 0.0)
        assertEquals(HairpinGuard.NegativeDiameter, m.guard)
    }

    @Test
    fun `空态占位可直接持有不崩`() {
        val empty = HairpinblankModel.Empty
        assertEquals(HairpinblankStage.Empty, empty.stage)
        assertTrue(empty.totalVolume.isFinite())
    }

    @Test
    fun `批量体检逐条透传互不影响`() {
        val inputs = listOf(
            HairpinblankHost.Quad(2.0, 1.0, 4, 0.0),
            HairpinblankHost.Quad(0.0, 0.0, 4, 0.0),
            HairpinblankHost.Quad(2.0, 1.0, 0, 0.0)
        )
        val list = host.inspectAll(inputs)
        assertEquals(3, list.size)
        assertEquals(HairpinGuard.Healthy, list[0].guard)
        assertEquals(HairpinGuard.EmptySize, list[1].guard)
        assertEquals(HairpinGuard.ZeroCells, list[2].guard)
    }

    @Test
    fun `统计画像汇总各兜底档计数`() {
        val models = host.inspectAll(
            listOf(
                HairpinblankHost.Quad(2.0, 1.0, 4, 0.0),
                HairpinblankHost.Quad(0.0, 0.0, 4, 0.0),
                HairpinblankHost.Quad(-1.0, 1.0, 4, 0.0)
            )
        )
        val stats = HairpinblankStats.snapshot(models)
        assertEquals(3, stats.total)
        assertEquals(1, stats.safeCount)
        assertEquals(2, stats.unhealthyCount)
        assertEquals(1, stats.guardCounts[HairpinGuard.EmptySize])
        assertFalse(stats.healthy)
    }

    @Test
    fun `空列表统计回退 Empty 画像`() {
        assertEquals(HairpinblankStats.Empty, HairpinblankStats.snapshot(emptyList()))
    }

    // 对账 · 严重度按四档分级：无碍/缺录/符号错/数值不可用。
    @Test
    fun `severity levels by guard`() {
        assertEquals(0, host.severity(HairpinGuard.Healthy))
        assertEquals(1, host.severity(HairpinGuard.ZeroCells))
        assertEquals(2, host.severity(HairpinGuard.NegativeHeight))
        assertEquals(3, host.severity(HairpinGuard.ExtremeHuge))
    }

    // 边界 · 全健康批次 allSafe 且最急严重度为零；混入负径判待修且严重度二。
    @Test
    fun `all safe and worst severity reflect batch`() {
        val healthy = listOf(host.inspect(2.0, 1.0, 4, 0.5))
        assertTrue(host.allSafe(healthy))
        assertEquals(0, host.worstSeverity(healthy))
        val mixed = healthy + listOf(host.inspect(-1.0, 1.0, 4, 0.0))
        assertFalse(host.allSafe(mixed))
        assertEquals(2, host.worstSeverity(mixed))
    }
}
