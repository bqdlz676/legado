package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB36 书架滚动锚点状态机单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：存锚点与覆盖旧存、同位置幂等、恢复命中、越界钳回、数据变短比例钳回、
 * 回顶清锚点与落地、空书架 / 负偏移 / 负索引 / 保存越界 / 无锚点恢复五条拒绝分支、
 * 落地确认回已存态、钳回原因与原值留痕、比例换算截断末位、拒绝态不污染后续归约。
 */
class ScrollAnchorKeeperTest {

    private fun accepted(result: AnchorKeeperResult): ScrollAnchorState {
        assertTrue("事件应被接受：$result", result is AnchorKeeperResult.Accepted)
        return (result as AnchorKeeperResult.Accepted).state
    }

    private fun rejected(
        result: AnchorKeeperResult,
        reason: AnchorRejectReason,
    ): ScrollAnchorState {
        assertTrue("事件应被拒绝：$result", result is AnchorKeeperResult.Rejected)
        val rejected = result as AnchorKeeperResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.state
    }

    private fun save(
        state: ScrollAnchorState,
        index: Int,
        offset: Int,
        count: Int,
        now: Long = 1000L,
    ): ScrollAnchorState = accepted(
        ScrollAnchorKeeper.reduce(
            state,
            ScrollAnchorEvent.Save(index, offset, count, now),
        ),
    )

    private fun restore(state: ScrollAnchorState, count: Int): ScrollAnchorState =
        accepted(ScrollAnchorKeeper.reduce(state, ScrollAnchorEvent.Restore(count)))

    private fun anchorOf(state: ScrollAnchorState): ScrollAnchor = when (state) {
        is ScrollAnchorState.Saved -> state.anchor
        is ScrollAnchorState.Restoring -> state.anchor
        is ScrollAnchorState.RestoredClamped -> state.anchor
        else -> error("当前态不持锚点：$state")
    }

    // ─────────────────────────── 初始态与保存 ───────────────────────────

    @Test
    fun `initial state is no anchor`() {
        val state = ScrollAnchorState.Initial
        assertTrue(state is ScrollAnchorState.NoAnchor)
    }

    @Test
    fun `save valid anchor transitions to saved and keeps fields`() {
        val state = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)

