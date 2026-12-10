package io.legado.app.core.host.framebreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host/Stats 单测：覆盖空筐、零径、负高、全 NaN、极巨、极微与正常态。
 */
class FrameBreakBlankHostTest {

    private val host = FrameBreakBlankHost()
    private val stats = FrameBreakBlankStats()

    @Test
    fun `全零输入识别为空灯筐`() {
        val r = host.resolve(0.0, 0.0, 0)
        assertEquals(BlankKind.EMPTY_BASKET, r.kind)
        assertTrue(r.fallback)
    }

    @Test
    fun `骨架径为零识别为零径`() {
        val r = host.resolve(0.0, 20.0, 6)
        assertEquals(BlankKind.ZERO_DIAMETER, r.kind)
    }

    @Test
    fun `灯高为负识别为负灯高`() {
        val r = host.resolve(20.0, -3.0, 6)
        assertEquals(BlankKind.NEGATIVE_HEIGHT, r.kind)
    }

    @Test
    fun `径高均 NaN 识别为参数全 NaN`() {
        val r = host.resolve(Double.NaN, Double.NaN, 6)
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    @Test
    fun `单侧非有限径或高仍识别为参数全 NaN 并兜底`() {
        val loneNaN = host.resolve(Double.NaN, 20.0, 6)
        assertEquals(BlankKind.ALL_NAN, loneNaN.kind)
        assertTrue(loneNaN.fallback)
        assertTrue(host.recoveredInRange(loneNaN))

        val loneNegInfHeight = host.resolve(20.0, Double.NEGATIVE_INFINITY, 6)
        assertEquals(BlankKind.ALL_NAN, loneNegInfHeight.kind)
        assertTrue(loneNegInfHeight.fallback)

        val loneNegInfDiameter = host.resolve(Double.NEGATIVE_INFINITY, 20.0, 6)
        assertEquals(BlankKind.ALL_NAN, loneNegInfDiameter.kind)
        assertTrue(loneNegInfDiameter.fallback)
    }

    @Test
    fun `尺寸超上限识别为极巨`() {
        val r = host.resolve(400.0, 30.0, 6)
        assertEquals(BlankKind.OVERSIZE, r.kind)
    }

    @Test
    fun `灯高超上限也识别为极巨`() {
        val r = host.resolve(20.0, 500.0, 6)
        assertEquals(BlankKind.OVERSIZE, r.kind)
    }

    @Test
    fun `尺寸低于下限识别为极微`() {
        val r = host.resolve(0.2, 20.0, 6)
        assertEquals(BlankKind.UNDERSIZE, r.kind)
    }

    @Test
    fun `合法输入为正常态原值回带`() {
        val r = host.resolve(18.0, 24.0, 6)
        assertEquals(BlankKind.NORMAL, r.kind)
        assertFalse(r.fallback)
        assertEquals(18.0, r.recoveredDiameter, 1e-12)
        assertEquals(24.0, r.recoveredHeight, 1e-12)
        assertEquals(6, r.recoveredFaces)
    }

    @Test
    fun `兜底结果字段均非空`() {
        val results = host.resolveAll(
            listOf(
                Triple(0.0, 0.0, 0),
                Triple(20.0, 24.0, 6)
            )
        )
        assertTrue(stats.noNullFields(results))
    }

    @Test
    fun `所有回落值落在标定区间内`() {
        val r = host.resolve(0.0, -1.0, 2)
        assertTrue(host.recoveredInRange(r))
    }

    @Test
    fun `异常条目全部经过缺省兜底`() {
        val r = host.resolve(Double.NaN, Double.NaN, 0)
        assertTrue(r.fallback)
        assertEquals(BLANK_DEFAULT_DIAMETER, r.recoveredDiameter, 1e-12)
        assertEquals(BLANK_DEFAULT_FACES, r.recoveredFaces)
    }

    @Test
    fun `六种类别编号互不相同`() {
        val codes = BlankKind.entries.map { it.code }
        assertEquals(codes.toSet().size, codes.size)
    }

    @Test
    fun `同一入参连续解析结果一致幂等`() {
        assertTrue(stats.idempotent(Triple(0.0, -2.0, 6)))
        assertTrue(stats.idempotent(Triple(20.0, 24.0, 6)))
    }

    @Test
    fun `汇总按类别计数`() {
        val results = host.resolveAll(
            listOf(
                Triple(0.0, 0.0, 0),
                Triple(0.0, 20.0, 6),
                Triple(20.0, -1.0, 6),
                Triple(20.0, 24.0, 6)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(4, summary.total)
        assertEquals(3, summary.fallbackCount)
        assertEquals(1, stats.countKind(results, BlankKind.NORMAL))
    }

    @Test
    fun `六类兜底样本全部覆盖`() {
        val results = host.resolveAll(
            listOf(
                Triple(0.0, 0.0, 0),
                Triple(0.0, 20.0, 6),
                Triple(20.0, -1.0, 6),
                Triple(Double.NaN, Double.NaN, 6),
                Triple(400.0, 30.0, 6),
                Triple(0.2, 20.0, 6)
            )
        )
        assertTrue(stats.allKindsCovered(results))
    }

    @Test
    fun `空筐不被拆成零径异常`() {
        val r = host.resolve(0.0, 0.0, 0)
        assertEquals(BlankKind.EMPTY_BASKET, r.kind)
        assertFalse(r.kind == BlankKind.ZERO_DIAMETER)
    }

    @Test
    fun `边界归属面数夹紧与夹紧策略取值回查`() {
        val atMin = host.resolve(1.0, 20.0, 6)
        assertEquals(BlankKind.UNDERSIZE, atMin.kind)
        val atMax = host.resolve(20.0, 300.0, 6)
        assertEquals(BlankKind.NORMAL, atMax.kind)

        assertEquals(3, host.recoverFaces(2))
        assertEquals(24, host.recoverFaces(30))

        val clamped = host.clampRecover(400.0, 30.0, 6)
        assertEquals(BlankKind.OVERSIZE, clamped.kind)
        assertEquals(300.0, clamped.recoveredDiameter, 1e-12)
        assertTrue(stats.strategyKindConsistent(Triple(400.0, 30.0, 6)))
    }

    @Test
    fun `混合批次严重度可夹紧缺省策略与合格率复算`() {
        val results = host.resolveAll(
            listOf(
                Triple(18.0, 24.0, 6),
                Triple(0.0, 0.0, 0),
                Triple(0.0, 20.0, 6),
                Triple(20.0, -1.0, 6),
                Triple(Double.NaN, Double.NaN, 6),
                Triple(400.0, 30.0, 6),
                Triple(0.2, 20.0, 6)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(7, summary.total)
        assertEquals(6, summary.fallbackCount)
        assertEquals(2, stats.severeCount(results))
        assertEquals(4, stats.clampableCount(results))
        assertEquals(6, stats.defaultStrategyCount(results))
        assertTrue(stats.auditAllPass(results))
    }
}
