package io.legado.app.core.host.steamer

import io.legado.app.core.host.steamer.SteamerModel.Companion.CODE_NONFINITE
import io.legado.app.core.host.steamer.SteamerModel.Companion.CODE_OK
import io.legado.app.core.host.steamer.SteamerModel.Companion.CODE_OUT_OF_RANGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 火候落阶测试：覆盖五档正常区间、四个边界值的高阶归属、NaN/越界兜底、幂等与批次汇总。
 * 边界口径：左闭右开，120/180/240/300 归右侧高阶。
 */
class SteamerHostTest {

    private val host = SteamerHost()
    private val aggregator = SteamerStatsAggregator()

    @Test
    fun resolve_belowFirstBoundary_microFire() {
        val model = host.resolve(119.999)
        assertEquals(CODE_OK, model.code)
        assertEquals(0, model.stepIndex)
        assertEquals("微火", model.stepName)
    }

    @Test
    fun resolve_boundary120_belongsToHigher_stepFire() {
        // 恰在 120：归高阶文火，不归微火。
        val model = host.resolve(120.0)
        assertEquals(1, model.stepIndex)
        assertEquals("文火", model.stepName)
    }

    @Test
    fun resolve_between120And180_stepFire() {
        val model = host.resolve(150.0)
        assertEquals(1, model.stepIndex)
    }

    @Test
    fun resolve_boundary180_belongsToHigher_midFire() {
        val model = host.resolve(180.0)
        assertEquals(2, model.stepIndex)
        assertEquals("中火", model.stepName)
    }

    @Test
    fun resolve_between180And240_midFire() {
        val model = host.resolve(210.0)
        assertEquals(2, model.stepIndex)
    }

    @Test
    fun resolve_boundary240_belongsToHigher_strongFire() {
        val model = host.resolve(240.0)
        assertEquals(3, model.stepIndex)
        assertEquals("武火", model.stepName)
    }

    @Test
    fun resolve_between240And300_strongFire() {
        val model = host.resolve(270.0)
        assertEquals(3, model.stepIndex)
    }

    @Test
    fun resolve_boundary300_belongsToHigher_blazeFire() {
        val model = host.resolve(300.0)
        assertEquals(4, model.stepIndex)
        assertEquals("猛火", model.stepName)
    }

    @Test
    fun resolve_above300_blazeFire() {
        val model = host.resolve(400.0)
        assertEquals(4, model.stepIndex)
    }

    @Test
    fun resolve_nan_returnsFallbackNoThrow() {
        val model = host.resolve(Double.NaN)
        assertEquals(CODE_NONFINITE, model.code)
        assertTrue(!model.isResolved)
    }

    @Test
    fun resolve_belowRange_returnsFallback() {
        val model = host.resolve(-100.0)
        assertEquals(CODE_OUT_OF_RANGE, model.code)
    }

    @Test
    fun resolve_aboveRange_returnsFallback() {
        val model = host.resolve(600.0)
        assertEquals(CODE_OUT_OF_RANGE, model.code)
    }

    // 量程边界：判定式 `temp < MIN_TEMP || temp > MAX_TEMP`（Host:32），包容性；
    // 手算 -20.0 恰等于下限、500.0 恰等于上限，均不命中越界分支，落阶成功。
    @Test
    fun resolve_atLowerRangeBoundary_resolvesMicroFire() {
        val model = host.resolve(-20.0)
        assertEquals(CODE_OK, model.code)
        assertEquals(0, model.stepIndex)
        assertEquals("微火", model.stepName)
    }

    @Test
    fun resolve_atUpperRangeBoundary_resolvesBlazeFire() {
        val model = host.resolve(500.0)
        assertEquals(CODE_OK, model.code)
        assertEquals(4, model.stepIndex)
        assertEquals("猛火", model.stepName)
    }

    @Test
    fun resolve_idempotent() {
        val first = host.resolve(210.0)
        val second = host.reresolve(first)
        assertEquals(first.stepIndex, second.stepIndex)
        assertEquals(first.temperature, second.temperature, 1e-9)
    }

    @Test
    fun stats_emptyBatch_allZero() {
        val stats = aggregator.summarize(emptyList())
        assertEquals(0, stats.count)
        assertEquals(0, stats.resolvedCount)
        assertEquals(-1, stats.dominantIndex)
    }

    @Test
    fun stats_tallyCountsPerStep() {
        val items = host.resolveAll(listOf(100.0, 150.0, 210.0, 270.0, 350.0))
        val stats = aggregator.summarize(items)
        assertEquals(5, stats.resolvedCount)
        assertEquals(1, stats.counts[0])
        assertEquals(1, stats.counts[4])
    }

    @Test
    fun stats_dominantStep_mostFrequent() {
        val items = host.resolveAll(listOf(150.0, 160.0, 170.0, 210.0))
        val stats = aggregator.summarize(items)
        assertEquals(1, stats.dominantIndex)
    }

    @Test
    fun stats_hotRatio_countsStrongAndBlaze() {
        val items = host.resolveAll(listOf(270.0, 350.0, 150.0))
        assertEquals(2.0 / 3.0, aggregator.hotRatio(items), 1e-9)
    }

    @Test
    fun host_compare_strongerIndexLarger() {
        val weak = host.resolve(100.0)
        val strong = host.resolve(350.0)
        assertTrue(host.compare(strong, weak) > 0)
        assertTrue(host.isStronger(strong, weak))
    }

    @Test
    fun stats_presentSteps_onlyOccurred() {
        val items = host.resolveAll(listOf(150.0, 350.0))
        val present = aggregator.presentSteps(items)
        assertTrue(present.contains("文火"))
        assertTrue(present.contains("猛火"))
        assertTrue(!present.contains("微火"))
    }
}
