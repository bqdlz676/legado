package io.legado.app.core.host.hiltsocketblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试（JUnit4）。
 * 覆盖：六类场景各自的清洗结果、字段非空非 null、有限性、场景码、
 * 幂等、空批统计、分场景计数、面积有限、区间复核、场景识别、均值与主导场景。
 */
class SwordFallbackHostTest {

    private val host = SwordFallbackHost()
    private val stats = SwordFallbackStats()

    private fun request(kind: FallbackKind, len: Double = 0.0, w: Double = 0.0, t: Double = 0.0) =
        FallbackRequest(kind, len, w, t)

    @Test
    fun `空剑身返回默认参照且面积为零`() {
        val resp = host.resolve(request(FallbackKind.EMPTY_BLADE))
        assertEquals(0.0, resp.safeAreaSqMm, 1e-6)
        assertTrue(resp.canonicalLengthMm > 0.0)
        assertEquals(FallbackKind.EMPTY_BLADE.code, resp.code)
    }

    @Test
    fun `零刃宽抬到最小刃宽`() {
        val resp = host.resolve(request(FallbackKind.ZERO_WIDTH, 700.0, 0.0, 3.0))
        assertEquals(FallbackBounds.MIN_WIDTH_MM, resp.canonicalWidthMm, 1e-9)
        assertTrue(resp.safeAreaSqMm > 0.0)
    }

    @Test
    fun `负脊厚取正并落在厚度区间`() {
        val resp = host.resolve(request(FallbackKind.NEGATIVE_SPINE, 700.0, 30.0, -3.0))
        assertTrue(resp.canonicalThicknessMm > 0.0)
        assertTrue(resp.canonicalThicknessMm >= FallbackBounds.MIN_THICKNESS_MM)
    }

