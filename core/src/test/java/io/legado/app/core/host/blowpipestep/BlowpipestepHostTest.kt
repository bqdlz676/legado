package io.legado.app.core.host.blowpipestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 吹制分阶包测试（JUnit4）。
 * 覆盖五阶正常落阶、四道主边界等值归属、退火四档、非法入参、幂等与序列统计。
 */
class BlowpipestepHostTest {

    private val host = BlowpipestepHost()

    @Test
    fun lowTempFallsIntoBatch() {
        val result = host.evaluate(StepInput(20.0))
        assertEquals(StepStage.BATCH.index, result.stageIndex)
        assertEquals(StepStage.BATCH.label, result.stageName)
    }

    @Test
    fun meltRangeFallsIntoMelt() {
        val result = host.evaluate(StepInput(600.0))
        assertEquals(StepStage.MELT.index, result.stageIndex)
    }

    @Test
    fun gatherRangeFallsIntoGather() {
        val result = host.evaluate(StepInput(1100.0))
        assertEquals(StepStage.GATHER.index, result.stageIndex)
    }

    @Test
    fun blowRangeFallsIntoBlow() {
        val result = host.evaluate(StepInput(1300.0))
        assertEquals(StepStage.BLOW.index, result.stageIndex)
    }

    @Test
    fun highTempFallsIntoAnneal() {
        val result = host.evaluate(StepInput(1600.0))
        assertEquals(StepStage.ANNEAL.index, result.stageIndex)
    }

    @Test
    fun boundary50BelongsToHigherMelt() {
        // 恰在 50℃ 边界：左闭右开，归高阶熔料，不归配料。
        val result = host.evaluate(StepInput(StepBounds.B_BATCH_MELT))
        assertEquals(StepStage.MELT.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun boundary1000BelongsToHigherGather() {
        val result = host.evaluate(StepInput(StepBounds.B_MELT_GATHER))
        assertEquals(StepStage.GATHER.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun boundary1200BelongsToHigherBlow() {
        val result = host.evaluate(StepInput(StepBounds.B_GATHER_BLOW))
        assertEquals(StepStage.BLOW.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun boundary1450BelongsToHigherAnneal() {
        val result = host.evaluate(StepInput(StepBounds.B_BLOW_ANNEAL))
        assertEquals(StepStage.ANNEAL.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun insideRangeDoesNotMarkBoundaryHit() {
        val result = host.evaluate(StepInput(700.0))
        assertTrue(!result.boundaryHit)
    }

    @Test
    fun band500BelongsToSoak() {
        val result = host.evaluate(StepInput(StepBounds.B_SOAK_COOL1))
        assertEquals(AnnealBand.SOAK.index, result.annealBandIndex)
    }

    @Test
    fun band350BelongsToSlowCoolOne() {
        val result = host.evaluate(StepInput(StepBounds.B_COOL1_COOL2))
        assertEquals(AnnealBand.SLOW_COOL_1.index, result.annealBandIndex)
    }

    @Test
    fun band150BelongsToSlowCoolTwo() {
        val result = host.evaluate(StepInput(StepBounds.B_COOL2_READY))
        assertEquals(AnnealBand.SLOW_COOL_2.index, result.annealBandIndex)
    }

    @Test
    fun below150BelongsToReady() {
        val result = host.evaluate(StepInput(80.0))
        assertEquals(AnnealBand.READY.index, result.annealBandIndex)
    }

    @Test
    fun nanTemperatureIsRejectedWithoutThrow() {
        val result = host.evaluate(StepInput(Double.NaN))
        assertEquals(StepCode.ERR_NAN.code, result.code)
        assertTrue(!result.valid)
    }

    @Test
    fun belowAbsoluteZeroIsRejected() {
        val result = host.evaluate(StepInput(-300.0))
        assertEquals(StepCode.ERR_TOO_LOW.code, result.code)
    }

    @Test
    fun infiniteTemperatureIsRejected() {
        val result = host.evaluate(StepInput(Double.POSITIVE_INFINITY))
        assertEquals(StepCode.ERR_INF.code, result.code)
    }

    @Test
    fun repeatedEvaluationIsIdempotent() {
        val input = StepInput(1150.0)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first.stageIndex, second.stageIndex)
        assertEquals(first.annealBandIndex, second.annealBandIndex)
    }

    @Test
    fun transitionsCountAdjacentStageMoves() {
        val results = host.batchEvaluate(
            listOf(
                StepInput(20.0),
                StepInput(600.0),
                StepInput(620.0),
                StepInput(1300.0)
            )
        )
        assertEquals(2, host.countTransitions(results))
    }

    @Test
    fun dominantStagePicksMostFrequent() {
        val results = host.batchEvaluate(
            listOf(StepInput(600.0), StepInput(700.0), StepInput(1300.0))
        )
        assertEquals(StepStage.MELT, host.dominantStage(results))
    }

    @Test
    fun advisoryReturnsNonemptyHint() {
        val result = host.evaluate(StepInput(1300.0))
        assertTrue(host.advisory(result).isNotEmpty())
        assertTrue(host.bandAdvisory(result).isNotEmpty())
    }

    @Test
    fun snapshotContainsFixedKeys() {
        host.evaluate(StepInput(600.0))
        val snap = host.snapshot.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("stageMelt"))
        assertTrue(snap.containsKey("bandReady"))
        assertTrue(snap.containsKey("transitionCount"))
    }

    @Test
    fun validRunCountersAndAdvisoryServed() {
        val r = host.evaluate(StepInput(600.0))
        host.advisory(r)
        host.bandAdvisory(r)
        val snap = host.snapshot.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["validCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["nanGuardCount"])
        assertEquals(0, snap["boundaryHitCount"])
        assertEquals(1, snap["stageMelt"])
        assertEquals(1, snap["bandSoak"])
        assertEquals(1, snap["advisoryServedCount"])
        assertEquals(1, snap["bandAdvisoryCount"])
        assertTrue(host.describe(r).contains("主阶"))
    }

    @Test
    fun rejectedAndNonfiniteCounters() {
        val nan = host.evaluate(StepInput(Double.NaN))
        val high = host.evaluate(StepInput(2001.0))
        val snap = host.snapshot.snapshot()
        assertEquals(2, snap["rejectedCount"])
        assertEquals(1, snap["nanGuardCount"])
        assertEquals(StepCode.ERR_NAN.code, nan.code)
        assertEquals(StepCode.ERR_TOO_HIGH.code, high.code)
        assertTrue(host.describe(nan).contains("拒入"))
        assertEquals(StepBounds.FALLBACK_NAME, host.advisory(nan))
        assertEquals(StepBounds.FALLBACK_NAME, host.bandAdvisory(nan))
    }

    @Test
    fun dominantBandAndEmptyFallbacks() {
        val results = host.batchEvaluate(
            listOf(StepInput(600.0), StepInput(300.0), StepInput(100.0), StepInput(600.0))
        )
        assertEquals(AnnealBand.SOAK, host.dominantBand(results))
        assertEquals(StepStage.MELT, host.dominantStage(results))
        val empty = host.batchEvaluate(emptyList())
        assertEquals(StepStage.BATCH, host.dominantStage(empty))
        assertEquals(AnnealBand.READY, host.dominantBand(empty))
        assertEquals(4, results.size)
    }
}
