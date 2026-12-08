package io.legado.app.core.host.shelfblank

import io.legado.app.core.host.shelfblank.BlankMark
import io.legado.app.core.host.shelfblank.BlankScene
import io.legado.app.core.host.shelfblank.BlankStage
import io.legado.app.core.host.shelfblank.ShelfblankEvent
import io.legado.app.core.host.shelfblank.ShelfblankHost
import io.legado.app.core.host.shelfblank.ShelfblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架空态装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfblankHostTest {

    private fun host() = ShelfblankHost()

    @Test
    fun `initial state empty`() {
        val h = host()
        assertEquals(BlankScene.NONE, h.state.sheet.scene)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `no book scene copy and actions`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 0, groupCount = 0, resultCount = 0, queryLength = 0))
        assertEquals(BlankScene.NO_BOOK, h.state.sheet.scene)
        assertEquals(ShelfblankHost.TITLE_NO_BOOK, h.state.sheet.titleKey)
        assertEquals(ShelfblankHost.ILLUSTRATION_NO_BOOK, h.state.sheet.illustrationKey)
        assertEquals(ShelfblankHost.ACTIONS_NO_BOOK, h.state.sheet.actionKeys)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.assembledCount)
    }

    @Test
    fun `no group scene copy and actions`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 3, groupCount = 0, resultCount = 0, queryLength = 0))
        assertEquals(BlankScene.NO_GROUP, h.state.sheet.scene)
        assertEquals(ShelfblankHost.TITLE_NO_GROUP, h.state.sheet.titleKey)
        assertEquals(ShelfblankHost.ACTIONS_NO_GROUP, h.state.sheet.actionKeys)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `search no result scene copy and actions`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 3, groupCount = 2, resultCount = 0, queryLength = 4))
        assertEquals(BlankScene.SEARCH_NO_RESULT, h.state.sheet.scene)
        assertEquals(ShelfblankHost.TITLE_SEARCH_NO_RESULT, h.state.sheet.titleKey)
        assertEquals(ShelfblankHost.ACTIONS_SEARCH_NO_RESULT, h.state.sheet.actionKeys)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `none when every count present`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 3, groupCount = 2, resultCount = 3, queryLength = 4))
        assertEquals(BlankScene.NONE, h.state.sheet.scene)
        assertEquals(BlankMark.NONE, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.noneCount)
    }

    @Test
    fun `no book takes priority over no group`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 0, groupCount = 0, resultCount = 0, queryLength = 0))
        assertEquals(BlankScene.NO_BOOK, h.state.sheet.scene)
    }

    @Test
    fun `no book action keys are import then discover`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 0, groupCount = 0, resultCount = 0, queryLength = 0))
        assertEquals(listOf("action.import", "action.discover"), h.state.sheet.actionKeys)
    }

    @Test
    fun `no group action key is create group`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 2, groupCount = 0, resultCount = 2, queryLength = 0))
        assertEquals(listOf("action.create_group"), h.state.sheet.actionKeys)
    }

    @Test
    fun `search action keys are clear query then search other`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 2, groupCount = 2, resultCount = 0, queryLength = 5))
        assertEquals(listOf("action.clear_query", "action.search_other"), h.state.sheet.actionKeys)
    }

    @Test
    fun `negative book count invalid failed`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = -1, groupCount = 2, resultCount = 2, queryLength = 0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `negative query length invalid failed`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 2, groupCount = 2, resultCount = 0, queryLength = -3))
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `empty query zero result degrades fallback`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 2, groupCount = 2, resultCount = 0, queryLength = 0))
        assertEquals(BlankScene.SEARCH_NO_RESULT, h.state.sheet.scene)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `reset restores none state`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 0, groupCount = 0, resultCount = 0, queryLength = 0))
        h.dispatch(ShelfblankEvent.Reset)
        assertEquals(BlankScene.NONE, h.state.sheet.scene)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot and empty stats`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 0, groupCount = 0, resultCount = 0, queryLength = 0))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = ShelfblankStats.Empty
        assertEquals(0, empty.eventTotal)
        assertTrue(empty.snapshot().values.all { it == 0 })
    }

    // 边界：负分组数落 Failed，计 invalid。
    @Test
    fun `negative group count invalid failed`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 2, groupCount = -1, resultCount = 2, queryLength = 0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    // 主路径：NONE 场景即便空查询也不计兜底，只记 none。
    @Test
    fun `none scene with empty query does not count fallback`() {
        val h = host()
        h.dispatch(ShelfblankEvent.Assemble(bookCount = 3, groupCount = 2, resultCount = 3, queryLength = 0))
        assertEquals(BlankScene.NONE, h.state.sheet.scene)
        assertEquals(0, h.stats.fallbackCount)
        assertEquals(1, h.stats.noneCount)
    }
}