        assertTrue(state is ScrollAnchorState.Saved)
        val saved = state as ScrollAnchorState.Saved
        assertEquals(3, saved.anchor.firstVisibleIndex)
        assertEquals(24, saved.anchor.offsetPixels)
        assertEquals(1000L, saved.anchor.savedAtMillis)
        assertEquals(10, saved.itemCountAtSave)
    }

    @Test
    fun `second save overwrites previous anchor`() {
        var state: ScrollAnchorState = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        state = save(state, index = 7, offset = 5, count = 12, now = 2000L)

        val anchor = anchorOf(state)
        assertEquals(7, anchor.firstVisibleIndex)
        assertEquals(5, anchor.offsetPixels)
        assertEquals(2000L, anchor.savedAtMillis)
        assertEquals(12, (state as ScrollAnchorState.Saved).itemCountAtSave)
    }

    @Test
    fun `save same position twice is idempotent`() {
        val first = save(ScrollAnchorState.Initial, index = 4, offset = 18, count = 10)
        val second = save(first, index = 4, offset = 18, count = 10, now = 3000L)

        assertTrue(second is ScrollAnchorState.Saved)
        assertEquals(first, second)
        assertEquals(18, anchorOf(second).offsetPixels)
    }

    // ─────────────────────────── 保存拒绝分支 ───────────────────────────

    @Test
    fun `save on empty shelf rejected empty shelf`() {
        val result = ScrollAnchorKeeper.reduce(
            ScrollAnchorState.Initial,
            ScrollAnchorEvent.Save(firstVisibleIndex = 0, offsetPixels = 0, itemCount = 0, savedAtMillis = 1000L),
        )
        val state = rejected(result, AnchorRejectReason.EMPTY_SHELF)
        assertTrue(state is ScrollAnchorState.NoAnchor)
    }

    @Test
    fun `save with negative offset rejected`() {
        val result = ScrollAnchorKeeper.reduce(
            ScrollAnchorState.Initial,
            ScrollAnchorEvent.Save(firstVisibleIndex = 1, offsetPixels = -1, itemCount = 8, savedAtMillis = 1000L),
        )
        val state = rejected(result, AnchorRejectReason.NEGATIVE_OFFSET)
        assertTrue(state is ScrollAnchorState.NoAnchor)
    }

    @Test
    fun `save with negative index rejected`() {
        val result = ScrollAnchorKeeper.reduce(
            ScrollAnchorState.Initial,
            ScrollAnchorEvent.Save(firstVisibleIndex = -2, offsetPixels = 0, itemCount = 8, savedAtMillis = 1000L),
        )
        rejected(result, AnchorRejectReason.NEGATIVE_INDEX)
    }

    @Test
    fun `save with index after end rejected on save`() {
        val result = ScrollAnchorKeeper.reduce(
            ScrollAnchorState.Initial,
            ScrollAnchorEvent.Save(firstVisibleIndex = 8, offsetPixels = 0, itemCount = 8, savedAtMillis = 1000L),
        )
        rejected(result, AnchorRejectReason.INDEX_AFTER_END_ON_SAVE)
    }

    @Test
    fun `rejected save keeps prior anchor unchanged`() {
        val prior = save(ScrollAnchorState.Initial, index = 2, offset = 9, count = 8)
        val result = ScrollAnchorKeeper.reduce(
            prior,
            ScrollAnchorEvent.Save(firstVisibleIndex = 20, offsetPixels = 0, itemCount = 8, savedAtMillis = 4000L),
        )
        val state = rejected(result, AnchorRejectReason.INDEX_AFTER_END_ON_SAVE)
        assertEquals(prior, state)
        assertEquals(2, anchorOf(state).firstVisibleIndex)
    }

    // ─────────────────────────── 恢复命中与钳回 ───────────────────────────

    @Test
    fun `restore hit within bounds enters restoring and keeps anchor`() {
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val state = restore(saved, count = 10)

        assertTrue(state is ScrollAnchorState.Restoring)
        val anchor = anchorOf(state)
        assertEquals(3, anchor.firstVisibleIndex)
        assertEquals(24, anchor.offsetPixels)
    }

    @Test
    fun `restore index after end clamps to last with index-after-end reason`() {
        val saved = save(ScrollAnchorState.Initial, index = 9, offset = 30, count = 10)
        val state = restore(saved, count = 6)

        assertTrue(state is ScrollAnchorState.RestoredClamped)
        val clamped = state as ScrollAnchorState.RestoredClamped
        assertEquals(AnchorClampReason.INDEX_AFTER_END, clamped.reason)
        assertEquals(5, clamped.anchor.firstVisibleIndex)
        assertEquals(30, clamped.anchor.offsetPixels)
        assertEquals(9, clamped.original.firstVisibleIndex)
    }

    @Test
    fun `restore after items shrank scales proportionally and marks shrink reason`() {
        val saved = save(ScrollAnchorState.Initial, index = 50, offset = 12, count = 100)
        val state = restore(saved, count = 50)

        assertTrue(state is ScrollAnchorState.RestoredClamped)
        val clamped = state as ScrollAnchorState.RestoredClamped
        assertEquals(AnchorClampReason.ITEMS_SHRANK, clamped.reason)
        assertEquals(25, clamped.anchor.firstVisibleIndex)
        assertEquals(12, clamped.anchor.offsetPixels)
        assertEquals(50, clamped.original.firstVisibleIndex)
    }

    @Test
    fun `proportional clamp still beyond end truncates to last`() {
        val saved = save(ScrollAnchorState.Initial, index = 9, offset = 4, count = 10)
        val state = restore(saved, count = 3)

        val clamped = state as ScrollAnchorState.RestoredClamped
        assertEquals(AnchorClampReason.ITEMS_SHRANK, clamped.reason)
        assertEquals(2, clamped.anchor.firstVisibleIndex)
    }

    @Test
    fun `clamped state carries reason and leaves original trace`() {
        val saved = save(ScrollAnchorState.Initial, index = 7, offset = 16, count = 10)
        val state = restore(saved, count = 4)

        val clamped = state as ScrollAnchorState.RestoredClamped
        assertEquals(AnchorClampReason.INDEX_AFTER_END, clamped.reason)
        assertEquals(3, clamped.anchor.firstVisibleIndex)
        assertEquals(7, clamped.original.firstVisibleIndex)
        assertEquals(16, clamped.original.offsetPixels)
    }

    @Test
    fun `confirm restore returns restoring to saved keeping anchor`() {
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val restoring = restore(saved, count = 10)
        val state = accepted(
            ScrollAnchorKeeper.reduce(restoring, ScrollAnchorEvent.RestoreConfirmed),
        )

        assertTrue(state is ScrollAnchorState.Saved)
        assertEquals(3, anchorOf(state).firstVisibleIndex)
    }

    @Test
    fun `confirmed clamped restore keeps clamped anchor in saved`() {
        val saved = save(ScrollAnchorState.Initial, index = 9, offset = 30, count = 10)
        val clamped = restore(saved, count = 6)
        val state = accepted(
            ScrollAnchorKeeper.reduce(clamped, ScrollAnchorEvent.RestoreConfirmed),
        )

        val out = state as ScrollAnchorState.Saved
        assertEquals(5, out.anchor.firstVisibleIndex)
        assertEquals(30, out.anchor.offsetPixels)
    }

    @Test
    fun `after confirmed restore saving again updates anchor`() {
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val restoring = restore(saved, count = 10)
        val confirmed = accepted(
            ScrollAnchorKeeper.reduce(restoring, ScrollAnchorEvent.RestoreConfirmed),
        )
        val reSaved = save(confirmed, index = 1, offset = 7, count = 9, now = 5000L)

        assertEquals(1, anchorOf(reSaved).firstVisibleIndex)
        assertEquals(7, anchorOf(reSaved).offsetPixels)
    }

    // ─────────────────────────── 恢复拒绝分支 ───────────────────────────

    @Test
    fun `restore with no anchor rejected no anchor to restore`() {
        val result = ScrollAnchorKeeper.reduce(
            ScrollAnchorState.Initial,
            ScrollAnchorEvent.Restore(itemCount = 5),
        )
        rejected(result, AnchorRejectReason.NO_ANCHOR_TO_RESTORE)
    }

    @Test
    fun `restore on empty shelf rejected empty shelf`() {
        val saved = save(ScrollAnchorState.Initial, index = 2, offset = 9, count = 10)
        val result = ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.Restore(itemCount = 0))
        val state = rejected(result, AnchorRejectReason.EMPTY_SHELF)
        assertEquals(saved, state)
    }

    // ─────────────────────────── 回顶 ───────────────────────────

    @Test
    fun `scroll to top clears anchor and enters topping`() {
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val state = accepted(
            ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.ScrollToTop),
        )

        assertTrue(state is ScrollAnchorState.Topping)
        assertFalse(state is ScrollAnchorState.Saved)
    }

    @Test
    fun `top reached settles no anchor and repeated top reached is idempotent`() {
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val topping = accepted(ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.ScrollToTop))
        val reached = accepted(ScrollAnchorKeeper.reduce(topping, ScrollAnchorEvent.TopReached))
        val again = accepted(ScrollAnchorKeeper.reduce(reached, ScrollAnchorEvent.TopReached))

        assertTrue(reached is ScrollAnchorState.NoAnchor)
        assertEquals(reached, again)
    }

    @Test
    fun `after top reached old anchor cannot be restored`() {
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val topping = accepted(ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.ScrollToTop))
        val reached = accepted(ScrollAnchorKeeper.reduce(topping, ScrollAnchorEvent.TopReached))

        val result = ScrollAnchorKeeper.reduce(reached, ScrollAnchorEvent.Restore(itemCount = 10))
        rejected(result, AnchorRejectReason.NO_ANCHOR_TO_RESTORE)
    }

    @Test
    fun `second scroll to top stays topping without reviving anchor`() {
        val saved = save(ScrollAnchorState.Initial, index = 3, offset = 24, count = 10)
        val topping = accepted(ScrollAnchorKeeper.reduce(saved, ScrollAnchorEvent.ScrollToTop))
        val again = accepted(ScrollAnchorKeeper.reduce(topping, ScrollAnchorEvent.ScrollToTop))

        assertTrue(again is ScrollAnchorState.Topping)
    }

    // ─────────────────────────── 序列归约 ───────────────────────────

    @Test
    fun `empty event sequence returns initial`() {
        val state = ScrollAnchorKeeper.reduceAll(ScrollAnchorState.Initial, emptyList())
        assertTrue(state is ScrollAnchorState.NoAnchor)
    }

    @Test
    fun `rejected event does not poison later save`() {
        val events = listOf(
            ScrollAnchorEvent.Save(firstVisibleIndex = -1, offsetPixels = 0, itemCount = 8, savedAtMillis = 1L),
            ScrollAnchorEvent.Save(firstVisibleIndex = 2, offsetPixels = 5, itemCount = 8, savedAtMillis = 2L),
        )
        val state = ScrollAnchorKeeper.reduceAll(ScrollAnchorState.Initial, events)

        assertTrue(state is ScrollAnchorState.Saved)
        assertEquals(2, anchorOf(state).firstVisibleIndex)
    }
}
