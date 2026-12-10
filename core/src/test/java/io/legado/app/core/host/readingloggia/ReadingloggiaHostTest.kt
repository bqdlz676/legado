package io.legado.app.core.host.readingloggia

import io.legado.app.core.host.readingloggia.LoggiaMark
import io.legado.app.core.host.readingloggia.LoggiaStage
import io.legado.app.core.host.readingloggia.ReadingloggiaEvent
import io.legado.app.core.host.readingloggia.ReadingloggiaHost
import io.legado.app.core.host.readingloggia.ReadingloggiaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读凉廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingloggiaHostTest {

    @Test
    fun `fresh host starts empty with zero rain ready and no splashed`() {
        val h = ReadingloggiaHost()
        assertEquals(LoggiaStage.Empty, h.stage)
        assertEquals(0f, h.state.rainReady, 1e-4f)
        assertFalse(h.state.splashed)
        assertEquals(300f, h.state.spec.bayWidthDp, 1e-4f)
        assertEquals(0f, h.state.spec.eaveOverhangDp, 1e-4f)
    }

    @Test
    fun `set bay and eave together reaches high readiness`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(750f))
        h.dispatch(ReadingloggiaEvent.SetEave(500f))
        assertEquals(0.875f, h.state.rainReady, 1e-4f)
        assertFalse(h.state.splashed)
        // 注：首条开间事件在默认出挑 0 下判过飘雨，降级锁存保持 Degraded，Reset 后才清。
        assertEquals(LoggiaStage.Degraded, h.stage)
    }

    @Test
    fun `bay out of range clamps to bounds`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(100f))
        assertEquals(300f, h.state.spec.bayWidthDp, 1e-4f)
        h.dispatch(ReadingloggiaEvent.SetBay(2000f))
        assertEquals(1200f, h.state.spec.bayWidthDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(LoggiaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `eave out of range clamps to bounds`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(750f))
        h.dispatch(ReadingloggiaEvent.SetEave(-50f))
        assertEquals(0f, h.state.spec.eaveOverhangDp, 1e-4f)
        h.dispatch(ReadingloggiaEvent.SetEave(600f))
        assertEquals(500f, h.state.spec.eaveOverhangDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wide bay with no eave flags splashed and counts it`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(1200f))
        assertEquals(0f, h.state.rainReady, 1e-4f)
        assertTrue(h.state.splashed)
        assertEquals(1, h.stats.splashedCount)
        assertEquals(LoggiaMark.SPLASHED, h.lastMark)
        assertEquals(LoggiaStage.Degraded, h.stage)
    }

    @Test
    fun `set eave before bay set is rejected and stays empty`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetEave(250f))
        assertEquals(LoggiaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(LoggiaMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.eaveOverhangDp, 1e-4f)
    }

    @Test
    fun `repeating same bay and eave is idempotent and keeps state`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(750f))
        h.dispatch(ReadingloggiaEvent.SetEave(250f))
        h.dispatch(ReadingloggiaEvent.SetBay(750f))
        h.dispatch(ReadingloggiaEvent.SetEave(250f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(LoggiaMark.IDEMPOTENT, h.lastMark)
        assertEquals(250f, h.state.spec.eaveOverhangDp, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(100f))
        h.dispatch(ReadingloggiaEvent.SetBay(100f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `rain ready at exactly thirty percent does not splash`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(1200f))
        h.dispatch(ReadingloggiaEvent.SetEave(187.5f))
        assertEquals(0.3f, h.state.rainReady, 1e-4f)
        assertFalse(h.state.splashed)
    }

    @Test
    fun `rain ready blends eave and bay terms`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(750f))
        h.dispatch(ReadingloggiaEvent.SetEave(250f))
        assertEquals(0.475f, h.state.rainReady, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(1200f))
        h.dispatch(ReadingloggiaEvent.SetEave(0f))
        h.dispatch(ReadingloggiaEvent.Reset)
        assertEquals(LoggiaStage.Empty, h.stage)
        assertFalse(h.state.splashed)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite eave enters failed and later events are rejected`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(750f))
        h.dispatch(ReadingloggiaEvent.SetEave(Float.NaN))
        assertEquals(LoggiaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingloggiaEvent.SetBay(900f))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（ReadingloggiaHost.kt L202-212），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(LoggiaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(100f))
        h.dispatch(ReadingloggiaEvent.SetBay(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingloggiaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设开间 + 设出挑两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(750f))
        h.dispatch(ReadingloggiaEvent.SetEave(500f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设开间下限 300、出挑未设取 0，可用度 = 0 + (1-300/1200)×0.2 = 0.15，判飘雨。
    @Test
    fun `bay only blends zero eave part`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(300f))
        assertEquals(0.15f, h.state.rainReady, 1e-4f)
        assertTrue(h.state.splashed)
    }

    // 飘雨状态延续到出挑事件时，出挑事件只回读标记，不二次累计飘雨计数。
    @Test
    fun `remaining splashed on eave event does not increment count again`() {
        val h = ReadingloggiaHost()
        h.dispatch(ReadingloggiaEvent.SetBay(1200f))
        h.dispatch(ReadingloggiaEvent.SetEave(0f))
        assertTrue(h.state.splashed)
        assertEquals(1, h.stats.splashedCount)
    }
}
