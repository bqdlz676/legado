package io.legado.app.core.host.speckmerge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 斑纹粘连单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 粘连判据：中心距严格小于半径和；平方整数比较；连通分量数即合并后斑数。
 */
class SpeckmergeHostTest {

    private fun host() = SpeckmergeHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.spotCount)
        assertEquals(0, h.state.stuckPairCount)
        assertEquals(0, h.state.mergedSpotCount)
        assertEquals(SpeckmergeStage.Empty, h.stage)
        assertEquals(SpeckmergeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `single spot has no pair and stays alone`() {
        val h = host()
        h.join(listOf(SpeckSpot(0, 0, 3)), nowMs = 0L)
        assertEquals(1, h.state.spotCount)
        assertEquals(0, h.state.stuckPairCount)
        assertEquals(1, h.state.mergedSpotCount)
        assertEquals(SpeckmergeStage.Ready, h.stage)
    }

    @Test
    fun `two far apart spots stay separate`() {
        val h = host()
        h.join(listOf(SpeckSpot(0, 0, 2), SpeckSpot(10, 0, 2)), nowMs = 0L)
        assertEquals(0, h.state.stuckPairCount)
        assertEquals(2, h.state.mergedSpotCount)
        assertEquals("speckmerge.separate", h.state.copyKey)
    }

    @Test
    fun `touching at exact radius sum is not stuck`() {
        val h = host()
        val a = SpeckSpot(0, 0, 2)
        val b = SpeckSpot(4, 0, 2)
        assertFalse(h.pairStuck(a, b))
        h.join(listOf(a, b), nowMs = 0L)
        assertEquals(0, h.state.stuckPairCount)
        assertEquals(2, h.state.mergedSpotCount)
    }

    @Test
    fun `overlapping pair is stuck and merges`() {
        val h = host()
        val a = SpeckSpot(0, 0, 3)
        val b = SpeckSpot(4, 0, 3)
        assertTrue(h.pairStuck(a, b))
        h.join(listOf(a, b), nowMs = 0L)
        assertEquals(1, h.state.stuckPairCount)
        assertEquals(1, h.state.mergedSpotCount)
        assertEquals(SpeckmergeStage.Degraded, h.stage)
        assertEquals("speckmerge.fused", h.state.copyKey)
    }

    @Test
    fun `chain fusion keeps one component`() {
        val h = host()
        val a = SpeckSpot(0, 0, 3)
        val b = SpeckSpot(3, 0, 3)
        val c = SpeckSpot(6, 0, 3)
        h.join(listOf(a, b, c), nowMs = 0L)
        assertEquals(2, h.state.stuckPairCount)
        assertEquals(1, h.state.mergedSpotCount)
    }

    @Test
    fun `pair stuck direct on diagonal`() {
        val h = host()
        assertTrue(h.pairStuck(SpeckSpot(0, 0, 4), SpeckSpot(3, 4, 4)))
    }

    @Test
    fun `pair not stuck direct on diagonal far`() {
        val h = host()
        assertFalse(h.pairStuck(SpeckSpot(0, 0, 1), SpeckSpot(9, 12, 1)))
    }

    @Test
    fun `empty batch reports empty stage`() {
        val h = host()
        h.join(emptyList(), nowMs = 0L)
        assertEquals(0, h.state.spotCount)
        assertEquals(SpeckmergeStage.Empty, h.stage)
        assertEquals(SpeckmergeMark.EMPTY, h.lastMark)
    }

    @Test
    fun `negative radius fails invalid`() {
        val h = host()
        h.join(listOf(SpeckSpot(0, 0, -1)), nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SpeckmergeMark.INVALID, h.lastMark)
        assertEquals(SpeckmergeStage.Failed, h.stage)
        assertEquals("radius-illegal", h.lastHint)
    }

    @Test
    fun `radius above max fails invalid`() {
        val h = host()
        h.join(listOf(SpeckSpot(0, 0, 65)), nowMs = 0L)
        assertEquals(SpeckmergeStage.Failed, h.stage)
    }

    @Test
    fun `coordinate out of range fails invalid`() {
        val h = host()
        h.join(listOf(SpeckSpot(300, 0, 3)), nowMs = 0L)
        assertEquals(SpeckmergeMark.INVALID, h.lastMark)
        assertEquals(SpeckmergeStage.Failed, h.stage)
        assertEquals("coord-out-of-range", h.lastHint)
    }

    @Test
    fun `batch overflow fails invalid`() {
        val h = host()
        val many = List(65) { SpeckSpot(it, 0, 1) }
        h.join(many, nowMs = 0L)
        assertEquals(SpeckmergeStage.Failed, h.stage)
        assertEquals("batch-overflow", h.lastHint)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.join(listOf(SpeckSpot(0, 0, 2)), nowMs = -10L)
        assertEquals(SpeckmergeMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(SpeckmergeStage.Failed, h.stage)
    }

    @Test
    fun `merged count never exceeds spot count`() {
        val h = host()
        h.join(listOf(SpeckSpot(0, 0, 1), SpeckSpot(20, 20, 1), SpeckSpot(-20, 0, 1)), nowMs = 0L)
        assertTrue(h.state.mergedSpotCount <= h.state.spotCount)
        assertEquals(3, h.state.spotCount)
    }

    @Test
    fun `spot at out of range returns placeholder`() {
        val h = host()
        h.join(listOf(SpeckSpot(1, 2, 3)), nowMs = 0L)
        val ph = h.spotAt(7)
        assertEquals(0, ph.x)
        assertEquals(0, ph.y)
        assertEquals(0, ph.radius)
    }

    @Test
    fun `reset clears stored batch`() {
        val h = host()
        h.join(listOf(SpeckSpot(0, 0, 3), SpeckSpot(4, 0, 3)), nowMs = 0L)
        h.dispatch(SpeckmergeEvent.Reset)
        assertEquals(0, h.state.spotCount)
        assertEquals(SpeckmergeStage.Empty, h.stage)
    }

    @Test
    fun `dispatch join increments event total`() {
        val h = host()
        h.dispatch(SpeckmergeEvent.Join(listOf(SpeckSpot(0, 0, 2)), nowMs = 0L))
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.state.spotCount)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在事件入口 dispatch 打点（Host.kt:55），走 Join 事件而非直调 join。
        h.dispatch(SpeckmergeEvent.Join(listOf(SpeckSpot(0, 0, 3), SpeckSpot(4, 0, 3)), nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `two isolated groups keep two components`() {
        val h = host()
        val g1a = SpeckSpot(0, 0, 3)
        val g1b = SpeckSpot(3, 0, 3)
        val g2a = SpeckSpot(40, 40, 3)
        val g2b = SpeckSpot(43, 40, 3)
        h.join(listOf(g1a, g1b, g2a, g2b), nowMs = 0L)
        assertEquals(2, h.state.stuckPairCount)
        assertEquals(2, h.state.mergedSpotCount)
    }
}
