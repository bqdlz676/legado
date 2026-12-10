package io.legado.app.core.host.fanbladestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FanbladestepHostTest {

    private fun spec(speed: Double) = StepSpec(windSpeed = speed)

    @Test
    fun belowFirstBoundary_loadStage() {
        val host = FanbladestepHost()
        val result = host.classify(spec(0.8))
        assertEquals(StepStage.LOAD, result.stage)
        assertTrue(result.valid)
    }

    @Test
    fun middleSecondBand_openStage() {
        val host = FanbladestepHost()
        val result = host.classify(spec(2.2))
        assertEquals(StepStage.OPEN, result.stage)
    }

    @Test
    fun middleThirdBand_fallStage() {
        val host = FanbladestepHost()
        val result = host.classify(spec(3.6))
        assertEquals(StepStage.FALL, result.stage)
    }

    @Test
    fun middleFourthBand_splitStage() {
        val host = FanbladestepHost()
        val result = host.classify(spec(5.0))
        assertEquals(StepStage.SPLIT, result.stage)
    }

    @Test
    fun aboveLastBoundary_cleanStage() {
        val host = FanbladestepHost()
        val result = host.classify(spec(7.0))
        assertEquals(StepStage.CLEAN, result.stage)
    }

    @Test
    fun boundaryOne_belongsToHigherOpen() {
        val host = FanbladestepHost()
        val result = host.classify(spec(1.5))
        assertEquals(StepStage.OPEN, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun boundaryTwo_belongsToHigherFall() {
        val host = FanbladestepHost()
        val result = host.classify(spec(3.0))
        assertEquals(StepStage.FALL, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun boundaryThree_belongsToHigherSplit() {
        val host = FanbladestepHost()
        val result = host.classify(spec(4.5))
        assertEquals(StepStage.SPLIT, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun boundaryFour_belongsToHigherClean() {
        val host = FanbladestepHost()
        val result = host.classify(spec(6.0))
        assertEquals(StepStage.CLEAN, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun negativeSpeed_outOfRange() {
        val host = FanbladestepHost()
        val result = host.classify(spec(-2.0))
        assertFalse(result.valid)
        assertEquals(StepError.OUT_OF_RANGE, result.error)
    }

    @Test
    fun nanSpeed_nonFinite() {
        val host = FanbladestepHost()
        val result = host.classify(spec(Double.NaN))
        assertEquals(StepError.NON_FINITE, result.error)
    }

    @Test
    fun infiniteSpeed_nonFinite() {
        val host = FanbladestepHost()
        val result = host.classify(spec(Double.POSITIVE_INFINITY))
        assertEquals(StepError.NON_FINITE, result.error)
    }

    @Test
    fun overMaxSpeed_outOfRange() {
        val host = FanbladestepHost()
        val result = host.classify(spec(150.0))
        assertEquals(StepError.OUT_OF_RANGE, result.error)
    }

    @Test
    fun resultNeverNull() {
        val host = FanbladestepHost()
        val result = host.classify(spec(Double.NaN))
        assertNotNull(result)
        assertNotNull(result.stage)
        assertNotNull(result.error)
    }

    @Test
    fun repeatedClassify_idempotent() {
        val host = FanbladestepHost()
        val spec = spec(3.6)
        val first = host.classify(spec)
        val second = host.classify(spec)
        assertEquals(first.stage, second.stage)
        assertEquals(first.boundaryHit, second.boundaryHit)
    }

    @Test
    fun reset_restoresEmpty() {
        val host = FanbladestepHost()
        host.classify(spec(3.6))
        host.dispatch(FanbladestepAction.Reset)
        assertEquals(0, host.stats().classifyCount)
        assertFalse(host.report().valid)
    }

    @Test
    fun stageCounts_recorded() {
        val host = FanbladestepHost()
        host.classify(spec(0.8))
        host.classify(spec(3.6))
        host.classify(spec(7.0))
        val stats = host.stats()
        assertEquals(3, stats.classifyCount)
        assertEquals(1, stats.loadCount)
        assertEquals(1, stats.fallCount)
        assertEquals(1, stats.cleanCount)
    }
}
