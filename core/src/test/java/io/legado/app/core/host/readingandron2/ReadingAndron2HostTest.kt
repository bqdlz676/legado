package io.legado.app.core.host.readingandron2

import io.legado.app.core.host.readingandron2.Andron2Spec
import io.legado.app.core.host.readingandron2.ReadingAndron2Host
import io.legado.app.core.host.readingandron2.Readingandron2Event
import io.legado.app.core.host.readingandron2.Readingandron2Mark
import io.legado.app.core.host.readingandron2.Readingandron2Stage
import io.legado.app.core.host.readingandron2.ReadingAndron2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 男室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class ReadingAndron2HostTest {

    @Test
    fun `fresh host starts empty with zero privacy and not cramped`() {
        val h = ReadingAndron2Host()
        assertEquals(Readingandron2Stage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-6f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `set beds lands ready with configured beds`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        assertEquals(Readingandron2Stage.Ready, h.stage)
        assertEquals(3, h.state.spec.beds)
    }

    @Test
    fun `full six beds and twenty four hundred passage computes full privacy`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(6))
        h.dispatch(Readingandron2Event.SetPassage(2400))
        assertEquals(1f, h.state.privacy, 1e-6f)
        assertEquals(Readingandron2Stage.Ready, h.stage)
    }

    @Test
    fun `low one bed and seven hundred passage computes minimal privacy`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(1))
        h.dispatch(Readingandron2Event.SetPassage(700))
        // 判据③下界：1/6×0.45 + 700/2400×0.55 ≈ 0.2354
        assertEquals(0.2354f, h.state.privacy, 1e-3f)
    }

    @Test
    fun `mid three beds and fifteen hundred passage computes mid privacy`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(1500))
        // 判据③中值：3/6×0.45 + 1500/2400×0.55 ≈ 0.5688
        assertEquals(0.5688f, h.state.privacy, 1e-3f)
    }

    @Test
    fun `beds below one and above six both clamp`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(0))
        assertEquals(1, h.state.spec.beds)
        h.dispatch(Readingandron2Event.SetBeds(7))
        assertEquals(6, h.state.spec.beds)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingandron2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `passage below seven hundred and above twenty four hundred both clamp`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(600))
        assertEquals(700, h.state.spec.passageMm)
        h.dispatch(Readingandron2Event.SetPassage(3000))
        assertEquals(2400, h.state.spec.passageMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `passage below nine fifty marks cramped and counts`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(900))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(Readingandron2Stage.Degraded, h.stage)
        assertEquals(Readingandron2Mark.CRAMPED, h.lastMark)
    }

    @Test
    fun `passage at nine fifty stays not cramped`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(950))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `passage before beds is rejected and stays empty`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetPassage(1500))
        assertEquals(Readingandron2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingandron2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.passageMm)
    }

    @Test
    fun `beds alone does not mark cramped`() {
        // 二阶守卫：首字段刚设、过道宽仍为默认值时，不得误判局促。
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `repeated same beds is idempotent and state unchanged`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(1500))
        val before = h.state.privacy
        h.dispatch(Readingandron2Event.SetBeds(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingandron2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.privacy, 1e-6f)
        assertEquals(3, h.state.spec.beds)
    }

    @Test
    fun `repeated same passage is idempotent`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(1500))
        h.dispatch(Readingandron2Event.SetPassage(1500))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1500, h.state.spec.passageMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(0))
        h.dispatch(Readingandron2Event.SetPassage(3000))
        h.dispatch(Readingandron2Event.Reset)
        assertEquals(Readingandron2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.beds)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingAndron2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped beds keeps degraded stage`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(7))
        assertEquals(Readingandron2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `in range pair lands ready and counts success`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(1500))
        assertEquals(Readingandron2Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
        assertEquals(Readingandron2Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `spec snapshot matches dispatched pair`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(4))
        h.dispatch(Readingandron2Event.SetPassage(1800))
        assertEquals(Andron2Spec(beds = 4, passageMm = 1800), h.state.spec)
    }

    @Test
    fun `cramped clears when passage widened`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(900))
        assertTrue(h.state.cramped)
        h.dispatch(Readingandron2Event.SetPassage(1500))
        assertFalse(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(0.5688f, h.state.privacy, 1e-3f)
        assertEquals(Readingandron2Stage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingAndron2Host()
        h.dispatch(Readingandron2Event.SetBeds(3))
        h.dispatch(Readingandron2Event.SetPassage(1500))
        h.dispatch(Readingandron2Event.SetPassage(1500))
        assertEquals(3, h.stats.eventTotal)
    }
}
