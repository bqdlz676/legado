package io.legado.app.core.host.brewvatblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * brewvatblank 测试：六种残缺 / 越界输入逐一归类与修复、正常标本不修复、
 * 修复值落区间、幂等、空态汇总与器量估算兜底。
 */
class BrewvatBlankHostTest {

    private val host = BrewvatBlankHost()
    private val stats = BrewvatBlankStats()

    @Test
    fun `空酒器三件全零归为空酒器来源`() {
        val fallback = host.safeguard(0.0, 0.0, 0.0)
        assertEquals(BrewvatBlankSource.EMPTY, fallback.source)
        assertEquals(BrewvatBlankErrorCode.EMPTY_INPUT, fallback.errorCode)
    }

    @Test
    fun `零口径归为零口径来源`() {
        val fallback = host.safeguard(12.0, 0.0, 9.0)
        assertEquals(BrewvatBlankSource.ZERO_MOUTH, fallback.source)
        assertEquals(BrewvatBlankErrorCode.ZERO_MOUTH, fallback.errorCode)
    }

    @Test
    fun `负腹径归为负腹径来源`() {
        val fallback = host.safeguard(12.0, 6.0, -3.0)
        assertEquals(BrewvatBlankSource.NEG_BELLY, fallback.source)
        assertEquals(BrewvatBlankErrorCode.NEGATIVE_BELLY, fallback.errorCode)
    }

    @Test
    fun `参数全 NaN 归为全 NaN 来源`() {
        val fallback = host.safeguard(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BrewvatBlankSource.ALL_NAN, fallback.source)
        assertEquals(BrewvatBlankErrorCode.ALL_NAN, fallback.errorCode)
    }

    @Test
    fun `超上限高度归为极巨来源并压回上限`() {
        val fallback = host.safeguard(200.0, 6.0, 9.0)
        assertEquals(BrewvatBlankSource.EXTREME_HIGH, fallback.source)
        assertEquals(BrewvatBlankErrorCode.OVER_LIMIT, fallback.errorCode)
        assertEquals(BrewvatBlankFallback.HEIGHT_MAX, fallback.heightCm, 1e-9)
    }

    @Test
    fun `负高度归为极微来源`() {
        val fallback = host.safeguard(-5.0, 6.0, 9.0)
        assertEquals(BrewvatBlankSource.EXTREME_LOW, fallback.source)
        assertEquals(BrewvatBlankErrorCode.UNDER_LIMIT, fallback.errorCode)
    }

    @Test
    fun `局部 NaN 归为极微来源`() {
        val fallback = host.safeguard(Double.NaN, 6.0, 9.0)
        assertEquals(BrewvatBlankSource.EXTREME_LOW, fallback.source)
    }

    @Test
    fun `正常输入不触发修复`() {
        val fallback = host.safeguard(12.0, 6.0, 9.0)
        assertEquals(BrewvatBlankSource.NORMAL, fallback.source)
        assertEquals(BrewvatBlankErrorCode.OK, fallback.errorCode)
        assertTrue(!fallback.repaired)
    }

    @Test
    fun `兜底结果永不为 null`() {
        assertNotNull(host.safeguard(Double.NaN, -1.0, 200.0))
    }

    @Test
    fun `同一输入两次兜底来源一致幂等`() {
        val first = host.safeguard(0.0, 0.0, 0.0)
        val second = host.safeguard(0.0, 0.0, 0.0)
        assertEquals(first.source, second.source)
        assertEquals(first.heightCm, second.heightCm, 1e-9)
        assertEquals(first.mouthDiameterCm, second.mouthDiameterCm, 1e-9)
        assertEquals(first.bellyDiameterCm, second.bellyDiameterCm, 1e-9)
    }

    @Test
    fun `空酒器修复为默认盏型数值`() {
        val fallback = host.safeguard(0.0, 0.0, 0.0)
        assertEquals(BrewvatBlankFallback.DEFAULT_HEIGHT, fallback.heightCm, 1e-9)
        assertEquals(BrewvatBlankFallback.DEFAULT_MOUTH, fallback.mouthDiameterCm, 1e-9)
        assertEquals(BrewvatBlankFallback.DEFAULT_BELLY, fallback.bellyDiameterCm, 1e-9)
    }

    @Test
    fun `修复值全部落在有效区间内`() {
        val fallback = host.safeguard(500.0, 80.0, -20.0)
        assertTrue(fallback.heightCm in 0.0..BrewvatBlankFallback.HEIGHT_MAX)
        assertTrue(fallback.mouthDiameterCm in 0.0..BrewvatBlankFallback.MOUTH_MAX)
        assertTrue(fallback.bellyDiameterCm in 0.0..BrewvatBlankFallback.BELLY_MAX)
    }

    @Test
    fun `负腹径修复为默认腹径`() {
        val fallback = host.safeguard(12.0, 6.0, -3.0)
        assertEquals(BrewvatBlankFallback.DEFAULT_BELLY, fallback.bellyDiameterCm, 1e-9)
    }

    @Test
    fun `来源归类计数与输入一致`() {
        val items = listOf(
            host.safeguard(0.0, 0.0, 0.0),
            host.safeguard(12.0, 0.0, 9.0),
            host.safeguard(12.0, 6.0, -3.0),
            host.safeguard(12.0, 6.0, 9.0)
        )
        val dist = stats.sourceDistribution(items)
        assertEquals(1, dist[BrewvatBlankSource.EMPTY])
        assertEquals(1, dist[BrewvatBlankSource.ZERO_MOUTH])
        assertEquals(1, dist[BrewvatBlankSource.NEG_BELLY])
        assertEquals(1, dist[BrewvatBlankSource.NORMAL])
    }

    @Test
    fun `修复标本计数排除正常标本`() {
        val items = listOf(
            host.safeguard(0.0, 0.0, 0.0),
            host.safeguard(12.0, 6.0, 9.0)
        )
        assertEquals(1, stats.repairedCount(items))
    }

    @Test
    fun `空标本列表不判为全修复`() {
        assertTrue(!stats.allRepaired(emptyList()))
    }

    @Test
    fun `修复后器量估算为正`() {
        val fallback = host.safeguard(0.0, 0.0, 0.0)
        assertTrue(stats.estimateVolumeMl(fallback) > 0.0)
    }

    @Test
    fun `非有限标本估算回落零`() {
        val fallback = BrewvatBlankFallback(
            Double.NaN, 6.0, 9.0,
            BrewvatBlankSource.EXTREME_LOW, true, BrewvatBlankErrorCode.UNDER_LIMIT, "t"
        )
        assertEquals(0.0, stats.estimateVolumeMl(fallback), 1e-9)
    }

    @Test
    fun `错误码计数与来源一一对应`() {
        val items = listOf(
            host.safeguard(Double.NaN, Double.NaN, Double.NaN),
            host.safeguard(200.0, 6.0, 9.0)
        )
        val codes = stats.errorCodeCount(items)
        assertEquals(1, codes[BrewvatBlankErrorCode.ALL_NAN])
        assertEquals(1, codes[BrewvatBlankErrorCode.OVER_LIMIT])
    }

    @Test
    fun `极巨腹径压回腹径上限`() {
        val fallback = host.safeguard(12.0, 6.0, 300.0)
        assertEquals(BrewvatBlankFallback.BELLY_MAX, fallback.bellyDiameterCm, 1e-9)
    }
}
