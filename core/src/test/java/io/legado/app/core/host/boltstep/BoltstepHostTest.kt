package io.legado.app.core.host.boltstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防护强度五阶纯 JVM 单测：逐条对照派单判据，边界值归属逐点断言——改坏区间即变红。
 */
class BoltstepHostTest {

    private fun host() = BoltstepHost()

    private fun inspect(h: BoltstepHost, spring: Int, tooth: Int, torque: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(springCount = spring, toothCount = tooth, torque = torque, nowMs = nowMs))
    }

    @Test
    fun `initial state unresolved and failed`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepTier.WOOD_BAR, h.state.tier)
        assertEquals(1, h.state.tierLevel)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `low score falls to wood bar`() {
        val h = host()
        inspect(h, 1, 1, 0)
        assertTrue(h.state.resolved)
        assertEquals(15, h.state.score)
        assertEquals(StepTier.WOOD_BAR, h.state.tier)
        assertEquals(StepReason.WOOD_BAR, h.state.reason)
        assertEquals(StepMark.WOOD_BAR, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `score exactly twenty belongs to brass`() {
        val h = host()
        inspect(h, 1, 2, 0)
        assertEquals(20, h.state.score)
        assertEquals(10, h.state.springPart)
        assertEquals(10, h.state.toothPart)
        assertEquals(0, h.state.torquePart)
        assertEquals(StepTier.BRASS_SPRING, h.state.tier)
        assertEquals(2, h.state.tierLevel)
        assertEquals(0, h.state.lowerGap)
        assertEquals(25, h.state.upperGap)
        assertEquals("boltstep-brass", h.state.messageKey)
        assertEquals("20 含、45 不含：恰 20 归铜簧", h.state.boundaryNote)
    }

    @Test
    fun `score exactly forty five belongs to iron`() {
        val h = host()
        inspect(h, 2, 3, 10)
        assertEquals(45, h.state.score)
        assertEquals(20, h.state.springPart)
        assertEquals(15, h.state.toothPart)
        assertEquals(10, h.state.torquePart)
        assertEquals(StepTier.IRON_SPRING, h.state.tier)
        assertEquals(3, h.state.tierLevel)
        assertEquals(0, h.state.lowerGap)
        assertEquals(30, h.state.upperGap)
        assertEquals("45 含、75 不含：恰 45 归铁簧", h.state.boundaryNote)
    }

    @Test
    fun `score exactly seventy five belongs to hidden`() {
        val h = host()
        inspect(h, 3, 3, 30)
        assertEquals(75, h.state.score)
        assertEquals(StepTier.HIDDEN_SPRING, h.state.tier)
        assertEquals(4, h.state.tierLevel)
        assertEquals("75 含、110 不含：恰 75 归暗簧", h.state.boundaryNote)
    }

    @Test
    fun `score exactly one hundred ten belongs to multi`() {
        val h = host()
        inspect(h, 5, 4, 40)
        assertEquals(110, h.state.score)
        assertEquals(50, h.state.springPart)
        assertEquals(20, h.state.toothPart)
        assertEquals(40, h.state.torquePart)
        assertEquals(StepTier.MULTI_LAYER, h.state.tier)
        assertEquals(5, h.state.tierLevel)
        assertEquals(0, h.state.lowerGap)
        assertEquals(0, h.state.upperGap)
        assertEquals("110 及以上归多重", h.state.boundaryNote)
    }

    @Test
    fun `brass mid range stays brass`() {
        val h = host()
        inspect(h, 1, 2, 10)
        assertEquals(30, h.state.score)
        assertEquals(StepTier.BRASS_SPRING, h.state.tier)
    }

    @Test
    fun `iron mid range stays iron`() {
        val h = host()
        inspect(h, 3, 3, 15)
        assertEquals(60, h.state.score)
        assertEquals(StepTier.IRON_SPRING, h.state.tier)
    }

    @Test
    fun `hidden mid range stays hidden`() {
        val h = host()
        inspect(h, 5, 4, 30)
        assertEquals(100, h.state.score)
        assertEquals(StepTier.HIDDEN_SPRING, h.state.tier)
    }

    @Test
    fun `high score falls to multi layer`() {
        val h = host()
        inspect(h, 10, 10, 50)
        assertEquals(200, h.state.score)
        assertEquals(StepTier.MULTI_LAYER, h.state.tier)
        assertEquals(StepMark.MULTI_LAYER, h.lastMark)
    }

    @Test
    fun `negative spring fails`() {
        val h = host()
        inspect(h, -1, 3, 10)
        assertFalse(h.state.resolved)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("boltstep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative torque fails`() {
        val h = host()
        inspect(h, 3, 3, -4)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 1, 1, 0)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `tier counts accumulate across inspects`() {
        val h = host()
        inspect(h, 1, 1, 0)
        inspect(h, 1, 2, 0)
        assertEquals(1, h.stats.woodCount)
        assertEquals(1, h.stats.brassCount)
        assertEquals(0, h.stats.ironCount)
        assertEquals(0, h.stats.hiddenCount)
        assertEquals(0, h.stats.multiCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 5, 4, 40)
        inspect(h, -1, 3, 10)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["multiCount"])
        assertEquals(0, snap["woodCount"])
        assertEquals(0, snap["brassCount"])
        assertEquals(0, snap["ironCount"])
        assertEquals(0, snap["hiddenCount"])
    }

    @Test
    fun `zero and low score wood bar gaps`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(0, h.state.score)
        assertEquals(StepTier.WOOD_BAR, h.state.tier)
        assertEquals(0, h.state.lowerGap)
        assertEquals(20, h.state.upperGap)
        inspect(h, 1, 1, 0)
        assertEquals(15, h.state.score)
        assertEquals(5, h.state.upperGap)
        assertEquals(10, h.state.springPart)
        assertEquals(5, h.state.toothPart)
    }

    @Test
    fun `valid inspect recovers from failed input`() {
        val h = host()
        inspect(h, -1, 3, 10)
        inspect(h, 2, 0, 0)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(StepTier.BRASS_SPRING, h.state.tier)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(0, h.state.torquePart)
    }

    @Test
    fun `reset clears reason and hint but keeps event total`() {
        val h = host()
        inspect(h, -1, 3, 10)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero tooth and torque still compose score`() {
        val h = host()
        inspect(h, 2, 0, 0)
        assertEquals(20, h.state.score)
        assertEquals(0, h.state.toothPart)
        assertEquals(0, h.state.torquePart)
        assertEquals(StepTier.BRASS_SPRING, h.state.tier)
    }
}
