package io.legado.app.core.host.readingxystus3

import io.legado.app.core.host.readingxystus3.ReadingXystus3Host
import io.legado.app.core.host.readingxystus3.Readingxystus3Event
import io.legado.app.core.host.readingxystus3.Readingxystus3Mark
import io.legado.app.core.host.readingxystus3.Readingxystus3Stage
import io.legado.app.core.host.readingxystus3.Readingxystus3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 园径柱廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingXystus3HostTest {

    @Test
    fun `fresh host starts empty with zero promenade and not narrow`() {
        val h = ReadingXystus3Host()
        assertEquals(Readingxystus3Stage.Empty, h.stage)
        assertEquals(0f, h.state.promenade, 1e-6f)
        assertFalse(h.state.narrow)
    }

    @Test
    fun `set beds only lands ready with beds stored`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        assertEquals(Readingxystus3Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.beds)
        assertEquals(0f, h.state.promenade, 1e-6f)
    }

    @Test
    fun `full beds and full walk computes full promenade`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(12))
        h.dispatch(Readingxystus3Event.SetWalk(3200))
        assertEquals(1f, h.state.promenade, 1e-6f)
        assertEquals(Readingxystus3Stage.Ready, h.stage)
    }

    @Test
    fun `minimum beds and minimum walk computes low promenade`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(1))
        h.dispatch(Readingxystus3Event.SetWalk(800))
        assertEquals(0.1833f, h.state.promenade, 1e-3f)
    }

    @Test
    fun `mid beds and mid walk computes half promenade`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        h.dispatch(Readingxystus3Event.SetWalk(2000))
        assertEquals(0.575f, h.state.promenade, 1e-6f)
    }

    @Test
    fun `walk below twelve hundred marks narrow and counts`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        h.dispatch(Readingxystus3Event.SetWalk(1100))
        assertTrue(h.state.narrow)
        assertEquals(1, h.stats.narrowCount)
        assertEquals(Readingxystus3Stage.Degraded, h.stage)
        assertEquals(Readingxystus3Mark.NARROW, h.lastMark)
    }

    @Test
    fun `beds reseat after narrow does not double count narrow`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        h.dispatch(Readingxystus3Event.SetWalk(1100))
        assertEquals(1, h.stats.narrowCount)
        // 花坛重设：狭窄持续，计数不再增加。
        h.dispatch(Readingxystus3Event.SetBeds(8))
        assertEquals(1, h.stats.narrowCount)
        assertTrue(h.state.narrow)
    }

    @Test
    fun `walk at twelve hundred stays not narrow`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        h.dispatch(Readingxystus3Event.SetWalk(1200))
        assertFalse(h.state.narrow)
        assertEquals(0, h.stats.narrowCount)
    }

    @Test
    fun `beds below one and above twelve both clamp`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(0))
        assertEquals(1, h.state.spec.beds)
        h.dispatch(Readingxystus3Event.SetBeds(15))
        assertEquals(12, h.state.spec.beds)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingxystus3Stage.Degraded, h.stage)
    }

    @Test
    fun `walk below eight hundred and above thirty two hundred both clamp`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        h.dispatch(Readingxystus3Event.SetWalk(600))
        assertEquals(800, h.state.spec.walkMm)
        h.dispatch(Readingxystus3Event.SetWalk(4000))
        assertEquals(3200, h.state.spec.walkMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `walk before beds is rejected and stays empty`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetWalk(2000))
        assertEquals(Readingxystus3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingxystus3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeated same beds is idempotent and state unchanged`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        val before = h.state.promenade
        h.dispatch(Readingxystus3Event.SetBeds(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingxystus3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.promenade, 1e-6f)
        assertEquals(6, h.state.spec.beds)
    }

    @Test
    fun `repeated same walk is idempotent`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        h.dispatch(Readingxystus3Event.SetWalk(2000))
        h.dispatch(Readingxystus3Event.SetWalk(2000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2000, h.state.spec.walkMm)
    }

    @Test
    fun `beds set alone does not misjudge narrow from default walk`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(1))
        assertFalse(h.state.narrow)
        assertEquals(0, h.stats.narrowCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(0))
        h.dispatch(Readingxystus3Event.SetWalk(4000))
        h.dispatch(Readingxystus3Event.Reset)
        assertEquals(Readingxystus3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.beds)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingxystus3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped beds mark precedes plain and success counted once`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(15))
        assertEquals(Readingxystus3Mark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.stats.clampedCount)
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(6))
        h.dispatch(Readingxystus3Event.SetWalk(2000))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：花坛满档 12、步道下限 800，游廊感 = 12/12×0.4 + 800/3200×0.6 = 0.55；800 < 1200 判狭窄。
    @Test
    fun `full beds and low walk compute partial promenade and narrow`() {
        val h = ReadingXystus3Host()
        h.dispatch(Readingxystus3Event.SetBeds(12))
        h.dispatch(Readingxystus3Event.SetWalk(800))
        assertEquals(0.55f, h.state.promenade, 1e-3f)
        assertTrue(h.state.narrow)
    }
}
