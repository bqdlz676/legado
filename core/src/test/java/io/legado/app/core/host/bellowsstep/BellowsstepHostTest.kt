package io.legado.app.core.host.bellowsstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锻打阶位纯 JVM 单测：逐条对照派单判据，断言给具体阶位、边界值与余量，改坏即变红。
 * 覆盖：五阶正例、四条边界等值归属、贴界标志、零值、NaN、负值、幂等、空态、统计累计、相邻阶。
 */
class BellowsstepHostTest {

    private fun host() = BellowsstepHost()

    private fun classify(force: Double) = host().classify(force)

    @Test
    fun `light force falls into tap tier`() {
        val r = classify(5.0)
        assertEquals(StepTier.TAP, r.tier)
        assertEquals(0.0, r.lowerBound, 1e-9)
        assertEquals(10.0, r.upperBound, 1e-9)
        assertEquals(5.0, r.distanceToLower, 1e-9)
        assertEquals(5.0, r.distanceToUpper, 1e-9)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `medium light force falls into shape tier`() {
        val r = classify(20.0)
        assertEquals(StepTier.SHAPE, r.tier)
        assertEquals(10.0, r.lowerBound, 1e-9)
        assertEquals(30.0, r.upperBound, 1e-9)
    }

    @Test
    fun `medium force falls into set tier`() {
        val r = classify(45.0)
        assertEquals(StepTier.SET, r.tier)
        assertEquals(30.0, r.lowerBound, 1e-9)
        assertEquals(60.0, r.upperBound, 1e-9)
    }

    @Test
    fun `heavy force falls into weld tier`() {
        val r = classify(80.0)
        assertEquals(StepTier.WELD, r.tier)
        assertEquals(60.0, r.lowerBound, 1e-9)
        assertEquals(100.0, r.upperBound, 1e-9)
    }

    @Test
    fun `max force falls into sledge tier`() {
        val r = classify(150.0)
        assertEquals(StepTier.SLEDGE, r.tier)
        assertEquals(100.0, r.lowerBound, 1e-9)
        assertTrue(r.upperBound.isInfinite())
    }

    @Test
    fun `boundary ten belongs to shape tier`() {
        val r = classify(10.0)
        assertEquals(StepTier.SHAPE, r.tier)
        assertTrue(r.boundaryHit)
        assertEquals(0.0, r.distanceToLower, 1e-9)
    }

    @Test
    fun `boundary thirty belongs to set tier`() {
        val r = classify(30.0)
        assertEquals(StepTier.SET, r.tier)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `boundary sixty belongs to weld tier`() {
        val r = classify(60.0)
        assertEquals(StepTier.WELD, r.tier)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `boundary hundred belongs to sledge tier`() {
        val r = classify(100.0)
        assertEquals(StepTier.SLEDGE, r.tier)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `just below ten stays in tap tier`() {
        val r = classify(9.999)
        assertEquals(StepTier.TAP, r.tier)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `zero force falls into tap tier`() {
        val r = classify(0.0)
        assertEquals(StepTier.TAP, r.tier)
        assertEquals(0.0, r.distanceToLower, 1e-9)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `nan force returns nan code`() {
        val r = classify(Double.NaN)
        assertEquals(StepErrorCode.FORCE_NAN, r.errorCode)
        assertEquals(StepTier.TAP, r.tier)
    }

    @Test
    fun `negative force returns negative code`() {
        val r = classify(-4.0)
        assertEquals(StepErrorCode.FORCE_NEGATIVE, r.errorCode)
        assertEquals(0.0, r.distanceToLower, 1e-9)
    }

    @Test
    fun `positive infinity does not fall into sledge tier`() {
        val r = classify(Double.POSITIVE_INFINITY)
        assertEquals(StepErrorCode.FORCE_NAN, r.errorCode)
        assertEquals(StepTier.TAP, r.tier)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `repeated classify with same force is idempotent`() {
        val h = host()
        val first = h.classify(45.0)
        val second = h.classify(45.0)
        assertEquals(first.tier, second.tier)
        assertEquals(first.lowerBound, second.lowerBound, 1e-12)
        assertEquals(first.upperBound, second.upperBound, 1e-12)
        assertEquals(first.boundaryHit, second.boundaryHit)
    }

    @Test
    fun `initial state is empty placeholder`() {
        val h = host()
        assertEquals(StepTier.TAP, h.state.tier)
        assertEquals("尚未判定", h.state.message)
    }

    @Test
    fun `stats recorder tallies tiers and boundary hits`() {
        val recorder = BellowsstepStatsRecorder()
        recorder.record(StepResult(StepTier.SHAPE, 20.0, 10.0, 30.0, false, 10.0, 10.0, StepErrorCode.OK, "ok"))
        recorder.record(StepResult(StepTier.SET, 30.0, 30.0, 60.0, true, 0.0, 30.0, StepErrorCode.OK, "ok"))
        recorder.record(StepResult(StepTier.TAP, 0.0, 0.0, 10.0, false, 0.0, 0.0, StepErrorCode.FORCE_NEGATIVE, "bad"))
        val s = recorder.snapshot()
        assertEquals(3, s.rounds)
        assertEquals(2, s.validRounds)
        assertEquals(1, s.invalidRounds)
        assertEquals(1, s.boundaryHits)
        assertEquals(1, s.countOf(StepTier.SET))
        assertEquals(25.0, s.avgForce, 1e-9)
    }

    @Test
    fun `interval reports width and midpoint`() {
        val h = host()
        val shape = h.intervalOf(StepTier.SHAPE)
        assertEquals(20.0, shape.width, 1e-9)
        assertEquals(20.0, shape.midpoint, 1e-9)
        val sledge = h.intervalOf(StepTier.SLEDGE)
        assertTrue(sledge.width.isInfinite())
        assertEquals(100.0, sledge.midpoint, 1e-9)
    }

    @Test
    fun `clamp to tier keeps value inside interval`() {
        val h = host()
        assertEquals(10.0, h.clampToTier(StepTier.SHAPE, -3.0), 1e-9)
        assertEquals(29.999999999, h.clampToTier(StepTier.SHAPE, 80.0), 1e-9)
        assertEquals(45.0, h.clampToTier(StepTier.SET, 45.0), 1e-9)
        assertEquals(30.0, h.clampToTier(StepTier.SET, Double.NaN), 1e-9)
    }

    @Test
    fun `adjacent detects neighboring ranks`() {
        val h = host()
        assertTrue(h.adjacent(StepTier.SHAPE, StepTier.SET))
        assertFalse(h.adjacent(StepTier.TAP, StepTier.WELD))
        assertEquals(3, h.tierRank(StepTier.WELD))
    }

    @Test
    fun `stats top tier picks most hit rank`() {
        val recorder = BellowsstepStatsRecorder()
        repeat(3) {
            recorder.record(StepResult(StepTier.SET, 45.0, 30.0, 60.0, false, 15.0, 15.0, StepErrorCode.OK, "ok"))
        }
        recorder.record(StepResult(StepTier.TAP, 5.0, 0.0, 10.0, false, 5.0, 5.0, StepErrorCode.OK, "ok"))
        val s = recorder.snapshot()
        assertEquals(StepTier.SET, s.topTier)
        assertEquals(3, s.maxTierHits)
    }

    @Test
    fun `next and previous tier stay within five ranks`() {
        val h = host()
        assertEquals(StepTier.SET, h.nextTier(StepTier.SHAPE))
        assertEquals(StepTier.SHAPE, h.previousTier(StepTier.SET))
        assertEquals(StepTier.SLEDGE, h.nextTier(StepTier.SLEDGE))
        assertEquals(StepTier.TAP, h.previousTier(StepTier.TAP))
    }

    @Test
    fun `stats validRatio invalidBreakdown and forceSum`() {
        val recorder = BellowsstepStatsRecorder()
        recorder.record(StepResult(StepTier.SHAPE, 20.0, 10.0, 30.0, false, 10.0, 10.0, StepErrorCode.OK, "ok"))
        recorder.record(StepResult(StepTier.SET, 30.0, 30.0, 60.0, true, 0.0, 30.0, StepErrorCode.OK, "ok"))
        recorder.record(StepResult(StepTier.TAP, 0.0, 0.0, 10.0, false, 0.0, 0.0, StepErrorCode.FORCE_NEGATIVE, "bad"))
        val s = recorder.snapshot()
        assertEquals(2.0 / 3.0, s.validRatio, 1e-9)
        assertEquals(1, s.invalidBreakdown[StepErrorCode.FORCE_NEGATIVE])
        assertEquals(50.0, s.forceSum, 1e-9)
        assertEquals(1, s.tierBreakdown[StepTier.SHAPE])
        assertEquals(1, s.tierBreakdown[StepTier.SET])
    }

    @Test
    fun `empty profile zeros and fallback tier`() {
        val empty = BellowsstepStats.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0.0, empty.avgForce, 1e-9)
        assertEquals(0.0, empty.validRatio, 1e-9)
        assertEquals(0, empty.countOf(StepTier.SET))
        assertEquals(StepTier.TAP, empty.topTier)
        assertEquals(0, empty.maxTierHits)
    }

    @Test
    fun `adjacent tap shape and tier rank zero`() {
        val h = host()
        assertTrue(h.adjacent(StepTier.TAP, StepTier.SHAPE))
        assertFalse(h.adjacent(StepTier.TAP, StepTier.SET))
        assertEquals(0, h.tierRank(StepTier.TAP))
    }
}
