package io.legado.app.core.host.inkvandyke3

import io.legado.app.core.host.inkvandyke3.Inkvandyke3Event
import io.legado.app.core.host.inkvandyke3.InkVandyke3Host
import io.legado.app.core.host.inkvandyke3.Inkvandyke3Mark
import io.legado.app.core.host.inkvandyke3.Inkvandyke3Stage
import io.legado.app.core.host.inkvandyke3.InkVandyke3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凡戴克棕状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkVandyke3HostTest {

    @Test
    fun `fresh host starts empty with zero sepia and not sooty`() {
        val h = InkVandyke3Host()
        assertEquals(Inkvandyke3Stage.Empty, h.stage)
        assertEquals(0f, h.state.sepia, 1e-6f)
        assertFalse(h.state.sooty)
    }

    @Test
    fun `set umber lands ready with configured umber`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        assertEquals(Inkvandyke3Stage.Ready, h.stage)
        assertEquals(12, h.state.spec.umber)
    }

    @Test
    fun `full umber and full bitumen computes full sepia`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(24))
        h.dispatch(Inkvandyke3Event.SetBitumen(1f))
        assertEquals(1f, h.state.sepia, 1e-6f)
        // 主件在该输入下触发降级判定落 Degraded（InkVandyke3Host.kt L113），旧期望 Ready 与主件口径不符。
        assertEquals(Inkvandyke3Stage.Degraded, h.stage)
    }

    @Test
    fun `zero umber and zero bitumen compute zero sepia`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(0))
        h.dispatch(Inkvandyke3Event.SetBitumen(0f))
        assertEquals(0f, h.state.sepia, 1e-6f)
    }

    @Test
    fun `mid values compute half sepia`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        h.dispatch(Inkvandyke3Event.SetBitumen(0.5f))
        assertEquals(0.5f, h.state.sepia, 1e-6f)
    }

    @Test
    fun `umber below zero and above twenty four both clamp`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(-3))
        assertEquals(0, h.state.spec.umber)
        h.dispatch(Inkvandyke3Event.SetUmber(30))
        assertEquals(24, h.state.spec.umber)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkvandyke3Stage.Degraded, h.stage)
    }

    @Test
    fun `bitumen below zero and above one both clamp`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        h.dispatch(Inkvandyke3Event.SetBitumen(-0.2f))
        assertEquals(0f, h.state.spec.bitumenRatio, 1e-6f)
        h.dispatch(Inkvandyke3Event.SetBitumen(1.2f))
        assertEquals(1f, h.state.spec.bitumenRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy bitumen marks sooty and counts`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        h.dispatch(Inkvandyke3Event.SetBitumen(0.85f))
        assertTrue(h.state.sooty)
        assertEquals(1, h.stats.sootyCount)
        assertEquals(Inkvandyke3Stage.Degraded, h.stage)
        assertEquals(Inkvandyke3Mark.SOOTY, h.lastMark)
    }

    @Test
    fun `bitumen at eighty two stays not sooty`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        h.dispatch(Inkvandyke3Event.SetBitumen(0.82f))
        assertFalse(h.state.sooty)
        assertEquals(0, h.stats.sootyCount)
    }

    @Test
    fun `repeated same umber is idempotent and state unchanged`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        val before = h.state.sepia
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkvandyke3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.sepia, 1e-6f)
        assertEquals(12, h.state.spec.umber)
    }

    @Test
    fun `repeated same bitumen is idempotent`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        h.dispatch(Inkvandyke3Event.SetBitumen(0.5f))
        h.dispatch(Inkvandyke3Event.SetBitumen(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.bitumenRatio, 1e-6f)
    }

    @Test
    fun `bitumen before umber is rejected and stays empty`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetBitumen(0.5f))
        assertEquals(Inkvandyke3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkvandyke3Mark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.bitumenRatio, 1e-6f)
    }

    @Test
    fun `sooty is not judged before bitumen setter succeeds`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        assertFalse(h.state.sooty)
        assertEquals(0, h.stats.sootyCount)
    }

    @Test
    fun `non finite NaN bitumen fails the host`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetBitumen(Float.NaN))
        assertEquals(Inkvandyke3Stage.Failed, h.stage)
        assertEquals(Inkvandyke3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite infinite bitumen fails the host`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetBitumen(Float.POSITIVE_INFINITY))
        assertEquals(Inkvandyke3Stage.Failed, h.stage)
        assertEquals(Inkvandyke3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetBitumen(Float.NaN))
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        assertEquals(Inkvandyke3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkvandyke3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `idempotent repeat does not increment success count`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        val successBefore = h.stats.successCount
        h.dispatch(Inkvandyke3Event.SetUmber(12))
        assertEquals(successBefore, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(-3))
        h.dispatch(Inkvandyke3Event.SetBitumen(1.2f))
        h.dispatch(Inkvandyke3Event.Reset)
        assertEquals(Inkvandyke3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.umber)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetUmber(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkVandyke3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names bitumen field`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetBitumen(Float.NaN))
        assertTrue(h.reason!!.contains("沥青比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkVandyke3Host()
        h.dispatch(Inkvandyke3Event.SetBitumen(Float.POSITIVE_INFINITY))
        h.dispatch(Inkvandyke3Event.Reset)
        assertEquals(Inkvandyke3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkvandyke3Mark.PLAIN, h.lastMark)
    }
}
