package io.legado.app.core.host.stemcrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host 测试：空斗身、零钵深、负柄长、全 NaN、极巨、极微各返回确定对象，
 * 禁止 null、禁止抛异常；另覆盖幂等、分支归属、夹紧比例与空态统计。
 */
class StemCrackBlankHostTest {

    private val host = StemCrackBlankHost()
    private val stats = StemCrackBlankStats()

    @Test
    fun emptyBodyNonNullDefaults() {
        val result = host.emptyBody()
        assertEquals(BlankCase.EMPTY_BODY.code, result.caseCode)
        assertEquals(BLANK_DEFAULT_DIAMETER, result.diameterMm, 1e-9)
        assertEquals(BLANK_DEFAULT_DEPTH, result.depthMm, 1e-9)
        assertEquals(BLANK_DEFAULT_STEM, result.stemLengthMm, 1e-9)
    }

    @Test
    fun zeroDepthClampedToMin() {
        val result = host.zeroDepth()
        assertEquals(BlankCase.ZERO_DEPTH.code, result.caseCode)
        assertEquals(BLANK_DEPTH_MIN, result.depthMm, 1e-9)
        assertTrue(result.clamped)
    }

    @Test
    fun negativeStemClampedToMin() {
        val result = host.negativeStem()
        assertEquals(BlankCase.NEGATIVE_STEM.code, result.caseCode)
        assertEquals(BLANK_STEM_MIN, result.stemLengthMm, 1e-9)
        assertTrue(result.clamped)
    }

    @Test
    fun allNaNReturnsDefaults() {
        val result = host.allNaN()
        assertEquals(BlankCase.ALL_NAN.code, result.caseCode)
        assertEquals(BLANK_DEFAULT_DIAMETER, result.diameterMm, 1e-9)
        assertEquals(BLANK_DEFAULT_DEPTH, result.depthMm, 1e-9)
        assertEquals(BLANK_DEFAULT_STEM, result.stemLengthMm, 1e-9)
    }

    @Test
    fun overLargeClampedToMax() {
        val result = host.overLarge()
        assertEquals(BlankCase.OVER_LARGE.code, result.caseCode)
        assertEquals(BLANK_DIAMETER_MAX, result.diameterMm, 1e-9)
        assertEquals(BLANK_DEPTH_MAX, result.depthMm, 1e-9)
        assertEquals(BLANK_STEM_MAX, result.stemLengthMm, 1e-9)
        assertTrue(result.clamped)
    }

    @Test
    fun underMicroClampedToMin() {
        val result = host.underMicro()
        assertEquals(BlankCase.UNDER_MICRO.code, result.caseCode)
        assertEquals(BLANK_DIAMETER_MIN, result.diameterMm, 1e-9)
        assertEquals(BLANK_DEPTH_MIN, result.depthMm, 1e-9)
        assertEquals(BLANK_STEM_MIN, result.stemLengthMm, 1e-9)
        assertTrue(result.clamped)
    }

    @Test
    fun resolveEmptyBodyBranch() {
        val result = host.resolve(BlankInput(0.0, 0.0, 0.0))
        assertEquals(BlankCase.EMPTY_BODY.code, result.caseCode)
        assertFalse(result.diameterMm.isNaN())
    }

    @Test
    fun resolveAllNaNBranch() {
        val result = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankCase.ALL_NAN.code, result.caseCode)
        assertFalse(result.depthMm.isNaN())
    }

    @Test
    fun idempotentResolve() {
        val input = BlankInput(-3.0, 0.0, Double.NaN)
        assertTrue(host.resolveTwiceEqual(input))
        assertEquals(host.resolve(input), host.resolve(input))
    }

    @Test
    fun noNullFields() {
        val result = host.resolve(BlankInput(0.0, -1.0, 500.0))
        assertTrue(result.caseLabel.isNotEmpty())
        assertTrue(result.note.isNotEmpty())
        assertFalse(result.diameterMm.isNaN())
        assertFalse(result.depthMm.isNaN())
        assertFalse(result.stemLengthMm.isNaN())
    }

    @Test
    fun caseCodesMatchEnum() {
        assertEquals(6, BlankCase.values().size)
        BlankCase.values().forEach { case ->
            val factory = when (case) {
                BlankCase.EMPTY_BODY -> host.emptyBody()
                BlankCase.ZERO_DEPTH -> host.zeroDepth()
                BlankCase.NEGATIVE_STEM -> host.negativeStem()
                BlankCase.ALL_NAN -> host.allNaN()
                BlankCase.OVER_LARGE -> host.overLarge()
                BlankCase.UNDER_MICRO -> host.underMicro()
            }
            assertEquals(case.code, factory.caseCode)
            assertEquals(case.label, factory.caseLabel)
        }
    }

    @Test
    fun statsTallySixBranches() {
        val canonicals = listOf(
            host.emptyBody(),
            host.zeroDepth(),
            host.negativeStem(),
            host.allNaN(),
            host.overLarge(),
            host.underMicro(),
        )
        val summary = stats.summarize(canonicals)
        assertEquals(6, summary.total)
        assertEquals(6, summary.caseTally.size)
        assertEquals(1.0 / 6.0, stats.caseRatio(summary, BlankCase.OVER_LARGE.code), 1e-9)
    }

    @Test
    fun clampedRatio() {
        val canonicals = listOf(host.emptyBody(), host.zeroDepth(), host.overLarge())
        val summary = stats.summarize(canonicals)
        assertEquals(2, summary.clampedCount)
        assertEquals(2.0 / 3.0, stats.clampedRatio(summary), 1e-9)
    }

    @Test
    fun legalInputPassesThrough() {
        val result = host.resolve(BlankInput(12.0, 30.0, 90.0))
        assertEquals(0, result.caseCode)
        assertFalse(result.clamped)
        assertEquals(12.0, result.diameterMm, 1e-9)
    }

    @Test
    fun factoriesDeterministicEqual() {
        assertEquals(host.overLarge(), host.overLarge())
        assertEquals(host.underMicro(), host.underMicro())
        assertEquals(host.allNaN(), host.allNaN())
    }

    @Test
    fun statsEmptyBatchDeterministic() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, stats.clampedRatio(summary), 1e-9)
        assertEquals(0.0, summary.averageDiameterMm, 1e-9)
    }
}
