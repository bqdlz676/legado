package io.legado.app.core.host.shelfweight

import io.legado.app.core.host.shelfweight.ShelfweightEvent
import io.legado.app.core.host.shelfweight.ShelfweightHost
import io.legado.app.core.host.shelfweight.ShelfweightMark
import io.legado.app.core.host.shelfweight.ShelfweightStage
import io.legado.app.core.host.shelfweight.ShelfweightStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架压书石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfweightHostTest {

    @Test
    fun `fresh host is empty with zero steadiness`() {
        val h = ShelfweightHost()
        assertEquals(ShelfweightStage.Empty, h.stage)
        assertEquals(0f, h.state.steadiness, 1e-6f)
        assertFalse(h.state.overloaded)
    }

    @Test
    fun `set mass lands ready with stored mass`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        assertEquals(ShelfweightStage.Ready, h.stage)
        assertEquals(3f, h.state.spec.stoneMassKg, 1e-6f)
    }

    @Test
    fun `stack before mass is rejected`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetStack(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfweightMark.REJECTED, h.lastMark)
        assertEquals(ShelfweightStage.Empty, h.stage)
    }

    @Test
    fun `mass below lower bound clamps to zero point five`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(0.1f))
        assertEquals(0.5f, h.state.spec.stoneMassKg, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfweightMark.CLAMPED, h.lastMark)
        assertEquals(ShelfweightStage.Degraded, h.stage)
    }

    @Test
    fun `mass above upper bound clamps to five`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(9f))
        assertEquals(5f, h.state.spec.stoneMassKg, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below lower bound clamps to fifty`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(20f))
        assertEquals(50f, h.state.spec.stackHeightMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfweightMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `height above upper bound clamps to four hundred`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(500f))
        assertEquals(400f, h.state.spec.stackHeightMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `re-issuing mass after overload does not double count`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(330f))
        assertEquals(1, h.stats.overloadedCount)
        // 同态再发石重：过载仍成立，石重事件只回读，计数不再增加。
        h.dispatch(ShelfweightEvent.SetMass(2f))
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
    }

    @Test
    fun `height above three twenty flags overloaded`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(330f))
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
        assertEquals(ShelfweightMark.OVERLOADED, h.lastMark)
        assertEquals(ShelfweightStage.Degraded, h.stage)
    }

    @Test
    fun `height at three twenty does not overload`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(320f))
        assertFalse(h.state.overloaded)
        assertEquals(0, h.stats.overloadedCount)
        assertEquals(ShelfweightStage.Ready, h.stage)
    }

    @Test
    fun `steadiness formula matches manual value`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(2.5f))
        h.dispatch(ShelfweightEvent.SetStack(200f))
        assertEquals(0.5f, h.state.steadiness, 1e-6f)
    }

    @Test
    fun `same mass and stack repeated is idempotent`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(200f))
        h.dispatch(ShelfweightEvent.SetMass(3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfweightMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite mass fails to failed`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(Float.NaN))
        assertEquals(ShelfweightStage.Failed, h.stage)
        assertEquals(ShelfweightMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `non finite stack fails to failed`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(Float.POSITIVE_INFINITY))
        assertEquals(ShelfweightStage.Failed, h.stage)
        assertEquals(ShelfweightMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `after failed later events are rejected`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(Float.NaN))
        h.dispatch(ShelfweightEvent.SetMass(2f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfweightMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(4f))
        h.dispatch(ShelfweightEvent.SetStack(100f))
        h.dispatch(ShelfweightEvent.Reset)
        assertEquals(ShelfweightStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.stoneMassKg, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ShelfweightStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：石重等于下限 0.5kg 不钳制，回读 0.5，clampedCount=0。
    @Test
    fun `mass at lower bound stays half without clamp`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(0.5f))
        h.dispatch(ShelfweightEvent.SetStack(200f))
        assertEquals(0.5f, h.state.spec.stoneMassKg, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：堆高等于上限 400mm 不钳制，回读 400，clampedCount=0。
    @Test
    fun `stack at upper bound stays four hundred without clamp`() {
        val h = ShelfweightHost()
        h.dispatch(ShelfweightEvent.SetMass(3f))
        h.dispatch(ShelfweightEvent.SetStack(400f))
        assertEquals(400f, h.state.spec.stackHeightMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
