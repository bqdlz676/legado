package io.legado.app.core.host.readingtabularium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读档案库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingtabulariumHostTest {

    @Test
    fun `fresh host starts empty with zero rate and no backlog`() {
        val h = ReadingtabulariumHost()
        assertEquals(ReadingtabulariumStage.Empty, h.stage)
        assertEquals(0f, h.state.lookupRate, 1e-4f)
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `set columns seeds condition and lands ready without backlog`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        assertEquals(ReadingtabulariumStage.Ready, h.stage)
        assertEquals(20, h.state.spec.cabinetColumnCount)
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `standard columns and tags compute half rate without backlog`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        h.dispatch(ReadingtabulariumEvent.SetTags(2000))
        // 20/40×0.3 + 2000/4000×0.7 = 0.15 + 0.35 = 0.5；2000/20 = 100 ≥ 40，不积压。
        assertEquals(0.5f, h.state.lookupRate, 1e-4f)
        assertFalse(h.state.backlogged)
        assertEquals(ReadingtabulariumStage.Ready, h.stage)
    }

    @Test
    fun `columns below two clamp to two and above forty clamp to forty`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(1))
        assertEquals(2, h.state.spec.cabinetColumnCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingtabulariumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingtabulariumStage.Degraded, h.stage)
        h.dispatch(ReadingtabulariumEvent.SetColumns(60))
        assertEquals(40, h.state.spec.cabinetColumnCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low tags clamp to ten and high tags clamp to four thousand`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        h.dispatch(ReadingtabulariumEvent.SetTags(3))
        assertEquals(10, h.state.spec.tagCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingtabulariumEvent.SetTags(9000))
        assertEquals(4000, h.state.spec.tagCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `tags per column below forty marks backlogged and degrades`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(10))
        h.dispatch(ReadingtabulariumEvent.SetTags(300))
        // 300/10 = 30 < 40，判积压。
        assertTrue(h.state.backlogged)
        assertEquals(1, h.stats.backloggedCount)
        assertEquals(ReadingtabulariumMark.BACKLOGGED, h.lastMark)
        assertEquals(ReadingtabulariumStage.Degraded, h.stage)
    }

    @Test
    fun `columns reset after backlog does not double count backlogged`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(10))
        h.dispatch(ReadingtabulariumEvent.SetTags(300))
        assertEquals(1, h.stats.backloggedCount)
        // 柜列重设：积压持续，计数不再增加。
        h.dispatch(ReadingtabulariumEvent.SetColumns(12))
        assertEquals(1, h.stats.backloggedCount)
        assertTrue(h.state.backlogged)
    }

    @Test
    fun `tags per column exactly forty does not backlog`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(10))
        h.dispatch(ReadingtabulariumEvent.SetTags(400))
        // 400/10 = 40，等于阈值不判积压。
        assertFalse(h.state.backlogged)
        assertEquals(ReadingtabulariumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max columns and tags yield full rate`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(40))
        h.dispatch(ReadingtabulariumEvent.SetTags(4000))
        assertEquals(1f, h.state.lookupRate, 1e-4f)
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `min columns and tags yield low rate`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(2))
        h.dispatch(ReadingtabulariumEvent.SetTags(10))
        // 2/40×0.3 + 10/4000×0.7 = 0.015 + 0.00175 = 0.01675。
        assertEquals(0.01675f, h.state.lookupRate, 1e-4f)
    }

    @Test
    fun `repeating same columns and tags is idempotent`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        h.dispatch(ReadingtabulariumEvent.SetTags(2000))
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        h.dispatch(ReadingtabulariumEvent.SetTags(2000))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingtabulariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.lookupRate, 1e-4f)
    }

    @Test
    fun `set tags before columns is rejected and stays empty`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetTags(2000))
        assertEquals(ReadingtabulariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingtabulariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        h.dispatch(ReadingtabulariumEvent.SetTags(2000))
        h.dispatch(ReadingtabulariumEvent.Reset)
        assertEquals(ReadingtabulariumStage.Empty, h.stage)
        assertEquals(0f, h.state.lookupRate, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `clamped columns do not falsely report backlog on empty tags`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(1))
        assertFalse(h.state.backlogged)
        assertEquals(0, h.stats.backloggedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(1))
        h.dispatch(ReadingtabulariumEvent.SetColumns(1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingtabulariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柜列 + 设检索牌两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        h.dispatch(ReadingtabulariumEvent.SetTags(2000))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位柜列 20、检索牌未设取 0，速率 = 20/40×0.3 + 0/4000×0.7 = 0.15；检索牌未设前不判积压。
    @Test
    fun `columns only blends zero tag part`() {
        val h = ReadingtabulariumHost()
        h.dispatch(ReadingtabulariumEvent.SetColumns(20))
        assertEquals(0.15f, h.state.lookupRate, 1e-4f)
        assertFalse(h.state.backlogged)
    }
}
