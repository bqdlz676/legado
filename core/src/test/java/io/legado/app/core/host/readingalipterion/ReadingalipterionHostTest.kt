package io.legado.app.core.host.readingalipterion

import io.legado.app.core.host.readingalipterion.ReadingalipterionEvent
import io.legado.app.core.host.readingalipterion.ReadingalipterionHost
import io.legado.app.core.host.readingalipterion.ReadingalipterionMark
import io.legado.app.core.host.readingalipterion.ReadingalipterionStage
import io.legado.app.core.host.readingalipterion.ReadingalipterionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 油浴室单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class ReadingalipterionHostTest {

    private fun host() = ReadingalipterionHost()

    @Test
    fun `fresh host starts empty with zero ease and not sticky`() {
        val h = host()
        assertEquals(ReadingalipterionStage.Empty, h.stage)
        assertEquals(0f, h.state.ease, 1e-4f)
        assertFalse(h.state.sticky)
        assertEquals(ReadingalipterionStats.Empty, h.stats)
    }

    @Test
    fun `set unguent only lands ready with temp term neutral`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        assertEquals(ReadingalipterionStage.Ready, h.stage)
        assertEquals(100, h.state.spec.unguentG)
        assertEquals(0, h.state.spec.roomTempC)
        assertFalse(h.state.sticky)
    }

    @Test
    fun `baseline full unguent and warm room computes full ease`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(200))
        h.dispatch(ReadingalipterionEvent.SetTemp(40))
        // 200/200×0.5 = 0.5；(40−10)/30×0.5 = 0.5；合计 1。
        assertEquals(1f, h.state.ease, 1e-4f)
        // 主件在该输入下触发降级判定落 Degraded（ReadingalipterionHost.kt L126），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingalipterionStage.Degraded, h.stage)
    }

    @Test
    fun `baseline zero unguent and cool room computes zero ease`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(0))
        h.dispatch(ReadingalipterionEvent.SetTemp(10))
        // 油膏项 0；(10−10)/30×0.5 = 0。
        assertEquals(0f, h.state.ease, 1e-4f)
    }

    @Test
    fun `baseline half unguent and mid room computes half ease`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(25))
        // 100/200×0.5 = 0.25；(25−10)/30×0.5 = 0.25；合计 0.5。
        assertEquals(0.5f, h.state.ease, 1e-4f)
    }

    @Test
    fun `unguent below lower bound clamps to zero`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(-20))
        assertEquals(0, h.state.spec.unguentG)
        assertEquals(ReadingalipterionStage.Degraded, h.stage)
        assertEquals(ReadingalipterionMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `unguent above upper bound clamps to two hundred`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(300))
        assertEquals(200, h.state.spec.unguentG)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp below lower bound clamps to ten`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(4))
        assertEquals(10, h.state.spec.roomTempC)
        assertEquals(ReadingalipterionStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp above upper bound clamps to forty`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(55))
        assertEquals(40, h.state.spec.roomTempC)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `hot room marks sticky and counts`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(33))
        // 33 > 32，黏滞。
        assertTrue(h.state.sticky)
        assertEquals(ReadingalipterionStage.Degraded, h.stage)
        assertEquals(ReadingalipterionMark.STICKY, h.lastMark)
        assertEquals(1, h.stats.stickyCount)
    }

    @Test
    fun `temp at thirty two stays not sticky`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(32))
        // 32 不满足严格大于 32。
        assertFalse(h.state.sticky)
        assertEquals(ReadingalipterionStage.Ready, h.stage)
        assertEquals(0, h.stats.stickyCount)
    }

    @Test
    fun `repeat same unguent is idempotent without success count`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(ReadingalipterionMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same temp is idempotent`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(25))
        h.dispatch(ReadingalipterionEvent.SetTemp(25))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `temp before unguent rejected and stays empty`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetTemp(25))
        assertEquals(ReadingalipterionStage.Empty, h.stage)
        assertEquals(ReadingalipterionMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.roomTempC)
    }

    @Test
    fun `reset returns to empty keeping accumulated stats`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(25))
        h.dispatch(ReadingalipterionEvent.Reset)
        assertEquals(ReadingalipterionStage.Empty, h.stage)
        assertEquals(0, h.state.spec.unguentG)
        assertEquals(0, h.state.spec.roomTempC)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot exposes stable keys and empty baseline all zero`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        val snapshot = h.stats.snapshot()
        assertTrue(snapshot.containsKey("eventTotal"))
        assertTrue(snapshot.containsKey("clampedCount"))
        assertTrue(snapshot.containsKey("stickyCount"))
        assertTrue(snapshot.containsKey("idempotentCount"))
        assertTrue(snapshot.containsKey("successCount"))
        val emptySnap = ReadingalipterionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `unguent only ease keeps unguent term`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        assertEquals(0.25f, h.state.ease, 1e-4f)
        assertFalse(h.state.sticky)
    }

    @Test
    fun `sticky counted once when unguent re-dispatched after hot room`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(33))
        h.dispatch(ReadingalipterionEvent.SetUnguent(120))
        assertTrue(h.state.sticky)
        assertEquals(1, h.stats.stickyCount)
    }

    @Test
    fun `sticky flips off when temp cooled`() {
        val h = host()
        h.dispatch(ReadingalipterionEvent.SetUnguent(100))
        h.dispatch(ReadingalipterionEvent.SetTemp(33))
        assertTrue(h.state.sticky)
        h.dispatch(ReadingalipterionEvent.SetTemp(25))
        assertFalse(h.state.sticky)
        assertEquals(1, h.stats.stickyCount)
        assertEquals(ReadingalipterionStage.Degraded, h.stage)
    }
}
