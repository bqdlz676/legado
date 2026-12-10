package io.legado.app.core.host.readingtransom

import io.legado.app.core.host.readingtransom.ReadingtransomEvent
import io.legado.app.core.host.readingtransom.ReadingtransomHost
import io.legado.app.core.host.readingtransom.ReadingtransomMark
import io.legado.app.core.host.readingtransom.ReadingtransomStage
import io.legado.app.core.host.readingtransom.ReadingtransomStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读气窗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingtransomHostTest {

    @Test
    fun `fresh host starts empty with zero draft and not fluttering`() {
        val h = ReadingtransomHost()
        assertEquals(ReadingtransomStage.Empty, h.stage)
        assertEquals(0f, h.state.draft, 1e-4f)
        assertFalse(h.state.pageFlutter)
    }

    @Test
    fun `set vent seeds condition and lands ready`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        assertEquals(ReadingtransomStage.Ready, h.stage)
        assertEquals(200f, h.state.spec.ventHeightDp, 1e-4f)
        assertEquals(0f, h.state.draft, 1e-4f)
        assertFalse(h.state.pageFlutter)
    }

    @Test
    fun `vent below eighty clamps to eighty and counts clamped`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(40f))
        assertEquals(80f, h.state.spec.ventHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingtransomMark.CLAMPED, h.lastMark)
        assertEquals(ReadingtransomStage.Degraded, h.stage)
    }

    @Test
    fun `vent above three twenty clamps to three twenty`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(400f))
        assertEquals(320f, h.state.spec.ventHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wind below zero clamps to zero`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        h.dispatch(ReadingtransomEvent.SetWind(-0.5f))
        assertEquals(0f, h.state.spec.windLevel, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wind above one clamps to one`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        h.dispatch(ReadingtransomEvent.SetWind(1.8f))
        assertEquals(1f, h.state.spec.windLevel, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `full vent with full wind flutters and counts flutter`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(320f))
        h.dispatch(ReadingtransomEvent.SetWind(1f))
        assertEquals(1f, h.state.draft, 1e-4f)
        assertTrue(h.state.pageFlutter)
        assertEquals(1, h.stats.flutterCount)
        assertEquals(ReadingtransomMark.FLUTTER, h.lastMark)
        assertEquals(ReadingtransomStage.Degraded, h.stage)
    }

    @Test
    fun `full vent with calm wind keeps draft zero`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(320f))
        h.dispatch(ReadingtransomEvent.SetWind(0f))
        assertEquals(0f, h.state.draft, 1e-4f)
        assertFalse(h.state.pageFlutter)
    }

    @Test
    fun `draft exactly six tenths does not flutter`() {
        val h = ReadingtransomHost()
        // 320 / 320 × 0.6 = 0.6，恰等于阈值，严格大于才吹动。
        h.dispatch(ReadingtransomEvent.SetVent(320f))
        h.dispatch(ReadingtransomEvent.SetWind(0.6f))
        assertFalse(h.state.pageFlutter)
        assertEquals(0.6f, h.state.draft, 1e-4f)
    }

    @Test
    fun `repeating same vent and wind is idempotent`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        h.dispatch(ReadingtransomEvent.SetWind(0.4f))
        h.dispatch(ReadingtransomEvent.SetWind(0.4f))
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingtransomMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set wind before vent is rejected and stays empty`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetWind(0.4f))
        assertEquals(ReadingtransomStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingtransomMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite vent enters failed and later events are rejected`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(Float.NaN))
        assertEquals(ReadingtransomStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingtransomEvent.SetWind(0.4f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingtransomMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        h.dispatch(ReadingtransomEvent.SetWind(0.4f))
        h.dispatch(ReadingtransomEvent.Reset)
        assertEquals(ReadingtransomStage.Empty, h.stage)
        assertEquals(0f, h.state.draft, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(400f))
        h.dispatch(ReadingtransomEvent.SetVent(400f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 依同件多数用例口径：重复同值走幂等早退，不再重复计钳制（repeating same vent and wind is idempotent 兄弟用例同向）；首条越限计 clamped 1，次条计 idempotent 1。
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingtransomStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        h.dispatch(ReadingtransomEvent.SetWind(0.4f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：窗高 200、风力 0.8，通风量 = 200/320×0.8 = 0.5，未超 0.6 不吹动。
    @Test
    fun `mid vent and moderate wind stays below flutter gate`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(200f))
        h.dispatch(ReadingtransomEvent.SetWind(0.8f))
        assertEquals(0.5f, h.state.draft, 1e-4f)
        assertFalse(h.state.pageFlutter)
    }

    @Test
    fun `repeated vent event does not re-count flutter`() {
        val h = ReadingtransomHost()
        h.dispatch(ReadingtransomEvent.SetVent(320f))
        h.dispatch(ReadingtransomEvent.SetWind(1f))
        assertTrue(h.state.pageFlutter)
        assertEquals(1, h.stats.flutterCount)
        h.dispatch(ReadingtransomEvent.SetVent(240f))
        assertTrue(h.state.pageFlutter)
        assertEquals(1, h.stats.flutterCount)
    }
}
