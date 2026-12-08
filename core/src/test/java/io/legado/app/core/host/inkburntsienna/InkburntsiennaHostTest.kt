package io.legado.app.core.host.inkburntsienna

import io.legado.app.core.host.inkburntsienna.InkburntsiennaEvent
import io.legado.app.core.host.inkburntsienna.InkburntsiennaHost
import io.legado.app.core.host.inkburntsienna.InkburntsiennaMark
import io.legado.app.core.host.inkburntsienna.InkburntsiennaStage
import io.legado.app.core.host.inkburntsienna.InkburntsiennaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 焦赭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkburntsiennaHostTest {

    @Test
    fun `fresh host starts empty with zero warmth and not blackened`() {
        val h = InkburntsiennaHost()
        assertEquals(InkburntsiennaStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-6f)
        assertFalse(h.state.blackened)
    }

    @Test
    fun `set roast lands ready with configured roast`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.5f))
        assertEquals(InkburntsiennaStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.roastLevel, 1e-6f)
    }

    @Test
    fun `full roast and zero oil computes full warmth`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(1f))
        h.dispatch(InkburntsiennaEvent.SetOil(0f))
        assertEquals(1f, h.state.warmth, 1e-6f)
        // roast=1 > 0.85 blackened 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(InkburntsiennaStage.Degraded, h.stage)
    }

    @Test
    fun `mid values compute half warmth`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.5f))
        h.dispatch(InkburntsiennaEvent.SetOil(0.5f))
        assertEquals(0.5f, h.state.warmth, 1e-6f)
    }

    @Test
    fun `roast below zero and above one both clamp`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(-0.4f))
        assertEquals(0f, h.state.spec.roastLevel, 1e-6f)
        h.dispatch(InkburntsiennaEvent.SetRoast(1.5f))
        assertEquals(1f, h.state.spec.roastLevel, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `oil below zero and above one both clamp`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.5f))
        h.dispatch(InkburntsiennaEvent.SetOil(-0.2f))
        assertEquals(0f, h.state.spec.oilRatio, 1e-6f)
        h.dispatch(InkburntsiennaEvent.SetOil(1.8f))
        assertEquals(1f, h.state.spec.oilRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high roast marks blackened and counts`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.9f))
        assertTrue(h.state.blackened)
        assertEquals(1, h.stats.blackenedCount)
        assertEquals(InkburntsiennaStage.Degraded, h.stage)
        assertEquals(InkburntsiennaMark.BLACKENED, h.lastMark)
    }

    @Test
    fun `roast at eighty five hundredths stays not blackened`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.85f))
        assertFalse(h.state.blackened)
        assertEquals(0, h.stats.blackenedCount)
    }

    @Test
    fun `repeated same roast is idempotent and state unchanged`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.5f))
        val before = h.state.warmth
        h.dispatch(InkburntsiennaEvent.SetRoast(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkburntsiennaMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.warmth, 1e-6f)
        assertEquals(0.5f, h.state.spec.roastLevel, 1e-6f)
    }

    @Test
    fun `repeated same oil is idempotent`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.5f))
        h.dispatch(InkburntsiennaEvent.SetOil(0.3f))
        h.dispatch(InkburntsiennaEvent.SetOil(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.oilRatio, 1e-6f)
    }

    @Test
    fun `non finite roast fails the host`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(Float.NaN))
        assertEquals(InkburntsiennaStage.Failed, h.stage)
        assertEquals(InkburntsiennaMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(Float.NaN))
        h.dispatch(InkburntsiennaEvent.SetOil(0.5f))
        assertEquals(InkburntsiennaStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkburntsiennaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(1.5f))
        h.dispatch(InkburntsiennaEvent.SetOil(-0.2f))
        h.dispatch(InkburntsiennaEvent.Reset)
        assertEquals(InkburntsiennaStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.roastLevel, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(1.5f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkburntsiennaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names roast field`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(Float.NaN))
        assertTrue(h.reason!!.contains("焙烧度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkburntsiennaHost()
        h.dispatch(InkburntsiennaEvent.SetRoast(0.5f))
        h.dispatch(InkburntsiennaEvent.SetOil(Float.POSITIVE_INFINITY))
        h.dispatch(InkburntsiennaEvent.Reset)
        assertEquals(InkburntsiennaStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkburntsiennaMark.PLAIN, h.lastMark)
    }
}
