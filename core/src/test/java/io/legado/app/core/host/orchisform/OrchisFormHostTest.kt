package io.legado.app.core.host.orchisform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰纹形态单测：正常（均值 / 众数 / 密度 / 镜像 / 旋转）、边界（空 / 单样本 / 极大 / 全零）、
 * 非法（NaN / 负间距 / 角度越界）、幂等与空态六类齐，断言均为具体值。
 */
class OrchisFormHostTest {

    private val host = OrchisFormHost()
    private val funnel = OrchisFormStatsFunnel()

    @Test
    fun `four samples compute mean gap density and mirror symmetry`() {
        val samples = listOf(
            FormSample(10.0, 0.0),
            FormSample(10.0, 60.0),
            FormSample(20.0, 120.0),
            FormSample(20.0, 180.0),
        )
        val state = host.analyze(samples, 1700000001000L)
        assertTrue(state is FormState.Ready)
        val model = (state as FormState.Ready).model
        assertEquals(15.0, model.meanGap, 1e-9)
        assertEquals(10.0, model.repeatPeriod, 1e-9)
        assertEquals(4.0 / 15.0, model.density, 1e-9)
        assertEquals(SymmetryKind.MIRROR, model.symmetry)
        assertEquals(180.0, model.angleSpread, 1e-9)
    }

    @Test
    fun `repeat period picks the mode gap ties broken by smaller value`() {
        val samples = listOf(
            FormSample(5.0, 0.0),
            FormSample(5.0, 30.0),
            FormSample(5.0, 60.0),
            FormSample(12.0, 90.0),
        )
        val model = (host.analyze(samples, 1700000001001L) as FormState.Ready).model
        assertEquals(5.0, model.repeatPeriod, 1e-9)
    }

    @Test
    fun `density equals sample count divided by mean gap`() {
        val samples = listOf(
            FormSample(2.0, 0.0),
            FormSample(2.0, 10.0),
            FormSample(2.0, 20.0),
            FormSample(2.0, 30.0),
        )
        val model = (host.analyze(samples, 1700000001002L) as FormState.Ready).model
        assertEquals(2.0, model.density, 1e-9)
    }

    @Test
    fun `mirror pair angles summing one eighty are recognized`() {
        val samples = listOf(
            FormSample(10.0, 0.0),
            FormSample(10.0, 180.0),
            FormSample(10.0, 90.0),
            FormSample(10.0, 90.0),
        )
        val model = (host.analyze(samples, 1700000001003L) as FormState.Ready).model
        assertEquals(SymmetryKind.MIRROR, model.symmetry)
    }

    @Test
    fun `three equal spaced angles are rotational symmetry`() {
        val samples = listOf(
            FormSample(10.0, 0.0),
            FormSample(10.0, 120.0),
            FormSample(10.0, 240.0),
        )
        val model = (host.analyze(samples, 1700000001004L) as FormState.Ready).model
        assertEquals(SymmetryKind.ROTATIONAL, model.symmetry)
    }

    @Test
    fun `irregular angles fall back to none symmetry`() {
        val samples = listOf(
            FormSample(10.0, 10.0),
            FormSample(10.0, 40.0),
            FormSample(10.0, 90.0),
        )
        val model = (host.analyze(samples, 1700000001005L) as FormState.Ready).model
        assertEquals(SymmetryKind.NONE, model.symmetry)
    }

    @Test
    fun `empty sample list lands in empty state with suggestion`() {
        val state = host.analyze(emptyList(), 1700000001006L)
        assertTrue(state is FormState.Empty)
        val empty = state as FormState.Empty
        assertEquals("sample_list_empty", empty.reason)
        assertEquals(1700000001006L, empty.nowMs)
    }

    @Test
    fun `single sample degrades as too few samples`() {
        val state = host.analyze(listOf(FormSample(10.0, 0.0)), 1700000001007L)
        assertTrue(state is FormState.Degraded)
        assertEquals("too_few_samples", (state as FormState.Degraded).reason)
    }

    @Test
    fun `NaN gap fails with sample index`() {
        val samples = listOf(
            FormSample(10.0, 0.0),
            FormSample(Double.NaN, 30.0),
        )
        val state = host.analyze(samples, 1700000001008L)
        assertTrue(state is FormState.Failed)
        val failed = state as FormState.Failed
        assertEquals("gap_nan", failed.reason)
        assertEquals(1, failed.index)
    }

    @Test
    fun `infinite gap fails with sample index`() {
        val samples = listOf(
            FormSample(10.0, 0.0),
            FormSample(Double.POSITIVE_INFINITY, 30.0),
        )
        val state = host.analyze(samples, 1700000001014L)
        assertTrue(state is FormState.Failed)
        val failed = state as FormState.Failed
        assertEquals("gap_infinite", failed.reason)
        assertEquals(1, failed.index)
    }

    @Test
    fun `negative gap fails with sample index`() {
        val state = host.analyze(listOf(FormSample(-4.0, 0.0)), 1700000001009L)
        val failed = state as FormState.Failed
        assertEquals("gap_negative", failed.reason)
        assertEquals(0, failed.index)
    }

    @Test
    fun `angle at three sixty fails out of range`() {
        val state = host.analyze(listOf(FormSample(10.0, 360.0)), 1700000001010L)
        val failed = state as FormState.Failed
        assertEquals("angle_out_of_range", failed.reason)
    }

    @Test
    fun `negative angle fails out of range`() {
        val state = host.analyze(listOf(FormSample(10.0, -1.0)), 1700000001011L)
        assertEquals("angle_out_of_range", (state as FormState.Failed).reason)
    }

    @Test
    fun `huge spacing still stays ready`() {
        val samples = listOf(
            FormSample(999999.0, 0.0),
            FormSample(999999.0, 10.0),
            FormSample(999999.0, 20.0),
            FormSample(999999.0, 30.0),
        )
        assertTrue(host.analyze(samples, 1700000001012L) is FormState.Ready)
    }

    @Test
    fun `all zero gap degrades without infinite density`() {
        val samples = listOf(FormSample(0.0, 0.0), FormSample(0.0, 90.0))
        val state = host.analyze(samples, 1700000001013L)
        assertTrue(state is FormState.Degraded)
        val model = (state as FormState.Degraded).model
        assertEquals("gap_all_zero", state.reason)
        assertEquals(0.0, model.density, 1e-9)
    }

    @Test
    fun `analysis is idempotent for the same input`() {
        val samples = listOf(
            FormSample(10.0, 0.0),
            FormSample(10.0, 60.0),
            FormSample(20.0, 120.0),
            FormSample(20.0, 180.0),
        )
        val first = host.analyze(samples, 1700000001014L)
        val second = host.analyze(samples, 1700000001014L)
        assertEquals(first, second)
    }

    @Test
    fun `funnel tallies four states and symmetry counts`() {
        val items = listOf(
            host.analyze(
                listOf(
                    FormSample(10.0, 0.0),
                    FormSample(10.0, 60.0),
                    FormSample(20.0, 120.0),
                    FormSample(20.0, 180.0),
                ),
                1700000001015L,
            ),
            host.analyze(listOf(FormSample(0.0, 0.0), FormSample(0.0, 90.0)), 1700000001016L),
            host.analyze(emptyList(), 1700000001017L),
            host.analyze(listOf(FormSample(-1.0, 0.0)), 1700000001018L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.mirrorCount)
    }

    @Test
    fun `empty funnel reports zero snapshot keys`() {
        val snapshot = OrchisFormStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["mirrorCount"])
        assertEquals(0, snapshot["rotationalCount"])
    }
}
