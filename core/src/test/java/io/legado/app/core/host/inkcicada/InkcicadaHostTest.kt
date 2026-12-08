package io.legado.app.core.host.inkcicada

import io.legado.app.core.host.inkcicada.InkcicadaEvent
import io.legado.app.core.host.inkcicada.InkcicadaHost
import io.legado.app.core.host.inkcicada.InkcicadaMark
import io.legado.app.core.host.inkcicada.InkcicadaStage
import io.legado.app.core.host.inkcicada.InkcicadaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨蝉状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcicadaHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InkcicadaHost()
        assertEquals(InkcicadaStage.Empty, h.stage)
        assertEquals(0f, h.state.wingClarity, 1e-4f)
        assertFalse(h.state.smeared)
    }

    @Test
    fun `set pressure and wet yields ready clarity zero five seven five`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(0.5f))
        h.dispatch(InkcicadaEvent.SetWet(0.5f))
        assertEquals(InkcicadaStage.Ready, h.stage)
        assertEquals(0.575f, h.state.wingClarity, 1e-4f)
        assertFalse(h.state.smeared)
    }

    @Test
    fun `clarity never falls below zero in clamped domain`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(1f))
        h.dispatch(InkcicadaEvent.SetWet(1f))
        assertTrue(h.state.wingClarity >= 0f)
        assertEquals(0.15f, h.state.wingClarity, 1e-4f)
    }

    @Test
    fun `pressure below min and above max are clamped and degraded`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(-0.2f))
        assertEquals(0f, h.state.spec.brushPressure, 1e-4f)
        h.dispatch(InkcicadaEvent.SetPressure(1.3f))
        assertEquals(1f, h.state.spec.brushPressure, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkcicadaStage.Degraded, h.stage)
    }

    @Test
    fun `wet below min and above max are clamped and degraded`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(0.5f))
        h.dispatch(InkcicadaEvent.SetWet(-0.2f))
        assertEquals(0f, h.state.spec.inkWet, 1e-4f)
        h.dispatch(InkcicadaEvent.SetWet(1.3f))
        assertEquals(1f, h.state.spec.inkWet, 1e-4f)
        // 首次 -0.2 归一到 0 与初始规格相同判幂等早退（Host.kt:158），不计钳；第二次 1.3 越界钳制一次 → clampedCount=1
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcicadaStage.Degraded, h.stage)
    }

    @Test
    fun `low clarity smears wing and degrades`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(1f))
        h.dispatch(InkcicadaEvent.SetWet(1f))
        assertTrue(h.state.smeared)
        assertEquals(1, h.stats.smearedCount)
        assertEquals(InkcicadaMark.SMEARED, h.lastMark)
        assertEquals(InkcicadaStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing either setter while smeared does not double count`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(1f))
        h.dispatch(InkcicadaEvent.SetWet(1f))
        assertEquals(1, h.stats.smearedCount)
        // 同态再发笔压与墨湿：糊翼仍成立，边沿不再累计，计数不再增加。
        h.dispatch(InkcicadaEvent.SetPressure(0.9f))
        h.dispatch(InkcicadaEvent.SetWet(0.9f))
        assertTrue(h.state.smeared)
        assertEquals(1, h.stats.smearedCount)
    }

    @Test
    fun `smear boundary excludes exactly zero three five clarity`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(0.2f))
        h.dispatch(InkcicadaEvent.SetWet(1f))
        assertEquals(0.35f, h.state.wingClarity, 1e-4f)
        assertFalse(h.state.smeared)
    }

    @Test
    fun `repeated identical pressure is idempotent`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(0.5f))
        h.dispatch(InkcicadaEvent.SetWet(0.5f))
        h.dispatch(InkcicadaEvent.SetPressure(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcicadaMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical wet is idempotent`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(0.5f))
        h.dispatch(InkcicadaEvent.SetWet(0.5f))
        h.dispatch(InkcicadaEvent.SetWet(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcicadaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting wet before pressure stays empty`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetWet(0.5f))
        assertEquals(InkcicadaStage.Empty, h.stage)
        assertEquals(0.5f, h.state.spec.inkWet, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(0.5f))
        h.dispatch(InkcicadaEvent.SetWet(0.5f))
        h.dispatch(InkcicadaEvent.Reset)
        assertEquals(InkcicadaStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite pressure enters failed and later events are rejected`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(Float.NEGATIVE_INFINITY))
        assertEquals(InkcicadaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcicadaEvent.SetPressure(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcicadaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite wet enters failed`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetWet(Float.NaN))
        assertEquals(InkcicadaStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(1.3f))
        h.dispatch(InkcicadaEvent.SetWet(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkcicadaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names pressure field`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetPressure(Float.NaN))
        assertTrue(h.reason!!.contains("笔压"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcicadaHost()
        h.dispatch(InkcicadaEvent.SetWet(Float.POSITIVE_INFINITY))
        h.dispatch(InkcicadaEvent.Reset)
        assertEquals(InkcicadaStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcicadaMark.PLAIN, h.lastMark)
    }
}
