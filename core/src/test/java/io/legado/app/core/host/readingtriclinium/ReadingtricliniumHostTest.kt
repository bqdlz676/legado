package io.legado.app.core.host.readingtriclinium

import io.legado.app.core.host.readingtriclinium.ReadingtricliniumEvent
import io.legado.app.core.host.readingtriclinium.ReadingtricliniumHost
import io.legado.app.core.host.readingtriclinium.ReadingtricliniumMark
import io.legado.app.core.host.readingtriclinium.ReadingtricliniumStage
import io.legado.app.core.host.readingtriclinium.ReadingtricliniumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三榻厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingtricliniumHostTest {

    @Test
    fun `fresh host starts empty with zero conviviality and not dim`() {
        val h = ReadingtricliniumHost()
        assertEquals(ReadingtricliniumStage.Empty, h.stage)
        assertEquals(0f, h.state.conviviality, 1e-6f)
        assertFalse(h.state.dim)
    }

    @Test
    fun `set couches lands ready with configured couches`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        assertEquals(ReadingtricliniumStage.Ready, h.stage)
        assertEquals(5, h.state.spec.couches)
    }

    @Test
    fun `full couches and full lamp computes full conviviality`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(9))
        h.dispatch(ReadingtricliniumEvent.SetLamp(1600))
        assertEquals(1f, h.state.conviviality, 1e-6f)
        assertEquals(ReadingtricliniumStage.Ready, h.stage)
    }

    @Test
    fun `min couches and min lamp computes low conviviality`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(1))
        h.dispatch(ReadingtricliniumEvent.SetLamp(200))
        assertEquals(0.1188f, h.state.conviviality, 1e-3f)
    }

    @Test
    fun `mid values compute mid conviviality`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        h.dispatch(ReadingtricliniumEvent.SetLamp(900))
        assertEquals(0.5594f, h.state.conviviality, 1e-3f)
    }

    @Test
    fun `couches below one and above nine both clamp`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(0))
        assertEquals(1, h.state.spec.couches)
        h.dispatch(ReadingtricliniumEvent.SetCouches(12))
        assertEquals(9, h.state.spec.couches)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingtricliniumStage.Degraded, h.stage)
    }

    @Test
    fun `lamp below two hundred and above sixteen hundred both clamp`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        h.dispatch(ReadingtricliniumEvent.SetLamp(120))
        assertEquals(200, h.state.spec.lampMm)
        h.dispatch(ReadingtricliniumEvent.SetLamp(2000))
        assertEquals(1600, h.state.spec.lampMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short lamp marks dim and counts`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(9))
        h.dispatch(ReadingtricliniumEvent.SetLamp(300))
        assertTrue(h.state.dim)
        assertEquals(1, h.stats.dimCount)
        assertEquals(ReadingtricliniumStage.Degraded, h.stage)
        assertEquals(ReadingtricliniumMark.DIM, h.lastMark)
    }

    @Test
    fun `lamp at four hundred stays not dim`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(9))
        h.dispatch(ReadingtricliniumEvent.SetLamp(400))
        assertFalse(h.state.dim)
        assertEquals(0, h.stats.dimCount)
    }

    @Test
    fun `repeated same couches is idempotent and state unchanged`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        val before = h.state.conviviality
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingtricliniumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.conviviality, 1e-6f)
        assertEquals(5, h.state.spec.couches)
    }

    @Test
    fun `repeated same lamp is idempotent`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        h.dispatch(ReadingtricliniumEvent.SetLamp(900))
        h.dispatch(ReadingtricliniumEvent.SetLamp(900))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(900, h.state.spec.lampMm)
    }

    @Test
    fun `set lamp before couches is rejected`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetLamp(900))
        assertEquals(ReadingtricliniumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingtricliniumMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.lampMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(0))
        h.dispatch(ReadingtricliniumEvent.SetLamp(2000))
        h.dispatch(ReadingtricliniumEvent.Reset)
        assertEquals(ReadingtricliniumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.couches)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingtricliniumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        h.dispatch(ReadingtricliniumEvent.SetLamp(900))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位榻数 5、灯距未设取 0，氛围 = 5/9×0.45 + 0/1600×0.55 = 0.25；灯距未设前不判昏暗。
    @Test
    fun `couches only blends zero lamp part`() {
        val h = ReadingtricliniumHost()
        h.dispatch(ReadingtricliniumEvent.SetCouches(5))
        assertEquals(0.25f, h.state.conviviality, 1e-6f)
        assertFalse(h.state.dim)
    }
}