    @Test
    fun `全 NaN 替换为默认参照且全部有限`() {
        val resp = host.resolve(
            request(FallbackKind.ALL_NAN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertTrue(resp.canonicalLengthMm.isFinite())
        assertTrue(resp.canonicalWidthMm.isFinite())
        assertTrue(resp.canonicalThicknessMm.isFinite())
        assertEquals(FallbackBounds.DEFAULT_LENGTH_MM, resp.canonicalLengthMm, 1e-9)
    }

    @Test
    fun `极巨超限夹到上限`() {
        val resp = host.resolve(
            request(FallbackKind.OVERSIZED, 3000.0, 200.0, 50.0)
        )
        assertEquals(FallbackBounds.MAX_LENGTH_MM, resp.canonicalLengthMm, 1e-9)
        assertEquals(FallbackBounds.MAX_WIDTH_MM, resp.canonicalWidthMm, 1e-9)
        assertEquals(FallbackBounds.MAX_THICKNESS_MM, resp.canonicalThicknessMm, 1e-9)
    }

    @Test
    fun `极微不足抬到下限`() {
        val resp = host.resolve(
            request(FallbackKind.UNDERSIZED, 1.0, 0.2, 0.1)
        )
        assertEquals(FallbackBounds.MIN_LENGTH_MM, resp.canonicalLengthMm, 1e-9)
        assertEquals(FallbackBounds.MIN_WIDTH_MM, resp.canonicalWidthMm, 1e-9)
        assertEquals(FallbackBounds.MIN_THICKNESS_MM, resp.canonicalThicknessMm, 1e-9)
    }

    @Test
    fun `响应字段均非空且说明不为空白`() {
        val resp = host.resolve(request(FallbackKind.EMPTY_BLADE))
        assertNotNull(resp.message)
        assertTrue(resp.message.isNotBlank())
    }

    @Test
    fun `场景码与场景枚举一致`() {
        FallbackKind.values().forEach { kind ->
            val resp = host.resolve(request(kind))
            assertEquals(kind.code, resp.code)
            assertEquals(kind, resp.kind)
        }
    }

    @Test
    fun `同一请求两次兜底结果一致幂等`() {
        val req = request(FallbackKind.OVERSIZED, 3000.0, 200.0, 50.0)
        val first = host.resolve(req)
        val second = host.resolve(req)
        assertEquals(first.canonicalLengthMm, second.canonicalLengthMm, 1e-9)
        assertEquals(first.safeAreaSqMm, second.safeAreaSqMm, 1e-9)
    }

    @Test
    fun `空批统计全部归零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0.0, summary.sanitizedTotalArea, 1e-6)
        assertEquals(0, summary.finiteFieldCount)
    }

    @Test
    fun `六类场景计数各记一次`() {
        val responses = FallbackKind.values().map { host.resolve(request(it)) }
        val summary = stats.summarize(responses)
        assertEquals(6, summary.totalCount)
        FallbackKind.values().forEach {
            assertEquals(1, summary.countsByKind[it])
        }
    }

    @Test
    fun `安全面积全部有限`() {
        val responses = FallbackKind.values().map { host.resolve(request(it)) }
        responses.forEach { assertTrue(it.safeAreaSqMm.isFinite()) }
    }

    @Test
    fun `清洗后尺寸均在合法区间`() {
        val responses = FallbackKind.values().map { host.resolve(request(it)) }
        val indices = stats.outOfBoundsIndices(responses)
        assertTrue(indices.isEmpty())
    }

    @Test
    fun `识别全 NaN 场景`() {
        assertEquals(
            FallbackKind.ALL_NAN,
            host.detectKind(Double.NaN, Double.NaN, Double.NaN)
        )
    }

    @Test
    fun `识别空剑身场景`() {
        assertEquals(FallbackKind.EMPTY_BLADE, host.detectKind(0.0, 0.0, 0.0))
    }

    @Test
    fun `识别零刃宽场景`() {
        assertEquals(FallbackKind.ZERO_WIDTH, host.detectKind(700.0, 0.0, 3.0))
    }

    @Test
    fun `识别负脊厚场景`() {
        assertEquals(FallbackKind.NEGATIVE_SPINE, host.detectKind(700.0, 30.0, -3.0))
    }

    @Test
    fun `识别极巨与极微场景`() {
        assertEquals(FallbackKind.OVERSIZED, host.detectKind(3000.0, 30.0, 3.0))
        assertEquals(FallbackKind.UNDERSIZED, host.detectKind(1.0, 30.0, 3.0))
    }

    @Test
    fun `平均安全面积非负`() {
        val responses = FallbackKind.values().map { host.resolve(request(it)) }
        assertTrue(stats.averageSafeArea(responses) >= 0.0)
    }

    @Test
    fun `主导场景被识别`() {
        val responses = listOf(
            host.resolve(request(FallbackKind.ZERO_WIDTH, 700.0, 0.0, 3.0)),
            host.resolve(request(FallbackKind.ZERO_WIDTH, 600.0, 0.0, 2.0)),
            host.resolve(request(FallbackKind.EMPTY_BLADE))
        )
        assertEquals(FallbackKind.ZERO_WIDTH, stats.dominantKind(responses))
    }

    // 对账 · 单类计数与占比：两条零刃宽、一条空剑身，占比三分之二。
    @Test
    fun `count and ratio per kind`() {
        val responses = listOf(
            host.resolve(request(FallbackKind.ZERO_WIDTH, 700.0, 0.0, 3.0)),
            host.resolve(request(FallbackKind.ZERO_WIDTH, 600.0, 0.0, 2.0)),
            host.resolve(request(FallbackKind.EMPTY_BLADE))
        )
        assertEquals(2, stats.countOf(FallbackKind.ZERO_WIDTH, responses))
        assertEquals(2.0 / 3.0, stats.ratioOf(FallbackKind.ZERO_WIDTH, responses), 1e-9)
        assertEquals(setOf(1, 2), stats.presentCodes(responses))
    }

    // 对账 · 场景码反查：码二回零刃宽，无匹配回 null。
    @Test
    fun `kind from code and null for unknown`() {
        assertEquals(FallbackKind.ZERO_WIDTH, host.kindFromCode(2))
        assertTrue(host.kindFromCode(99) == null)
    }
}
