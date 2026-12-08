package io.legado.app.core.host.readingperipteros

import io.legado.app.core.host.readingperipteros.ReadingperipterosEvent
import io.legado.app.core.host.readingperipteros.ReadingperipterosHost
import io.legado.app.core.host.readingperipteros.ReadingperipterosMark
import io.legado.app.core.host.readingperipteros.ReadingperipterosStage
import io.legado.app.core.host.readingperipteros.ReadingperipterosStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 周柱廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingperipterosHostTest {

    @Test
    fun `fresh host starts empty with zero airy and not draughty`() {
        val h = ReadingperipterosHost()
        assertEquals(ReadingperipterosStage.Empty, h.stage)
        assertEquals(0f, h.state.airy, 1e-6f)
        assertFalse(h.state.draughty)
    }

    @Test
    fun `full columns and widest walkway computes full airy`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(24))
        h.dispatch(ReadingperipterosEvent.SetWalkway(3000))
        assertEquals(1f, h.state.airy, 1e-6f)
        // 廊宽 3000 严格大于穿风阈值 2400，虽满幅通透仍落 Degraded，不保持 Ready。
        assertTrue(h.state.draughty)
        assertEquals(ReadingperipterosStage.Degraded, h.stage)
    }

    @Test
    fun `fewest columns and narrowest walkway computes low airy`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(4))
        h.dispatch(ReadingperipterosEvent.SetWalkway(800))
        assertEquals(0.2167f, h.state.airy, 1e-3f)
    }

    @Test
    fun `mid columns and mid walkway computes mid airy`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(1900))
        assertEquals(0.5667f, h.state.airy, 1e-3f)
    }

    @Test
    fun `walkway twenty five hundred marks draughty and counts`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(2500))
        assertTrue(h.state.draughty)
        assertEquals(1, h.stats.draughtyCount)
        assertEquals(ReadingperipterosMark.DRAUGHTY, h.lastMark)
        assertEquals(ReadingperipterosStage.Degraded, h.stage)
    }

    @Test
    fun `columns reset after draughty does not double count draughty`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(2500))
        assertEquals(1, h.stats.draughtyCount)
        // 柱数重设：穿风持续，计数不再增加。
        h.dispatch(ReadingperipterosEvent.SetColumns(10))
        assertEquals(1, h.stats.draughtyCount)
        assertTrue(h.state.draughty)
    }

    @Test
    fun `walkway twenty four hundred stays not draughty`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(2400))
        assertFalse(h.state.draughty)
        assertEquals(0, h.stats.draughtyCount)
    }

    @Test
    fun `columns below four clamps to four`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(3))
        assertEquals(4, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingperipterosMark.CLAMPED, h.lastMark)
        assertEquals(ReadingperipterosStage.Degraded, h.stage)
    }

    @Test
    fun `columns above twenty four clamps to twenty four`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(30))
        assertEquals(24, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `walkway below eight hundred clamps to eight hundred`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(500))
        assertEquals(800, h.state.spec.walkwayMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `walkway above three thousand clamps to three thousand`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(3600))
        assertEquals(3000, h.state.spec.walkwayMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting walkway before columns stays empty and rejected`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetWalkway(1900))
        assertEquals(ReadingperipterosStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingperipterosMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical columns is idempotent`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(1900))
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingperipterosMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical walkway is idempotent`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(1900))
        h.dispatch(ReadingperipterosEvent.SetWalkway(1900))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingperipterosMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(3))
        h.dispatch(ReadingperipterosEvent.SetWalkway(3600))
        h.dispatch(ReadingperipterosEvent.Reset)
        assertEquals(ReadingperipterosStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(30))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingperipterosStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柱数 + 设廊宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(12))
        h.dispatch(ReadingperipterosEvent.SetWalkway(1900))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅柱数 24、廊宽未设取 800，通透 = 24/24×0.5 + 800/3000×0.5 ≈ 0.6333，廊宽未超 2400 不穿风。
    @Test
    fun `columns only blends minimum walkway part`() {
        val h = ReadingperipterosHost()
        h.dispatch(ReadingperipterosEvent.SetColumns(24))
        assertEquals(0.6333f, h.state.airy, 1e-3f)
        assertFalse(h.state.draughty)
    }
}
