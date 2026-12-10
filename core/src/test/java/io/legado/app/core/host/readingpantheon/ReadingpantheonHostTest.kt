package io.legado.app.core.host.readingpantheon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读诸贤圆厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpantheonHostTest {

    @Test
    fun `fresh host starts empty with zero grandeur and no imbalance`() {
        val h = ReadingpantheonHost()
        assertEquals(ReadingpantheonStage.Empty, h.stage)
        assertEquals(0f, h.state.grandeur, 1e-4f)
        assertFalse(h.state.unbalanced)
    }

    @Test
    fun `set niches seeds condition and lands ready`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        assertEquals(ReadingpantheonStage.Ready, h.stage)
        assertEquals(16, h.state.spec.nicheCount)
    }

    @Test
    fun `standard niches and oculus compute grandeur without imbalance`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        h.dispatch(ReadingpantheonEvent.SetOculus(2000f))
        // 16/32×0.5 + 2000/4000×0.5 = 0.25 + 0.25 = 0.5，不判失衡。
        assertEquals(0.5f, h.state.grandeur, 1e-4f)
        assertFalse(h.state.unbalanced)
        assertEquals(ReadingpantheonStage.Ready, h.stage)
        assertEquals(ReadingpantheonMark.PLAIN, h.lastMark)
    }

    @Test
    fun `niches below four clamps to four and counts clamped`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(2))
        assertEquals(4, h.state.spec.nicheCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpantheonMark.CLAMPED, h.lastMark)
        assertEquals(ReadingpantheonStage.Degraded, h.stage)
    }

    @Test
    fun `niches above thirty two clamps to thirty two`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(40))
        assertEquals(32, h.state.spec.nicheCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `small oculus clamps to four hundred and huge oculus clamps to four thousand`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        h.dispatch(ReadingpantheonEvent.SetOculus(100f))
        assertEquals(400f, h.state.spec.oculusDiameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingpantheonEvent.SetOculus(5000f))
        assertEquals(4000f, h.state.spec.oculusDiameterMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `big oculus with few niches marks unbalanced and degrades`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(6))
        h.dispatch(ReadingpantheonEvent.SetOculus(3500f))
        assertTrue(h.state.unbalanced)
        assertEquals(1, h.stats.unbalancedCount)
        assertEquals(ReadingpantheonMark.UNBALANCED, h.lastMark)
        assertEquals(ReadingpantheonStage.Degraded, h.stage)
    }

    @Test
    fun `eight niches with big oculus does not unbalance`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(8))
        h.dispatch(ReadingpantheonEvent.SetOculus(3500f))
        assertFalse(h.state.unbalanced)
        assertEquals(ReadingpantheonMark.PLAIN, h.lastMark)
    }

    @Test
    fun `oculus exactly three thousand with few niches does not unbalance`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(6))
        h.dispatch(ReadingpantheonEvent.SetOculus(3000f))
        assertFalse(h.state.unbalanced)
        assertEquals(ReadingpantheonMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max niches and oculus yield full grandeur`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(32))
        h.dispatch(ReadingpantheonEvent.SetOculus(4000f))
        assertEquals(1f, h.state.grandeur, 1e-4f)
        assertFalse(h.state.unbalanced)
    }

    @Test
    fun `repeating same niches and oculus is idempotent`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        h.dispatch(ReadingpantheonEvent.SetOculus(2000f))
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        h.dispatch(ReadingpantheonEvent.SetOculus(2000f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpantheonMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.grandeur, 1e-4f)
    }

    @Test
    fun `set oculus before niches is rejected and stays empty`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetOculus(2000f))
        assertEquals(ReadingpantheonStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpantheonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite oculus enters failed and later events are rejected`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        h.dispatch(ReadingpantheonEvent.SetOculus(Float.POSITIVE_INFINITY))
        assertEquals(ReadingpantheonStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingpantheonEvent.SetNiches(10))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpantheonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        h.dispatch(ReadingpantheonEvent.SetOculus(2000f))
        h.dispatch(ReadingpantheonEvent.Reset)
        assertEquals(ReadingpantheonStage.Empty, h.stage)
        assertEquals(0f, h.state.grandeur, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(2))
        h.dispatch(ReadingpantheonEvent.SetNiches(2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpantheonStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `niches alone do not report imbalance until oculus arrives`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(6))
        assertFalse(h.state.unbalanced)
        assertEquals(0, h.stats.unbalancedCount)
        h.dispatch(ReadingpantheonEvent.SetOculus(3500f))
        assertTrue(h.state.unbalanced)
    }

    // 主路径：设壁龛 + 设口径两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(16))
        h.dispatch(ReadingpantheonEvent.SetOculus(2000f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满壁龛 32、口径未设时私有 oculusMm 取初值 0（不按下限 400 回填），
    // 庄重 = 32/32×0.5 + 0/4000×0.5 = 0.5；口径未置 known，失衡守卫不触发，故不失衡。
    @Test
    fun `niches only blends minimum oculus part`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(32))
        assertEquals(0.5f, h.state.grandeur, 1e-4f)
        assertFalse(h.state.unbalanced)
    }

    // 失衡状态延续到壁龛事件时，壁龛事件只回读标记，不二次累计失衡计数。
    @Test
    fun `remaining unbalanced on niches event does not increment count again`() {
        val h = ReadingpantheonHost()
        h.dispatch(ReadingpantheonEvent.SetNiches(6))
        h.dispatch(ReadingpantheonEvent.SetOculus(3500f))
        assertTrue(h.state.unbalanced)
        assertEquals(1, h.stats.unbalancedCount)
        h.dispatch(ReadingpantheonEvent.SetNiches(5))
        assertTrue(h.state.unbalanced)
        assertEquals(1, h.stats.unbalancedCount)
    }
}
