package io.legado.app.core.host.readinglibrarium3

import io.legado.app.core.host.readinglibrarium3.Readinglibrarium3Event
import io.legado.app.core.host.readinglibrarium3.ReadingLibrarium3Host
import io.legado.app.core.host.readinglibrarium3.Readinglibrarium3Mark
import io.legado.app.core.host.readinglibrarium3.Readinglibrarium3Stage
import io.legado.app.core.host.readinglibrarium3.ReadingLibrarium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书斋状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingLibrarium3HostTest {

    @Test
    fun `fresh host starts empty with zero study and not crammed`() {
        val h = ReadingLibrarium3Host()
        assertEquals(Readinglibrarium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.study, 1e-6f)
        assertFalse(h.state.crammed)
    }

    @Test
    fun `set cases lands ready with configured cases`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        assertEquals(Readinglibrarium3Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.cases)
    }

    @Test
    fun `full cases and full table computes full study`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(12))
        h.dispatch(Readinglibrarium3Event.SetTable(2600))
        assertEquals(1f, h.state.study, 1e-6f)
        assertEquals(Readinglibrarium3Stage.Ready, h.stage)
    }

    @Test
    fun `minimum cases and minimum table compute low study`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(2))
        h.dispatch(Readinglibrarium3Event.SetTable(700))
        assertEquals(0.2282f, h.state.study, 1e-3f)
    }

    @Test
    fun `mid values compute mid study`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        h.dispatch(Readinglibrarium3Event.SetTable(1600))
        assertEquals(0.5692f, h.state.study, 1e-3f)
    }

    @Test
    fun `cases below two and above twelve both clamp`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(1))
        assertEquals(2, h.state.spec.cases)
        h.dispatch(Readinglibrarium3Event.SetCases(20))
        assertEquals(12, h.state.spec.cases)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readinglibrarium3Stage.Degraded, h.stage)
    }

    @Test
    fun `table below seven hundred and above twenty six hundred both clamp`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        h.dispatch(Readinglibrarium3Event.SetTable(500))
        assertEquals(700, h.state.spec.tableMm)
        h.dispatch(Readinglibrarium3Event.SetTable(3000))
        assertEquals(2600, h.state.spec.tableMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow table marks crammed and counts`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        h.dispatch(Readinglibrarium3Event.SetTable(900))
        assertTrue(h.state.crammed)
        assertEquals(1, h.stats.crammedCount)
        assertEquals(Readinglibrarium3Stage.Degraded, h.stage)
        assertEquals(Readinglibrarium3Mark.CRAMMED, h.lastMark)
    }

    @Test
    fun `table at one thousand stays not crammed`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        h.dispatch(Readinglibrarium3Event.SetTable(1000))
        assertFalse(h.state.crammed)
        assertEquals(0, h.stats.crammedCount)
    }

    @Test
    fun `repeated same cases is idempotent and state unchanged`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        val before = h.state.study
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readinglibrarium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.study, 1e-6f)
        assertEquals(6, h.state.spec.cases)
    }

    @Test
    fun `repeated same table is idempotent`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        h.dispatch(Readinglibrarium3Event.SetTable(1600))
        h.dispatch(Readinglibrarium3Event.SetTable(1600))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1600, h.state.spec.tableMm)
    }

    @Test
    fun `table before cases is rejected and stays empty`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetTable(1600))
        assertEquals(Readinglibrarium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readinglibrarium3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.tableMm)
    }

    @Test
    fun `crammed is not judged before table setter succeeds`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        assertFalse(h.state.crammed)
        assertEquals(0, h.stats.crammedCount)
    }

    @Test
    fun `idempotent repeat does not increment success count`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        val successBefore = h.stats.successCount
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        assertEquals(successBefore, h.stats.successCount)
    }

    @Test
    fun `rejected event still counts toward event total`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetTable(1600))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(1))
        h.dispatch(Readinglibrarium3Event.SetTable(500))
        h.dispatch(Readinglibrarium3Event.Reset)
        assertEquals(Readinglibrarium3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.cases)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingLibrarium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设书柜 + 设案面宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(6))
        h.dispatch(Readinglibrarium3Event.SetTable(1600))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满书柜 12、案面宽未设取 0，研读感 = 12/12×0.4 + 0/2600×0.6 = 0.4，未设案面宽不判拥挤。
    @Test
    fun `cases only blends zero table part`() {
        val h = ReadingLibrarium3Host()
        h.dispatch(Readinglibrarium3Event.SetCases(12))
        assertEquals(0.4f, h.state.study, 1e-6f)
        assertFalse(h.state.crammed)
    }
}
