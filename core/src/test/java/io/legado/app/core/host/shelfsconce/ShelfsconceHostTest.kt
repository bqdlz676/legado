package io.legado.app.core.host.shelfsconce

import io.legado.app.core.host.shelfsconce.ShelfsconceEvent
import io.legado.app.core.host.shelfsconce.ShelfsconceHost
import io.legado.app.core.host.shelfsconce.ShelfsconceMark
import io.legado.app.core.host.shelfsconce.ShelfsconceStage
import io.legado.app.core.host.shelfsconce.ShelfsconceStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壁灯座状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfsconceHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfsconceHost()
        assertEquals(ShelfsconceStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertFalse(h.state.needMore)
    }

    @Test
    fun `one lamp forty books covers ready`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(40))
        assertEquals(ShelfsconceStage.Ready, h.stage)
        assertEquals(0.625f, h.state.coverage, 1e-4f)
        assertFalse(h.state.needMore)
    }

    @Test
    fun `one lamp hundred books needs more and degrades`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(100))
        assertEquals(0.25f, h.state.coverage, 1e-4f)
        assertTrue(h.state.needMore)
        assertEquals(1, h.stats.needMoreCount)
        assertEquals(ShelfsconceMark.NEED_MORE, h.lastMark)
        assertEquals(ShelfsconceStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing book after need more does not double count`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(100))
        assertEquals(1, h.stats.needMoreCount)
        // 同态再发书数：补灯仍成立，边沿不翻转，计数不再增加。
        h.dispatch(ShelfsconceEvent.SetBook(80))
        assertTrue(h.state.needMore)
        assertEquals(1, h.stats.needMoreCount)
    }

    @Test
    fun `coverage caps at one`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(12))
        h.dispatch(ShelfsconceEvent.SetBook(10))
        assertEquals(1f, h.state.coverage, 1e-4f)
        assertFalse(h.state.needMore)
    }

    @Test
    fun `lamp below min and above max are clamped and degraded`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(-3))
        assertEquals(0, h.state.spec.lampCount)
        h.dispatch(ShelfsconceEvent.SetLamp(15))
        assertEquals(12, h.state.spec.lampCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfsconceStage.Degraded, h.stage)
    }

    @Test
    fun `book below min and above max are clamped and degraded`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(-5))
        assertEquals(0, h.state.spec.bookCount)
        h.dispatch(ShelfsconceEvent.SetBook(320))
        assertEquals(300, h.state.spec.bookCount)
        // 首条 -5 归一到 0 撞初始 book=0，规格相同走幂等早退不计 clamp；仅 320→300 计 1。
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfsconceStage.Degraded, h.stage)
    }

    @Test
    fun `need more boundary excludes exactly half coverage`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(2))
        h.dispatch(ShelfsconceEvent.SetBook(100))
        assertEquals(0.5f, h.state.coverage, 1e-4f)
        assertFalse(h.state.needMore)
    }

    @Test
    fun `repeated identical lamp is idempotent`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(40))
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfsconceMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical book is idempotent`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(40))
        h.dispatch(ShelfsconceEvent.SetBook(40))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfsconceMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting book before lamp stays empty and rejected`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetBook(40))
        assertEquals(ShelfsconceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsconceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `zero book records full cover`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(0))
        assertEquals(1f, h.state.coverage, 1e-4f)
        assertFalse(h.state.needMore)
        assertEquals(1, h.stats.fullCoverCount)
        assertEquals(ShelfsconceMark.FULL_COVER, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(40))
        h.dispatch(ShelfsconceEvent.Reset)
        assertEquals(ShelfsconceStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(15))
        h.dispatch(ShelfsconceEvent.SetBook(40))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfsconceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：灯数等于下限 0 不钳制，回读灯数，不计 clamped。
    @Test
    fun `lamp equal lower bound clamps neither`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(0))
        assertEquals(0, h.state.spec.lampCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：书数等于上限 300 不钳制，回读书数，不计 clamped。
    @Test
    fun `book equal upper bound clamps neither`() {
        val h = ShelfsconceHost()
        h.dispatch(ShelfsconceEvent.SetLamp(1))
        h.dispatch(ShelfsconceEvent.SetBook(300))
        assertEquals(300, h.state.spec.bookCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
