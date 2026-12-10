package io.legado.app.core.host.readingcollegium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读学人共读厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcollegiumHostTest {

    @Test
    fun `fresh host starts empty with zero liveliness and no noise`() {
        val h = ReadingcollegiumHost()
        assertEquals(ReadingcollegiumStage.Empty, h.stage)
        assertEquals(0f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `set seats seeds condition and lands ready`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        assertEquals(ReadingcollegiumStage.Ready, h.stage)
        assertEquals(6, h.state.spec.seatRingCount)
    }

    @Test
    fun `standard seats and volumes compute half liveliness without noise`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(30))
        // 6/12×0.5 + 30/60×0.5 = 0.25 + 0.25 = 0.5，不判喧闹。
        assertEquals(0.5f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
        assertEquals(ReadingcollegiumStage.Ready, h.stage)
    }

    @Test
    fun `seats below one clamp to one and above twelve clamp to twelve`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(0))
        assertEquals(1, h.state.spec.seatRingCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcollegiumEvent.SetSeats(13))
        assertEquals(12, h.state.spec.seatRingCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `volumes below one clamp to one and above sixty clamp to sixty`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(0))
        assertEquals(1, h.state.spec.topicVolumeCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcollegiumEvent.SetVolumes(61))
        assertEquals(60, h.state.spec.topicVolumeCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high liveliness marks noisy and degrades`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(12))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(60))
        // 12/12×0.5 + 60/60×0.5 = 1.0，严格大于 0.9 判喧闹。
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        assertEquals(ReadingcollegiumMark.NOISY, h.lastMark)
        assertEquals(ReadingcollegiumStage.Degraded, h.stage)
    }

    @Test
    fun `liveliness exactly nine tenths does not get noisy`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(12))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(48))
        // 12/12×0.5 + 48/60×0.5 = 0.5 + 0.4 = 0.9，严格大于 0.9 才喧闹，临界值不判。
        assertEquals(0.9f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `max seats and volumes yield full liveliness`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(12))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(60))
        assertEquals(1f, h.state.liveliness, 1e-4f)
        assertTrue(h.state.noisy)
    }

    @Test
    fun `repeating same seats and volumes is idempotent`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(30))
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(30))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcollegiumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.liveliness, 1e-4f)
    }

    @Test
    fun `set volumes before seats is rejected and stays empty`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetVolumes(30))
        assertEquals(ReadingcollegiumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcollegiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(30))
        h.dispatch(ReadingcollegiumEvent.Reset)
        assertEquals(ReadingcollegiumStage.Empty, h.stage)
        assertEquals(0f, h.state.liveliness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(0))
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        assertEquals(ReadingcollegiumStage.Degraded, h.stage)
        assertEquals(6, h.state.spec.seatRingCount)
    }

    @Test
    fun `noisy degradation stays sticky after later calm input`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(12))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(60))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(30))
        // 已置降级后，后续合规输入不回读 Degraded 标记。
        assertEquals(ReadingcollegiumStage.Degraded, h.stage)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `clamped seats alone does not flag noise while liveliness stays low`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(13))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(1))
        assertEquals(12, h.state.spec.seatRingCount)
        assertFalse(h.state.noisy)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(0))
        h.dispatch(ReadingcollegiumEvent.SetSeats(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcollegiumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(6))
        h.dispatch(ReadingcollegiumEvent.SetVolumes(30))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设座圈、册数未设取 0，热度 = 12/12×0.5 + 0 = 0.5，不判喧闹。
    @Test
    fun `seats only blends zero volume part`() {
        val h = ReadingcollegiumHost()
        h.dispatch(ReadingcollegiumEvent.SetSeats(12))
        assertEquals(0.5f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
    }
}
