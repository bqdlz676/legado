package io.legado.app.core.host.bellclockblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底测试：六类判定、级别映射、安全归一、批量统计逐条覆盖。 */
class BlankHostTest {

    private val host = BlankHost()
    private val stats = BlankStats()

    @Test
    fun empty_vessel_nulls() {
        val r = host.resolve(BlankInput(null, null, null, ""))
        assertEquals(BlankKind.EMPTY_VESSEL, r.kind)
        assertEquals(BlankLevel.DEGRADED, r.level)
    }

    @Test
    fun zero_orifice() {
        val r = host.resolve(BlankInput(1.0, 1.0, 0.0, ""))
        assertEquals(BlankKind.ZERO_ORIFICE, r.kind)
        assertEquals(BlankLevel.DEGRADED, r.level)
    }

    @Test
    fun negative_height() {
        val r = host.resolve(BlankInput(1.0, -1.0, 0.1, ""))
        assertEquals(BlankKind.NEGATIVE_HEIGHT, r.kind)
        assertEquals(BlankLevel.DEGRADED, r.level)
    }

    @Test
    fun all_nan() {
        val r = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN, ""))
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BlankLevel.DEGRADED, r.level)
    }

    @Test
    fun oversize() {
        val r = host.resolve(BlankInput(2e6, 1.0, 0.1, ""))
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(BlankLevel.WATCH, r.level)
    }

    @Test
    fun tiny() {
        val r = host.resolve(BlankInput(1e-6, 1.0, 0.1, ""))
        assertEquals(BlankKind.TINY, r.kind)
        assertEquals(BlankLevel.WATCH, r.level)
    }

    @Test
    fun normal_input() {
        val r = host.resolve(BlankInput(2.0, 1.0, 0.2, ""))
        assertEquals(BlankKind.NORMAL, r.kind)
        assertEquals(BlankLevel.NORMAL, r.level)
    }

    @Test
    fun report_fields_nonnull() {
        val r = host.resolve(BlankInput(null, null, null, ""))
        assertNotNull(r.message)
        assertNotNull(r.advice)
        assertNotNull(r.code)
    }

    @Test
    fun safe_values_finite() {
        val r = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN, ""))
        assertTrue(r.safeDiameter.isFinite())
        assertTrue(r.safeHeight.isFinite())
        assertTrue(r.safeOrifice.isFinite())
    }

    @Test
    fun oversize_clamped_to_max() {
        val r = host.resolve(BlankInput(2e6, 1.0, 0.1, ""))
        assertEquals(BlankBoundary.MAX_VALUE, r.safeDiameter, 1e-9)
    }

    @Test
    fun tiny_clamped_to_min() {
        val r = host.resolve(BlankInput(1e-6, 1.0, 0.1, ""))
        assertEquals(BlankBoundary.MIN_VALUE, r.safeDiameter, 1e-9)
    }

    @Test
    fun negative_height_clamped_zero() {
        val r = host.resolve(BlankInput(1.0, -1.0, 0.1, ""))
        assertEquals(0.0, r.safeHeight, 1e-9)
    }

    @Test
    fun resolve_idempotent() {
        val input = BlankInput(2e6, 1.0, 0.1, "")
        val a = host.resolve(input)
        val b = host.resolve(input)
        assertEquals(a.kind, b.kind)
        assertEquals(a.safeDiameter, b.safeDiameter, 1e-9)
    }

    @Test
    fun degraded_level_for_four_bad_kinds() {
        val inputs = listOf(
            BlankInput(null, null, null, ""),
            BlankInput(1.0, 1.0, 0.0, ""),
            BlankInput(1.0, -1.0, 0.1, ""),
            BlankInput(Double.NaN, Double.NaN, Double.NaN, "")
        )
        for (input in inputs) {
            assertEquals(BlankLevel.DEGRADED, host.resolve(input).level)
        }
    }

    @Test
    fun watch_level_for_extremes() {
        assertEquals(BlankLevel.WATCH, host.resolve(BlankInput(2e6, 1.0, 0.1, "")).level)
        assertEquals(BlankLevel.WATCH, host.resolve(BlankInput(1.0, 1e-6, 0.1, "")).level)
    }

    @Test
    fun stats_counts_levels() {
        val reports = host.resolveAll(
            listOf(
                BlankInput(2.0, 1.0, 0.2, ""),
                BlankInput(2e6, 1.0, 0.1, ""),
                BlankInput(null, null, null, "")
            )
        )
        val report = stats.analyze(reports)
        assertEquals(3, report.total)
        assertEquals(1, report.normalCount)
        assertEquals(1, report.watchCount)
        assertEquals(1, report.degradedCount)
    }

    @Test
    fun stats_finite_ratio_full() {
        val reports = host.resolveAll(
            listOf(
                BlankInput(2.0, 1.0, 0.2, ""),
                BlankInput(Double.NaN, Double.NaN, Double.NaN, "")
            )
        )
        val report = stats.analyze(reports)
        assertEquals(1.0, report.finiteRatio, 1e-9)
    }

    @Test
    fun stats_empty_report() {
        val report = stats.analyze(emptyList())
        assertEquals(0, report.total)
        assertEquals(0.0, report.finiteRatio, 1e-9)
        assertTrue(report.adviceList.isEmpty())
    }

    @Test
    fun resolve_all_order_preserved() {
        val inputs = listOf(
            BlankInput(2.0, 1.0, 0.2, ""),
            BlankInput(1.0, 1.0, 0.0, "")
        )
        val reports = host.resolveAll(inputs)
        assertEquals(BlankKind.NORMAL, reports[0].kind)
        assertEquals(BlankKind.ZERO_ORIFICE, reports[1].kind)
    }

    @Test
    fun advice_present_for_each_kind() {
        val inputs = listOf(
            BlankInput(null, null, null, ""),
            BlankInput(1.0, 1.0, 0.0, ""),
            BlankInput(1.0, -1.0, 0.1, ""),
            BlankInput(Double.NaN, Double.NaN, Double.NaN, ""),
            BlankInput(2e6, 1.0, 0.1, ""),
            BlankInput(1e-6, 1.0, 0.1, "")
        )
        for (input in inputs) {
            assertTrue(host.resolve(input).advice.isNotBlank())
        }
    }

    @Test
    fun presenceAndLevelJudgement() {
        val input = BlankInput(1.0, null, 0.1, "")
        val presence = host.presence(input)
        assertTrue(presence.diameterPresent)
        assertTrue(!presence.heightPresent)
        assertTrue(presence.orificePresent)
        assertEquals(2, presence.count())
        assertTrue(host.isDegraded(BlankKind.EMPTY_VESSEL))
        assertFalse(host.isDegraded(BlankKind.NORMAL))
        assertTrue(host.isWatch(BlankKind.OVERSIZE))
        assertFalse(host.isWatch(BlankKind.NORMAL))
    }

    @Test
    fun kindLabelAllKindsDefaultsAndSnapshot() {
        assertEquals("正常", host.kindLabel(BlankKind.NORMAL))
        assertEquals(7, host.allKinds().size)
        val defaults = host.defaults()
        assertEquals(BlankBoundary.DEFAULT_DIAMETER, defaults.first, 1e-9)
        assertEquals(BlankBoundary.DEFAULT_HEIGHT, defaults.second, 1e-9)
        assertEquals(BlankBoundary.DEFAULT_ORIFICE, defaults.third, 1e-9)
        val snap = host.thresholdSnapshot()
        assertEquals(BlankBoundary.MAX_VALUE, snap.maxValue, 1e-9)
        assertEquals(BlankBoundary.MIN_VALUE, snap.minValue, 1e-9)
    }

    @Test
    fun statsRatiosAdviceAndFollowUp() {
        val reports = host.resolveAll(
            listOf(
                BlankInput(2.0, 1.0, 0.2, ""),
                BlankInput(2e6, 1.0, 0.1, ""),
                BlankInput(null, null, null, "")
            )
        )
        val report = stats.analyze(reports)
        assertEquals(1.0 / 3.0, report.normalRatio, 1e-9)
        assertEquals(1.0 / 3.0, report.watchRatio, 1e-9)
        assertEquals(1.0 / 3.0, report.degradedRatio, 1e-9)
        assertEquals(3, report.adviceCount)
        assertEquals(3, report.distinctKindCount)
        assertTrue(report.followUpNeeded)
        assertEquals(1, report.oversizeCount)
        assertEquals(0, report.tinyCount)
        assertEquals(BlankKind.EMPTY_VESSEL, report.degradedKinds.single())
        assertTrue(stats.needsFollowUp(report).isNotEmpty())
    }

    @Test
    fun `max and min equal edges stay normal`() {
        val r = host.resolve(BlankInput(BlankBoundary.MAX_VALUE, BlankBoundary.MIN_VALUE, 0.2, ""))
        assertEquals(BlankKind.NORMAL, r.kind)
        assertEquals(BlankLevel.NORMAL, r.level)
    }

    @Test
    fun `single infinite value falls into non finite degraded`() {
        val r = host.resolve(BlankInput(1.0, Double.POSITIVE_INFINITY, 0.1, ""))
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BlankLevel.DEGRADED, r.level)
    }
}
