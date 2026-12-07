package io.legado.app.core.host.rungfitstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rungfitstep 宿主测试。
 * 覆盖：四档落档、边界值归属（20/30/40 归高阶）、五阶映射、非法索引、
 * NaN/零/极大/极小入参、幂等、分档统计。
 */
class RungFitStepHostTest {

    private val host = RungFitStepHost()

    @Test
    fun slimBand_smallDiameter() {
        val state = host.assign(15.0, 0, 1L)
        val spec = (state as StepState.Assigned).spec
        assertEquals(Band.Slim, spec.band)
    }

    @Test
    fun boundary20_medium_highBand() {
        // 20.0 恰在细/中界，按写死规则归中档（高阶）。
        val state = host.assign(StepCraft.EDGE_LOW_MM, 1, 1L)
        val spec = (state as StepState.Assigned).spec
        assertEquals(Band.Medium, spec.band)
    }

    @Test
    fun boundary30_stout_highBand() {
        // 30.0 恰在中/粗界，归粗壮档（高阶）。
        val state = host.assign(StepCraft.EDGE_MID_MM, 2, 1L)
        val spec = (state as StepState.Assigned).spec
        assertEquals(Band.Stout, spec.band)
    }

    @Test
    fun boundary40_heavy_highBand() {
        // 40.0 恰在粗/重界，归重梃档（高阶）。
        val state = host.assign(StepCraft.EDGE_HIGH_MM, 3, 1L)
        val spec = (state as StepState.Assigned).spec
        assertEquals(Band.Heavy, spec.band)
    }

    @Test
    fun justBelow20_staysSlim() {
        val spec = (host.assign(19.9, 0, 1L) as StepState.Assigned).spec
        assertEquals(Band.Slim, spec.band)
    }

    @Test
    fun justBelow30_staysMedium() {
        val spec = (host.assign(29.9, 1, 1L) as StepState.Assigned).spec
        assertEquals(Band.Medium, spec.band)
    }

    @Test
    fun justBelow40_staysStout() {
        val spec = (host.assign(39.9, 2, 1L) as StepState.Assigned).spec
        assertEquals(Band.Stout, spec.band)
    }

    @Test
    fun justAbove40_heavy() {
        val spec = (host.assign(40.1, 4, 1L) as StepState.Assigned).spec
        assertEquals(Band.Heavy, spec.band)
    }

    @Test
    fun stageIndexZero_selectBamboo() {
        val spec = (host.assign(25.0, 0, 1L) as StepState.Assigned).spec
        assertEquals(Stage.SelectBamboo, spec.stage)
    }

    @Test
    fun stageIndexTwo_mortise() {
        val spec = (host.assign(25.0, 2, 1L) as StepState.Assigned).spec
        assertEquals(Stage.Mortise, spec.stage)
    }

    @Test
    fun stageIndexFour_lash() {
        val spec = (host.assign(25.0, 4, 1L) as StepState.Assigned).spec
        assertEquals(Stage.Lash, spec.stage)
    }

    @Test
    fun stageIndexNegative_failed() {
        val state = host.assign(25.0, -1, 1L)
        assertEquals(StepErrorCode.STAGE_INDEX_OUT_OF_RANGE, (state as StepState.Failed).code)
    }

    @Test
    fun stageIndexFive_failed() {
        val state = host.assign(25.0, 5, 1L)
        assertEquals(StepErrorCode.STAGE_INDEX_OUT_OF_RANGE, (state as StepState.Failed).code)
    }

    @Test
    fun nanDiameter_failed() {
        val state = host.assign(Double.NaN, 0, 1L)
        assertEquals(StepErrorCode.HAS_NAN, (state as StepState.Failed).code)
    }

    @Test
    fun zeroDiameter_failed() {
        val state = host.assign(0.0, 0, 1L)
        assertEquals(StepErrorCode.DIAM_NOT_POSITIVE, (state as StepState.Failed).code)
    }

    @Test
    fun aboveMaxDiameter_failed() {
        val state = host.assign(100.0, 0, 1L)
        assertEquals(StepErrorCode.DIAM_OUT_OF_RANGE, (state as StepState.Failed).code)
    }

    @Test
    fun belowMinDiameter_failed() {
        val state = host.assign(5.0, 0, 1L)
        assertEquals(StepErrorCode.DIAM_OUT_OF_RANGE, (state as StepState.Failed).code)
    }

    @Test
    fun idempotent_sameInputEqualState() {
        val first = host.assign(28.0, 3, 1700000000000L)
        val second = host.assign(28.0, 3, 1700000000000L)
        assertEquals(first, second)
    }

    @Test
    fun statsAccumulate_perBandSeparated() {
        val slim = host.assign(15.0, 0, 1L)
        val heavy = host.assign(50.0, 4, 1L)
        val bad = host.assign(0.0, 0, 1L)
        var stats = StepStats.Empty
        stats = StepStats.accumulate(stats, slim)
        stats = StepStats.accumulate(stats, heavy)
        stats = StepStats.accumulate(stats, bad)
        assertEquals(3L, stats.assignments)
        assertEquals(1L, stats.slimCount)
        assertEquals(1L, stats.heavyCount)
        assertEquals(1L, stats.failCount)
        assertEquals(2L, StepStats.placedCount(stats))
    }
}
