package io.legado.app.core.host.shelfplaque

import io.legado.app.core.host.shelfplaque.PlaqueSpec
import io.legado.app.core.host.shelfplaque.ShelfplaqueEvent
import io.legado.app.core.host.shelfplaque.ShelfplaqueMark
import io.legado.app.core.host.shelfplaque.ShelfplaqueStage
import io.legado.app.core.host.shelfplaque.ShelfplaqueHost
import io.legado.app.core.host.shelfplaque.ShelfplaqueStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架铭牌状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfplaqueHostTest {

    @Test
    fun `fresh host starts empty with zero stats`() {
        val h = ShelfplaqueHost()
        assertEquals(ShelfplaqueStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `plain group lands ready with width sixty four plus eight`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "小说", bookCount = 10))))
        assertEquals(ShelfplaqueStage.Ready, h.stage)
        assertEquals(72f, h.state.plateWidthDp, 1e-4f)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `blank group name is dropped and stays empty`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "   ", bookCount = 5))))
        assertEquals(ShelfplaqueStage.Empty, h.stage)
        assertEquals(1, h.stats.droppedCount)
        assertEquals(ShelfplaqueMark.DROPPED, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `negative book count clamps to zero and counts clamped`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "散文", bookCount = -4))))
        assertEquals(0, h.state.spec.bookCount)
        assertEquals(64f, h.state.plateWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfplaqueStage.Degraded, h.stage)
    }

    @Test
    fun `book count above five hundred clamps to five hundred`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "合集", bookCount = 999))))
        assertEquals(500, h.state.spec.bookCount)
        assertEquals(184f, h.state.plateWidthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `name longer than eight chars overflows and keeps first eight`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "先秦两汉魏晋南北朝文选", bookCount = 12))))
        assertTrue(h.state.overflow)
        assertEquals(8, h.state.spec.group.length)
        assertEquals(1, h.stats.truncatedCount)
        assertEquals(ShelfplaqueMark.TRUNCATED, h.lastMark)
    }

    @Test
    fun `duplicate group keeps the larger book count and counts deduped`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(
            PlaqueSpec(group = "古典", bookCount = 7),
            PlaqueSpec(group = "古典", bookCount = 21),
        )))
        assertEquals(21, h.state.spec.bookCount)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(ShelfplaqueStage.Degraded, h.stage)
    }

    @Test
    fun `duplicate group with smaller second entry keeps first count`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(
            PlaqueSpec(group = "笔记", bookCount = 30),
            PlaqueSpec(group = "笔记", bookCount = 3),
        )))
        assertEquals(30, h.state.spec.bookCount)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `mixed batch accumulates every counter and degrades`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(
            PlaqueSpec(group = "", bookCount = 2),
            PlaqueSpec(group = "诗", bookCount = 600),
            PlaqueSpec(group = "楚辞离骚九歌九章", bookCount = 9),
            PlaqueSpec(group = "诗", bookCount = 18),
        )))
        assertEquals(1, h.stats.droppedCount)
        assertEquals(1, h.stats.clampedCount)
        // 组名「楚辞离骚九歌九章」恰 8 字，不大于 8，不记 truncated。
        assertEquals(0, h.stats.truncatedCount)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(ShelfplaqueStage.Degraded, h.stage)
    }

    @Test
    fun `zero book count yields lower bound width sixty four`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "空架", bookCount = 0))))
        assertEquals(64f, h.state.plateWidthDp, 1e-4f)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "小说", bookCount = 10))))
        h.dispatch(ShelfplaqueEvent.Reset)
        assertEquals(ShelfplaqueStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "小说", bookCount = 600))))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfplaqueStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `blank only batch is empty without rejection`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(emptyList()))
        assertEquals(ShelfplaqueStage.Empty, h.stage)
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    // 主路径：书数等于下限 0 不钳制，牌宽取下限 64dp，不计 clamped。
    @Test
    fun `book count equal lower bound clamps neither`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "空架", bookCount = 0))))
        assertEquals(0, h.state.spec.bookCount)
        assertEquals(64f, h.state.plateWidthDp, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：书数等于上限 500 不钳制，牌宽取上限 184dp，不计 clamped。
    @Test
    fun `book count equal upper bound clamps neither`() {
        val h = ShelfplaqueHost()
        h.dispatch(ShelfplaqueEvent.DataReady(listOf(PlaqueSpec(group = "满架", bookCount = 500))))
        assertEquals(500, h.state.spec.bookCount)
        assertEquals(184f, h.state.plateWidthDp, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
