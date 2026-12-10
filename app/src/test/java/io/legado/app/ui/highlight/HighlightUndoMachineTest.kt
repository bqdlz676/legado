package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮删除撤销 / 重做栈状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单条删除入栈 / 批量删除合并一条 / 栈满淘汰最旧并回报条数 / 撤销弹栈到重做栈 /
 * 重做回压撤销栈 / 新删除清空重做栈 / 空链路态 / 空条目拒绝 / 栈深 0 与负数拒绝 /
 * 批量超上限拒绝 / 撤销重做交替 / 同输入幂等 / 过期淘汰 / 两书条目互不串 /
 * 确定序与不依赖 hash 序 / 事件序稳定 / 畸形条目拒绝 / 撤销到底进入仅重做态。
 * 断言落到具体栈深、栈顶记录、条目归属、原因码与淘汰条数。
 */
class HighlightUndoMachineTest {

    // ---------- 入栈主路径 ----------

    @Test
    fun `single deletion pushes one record onto undo stack`() {
        val state = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = listOf(entry(id = "h1", deletedAt = 1000L)),
            now = 1000L,
        ).state

        assertTrue(state is HighlightUndoState.Undoable)
        val undoable = state as HighlightUndoState.Undoable
        assertEquals(1, undoable.depth)
        assertEquals(1, undoable.latest.size)
        assertEquals("h1", undoable.latest.entries[0].highlightId)
        assertTrue(undoable.redoStack.isEmpty())
    }

    @Test
    fun `bulk deletion merges into one undo record`() {
        val bulk = listOf(
            entry(id = "b1", deletedAt = 1000L),
            entry(id = "b2", deletedAt = 1000L),
            entry(id = "b3", deletedAt = 1000L),
        )

        val result = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = bulk,
            now = 1000L,
        )

        val undoable = result.state as HighlightUndoState.Undoable
        assertEquals(1, undoable.depth)
        assertEquals(3, undoable.latest.size)
        assertEquals(listOf("b1", "b2", "b3"), undoable.latest.entries.map { it.highlightId })
        assertEquals(0, result.evictedDepth)
        assertEquals(0, result.evictedExpired)
    }

    // ---------- 栈满淘汰 ----------

    @Test
    fun `stack full evicts oldest records and reports evicted count`() {
        val limit = 3
        var state: HighlightUndoState = HighlightUndoMachine.initial()
        repeat(5) { index ->
            val at = 1000L + index
            state = HighlightUndoMachine.delete(
                state = state,
                entries = listOf(entry(id = "h${index + 1}", deletedAt = at)),
                now = at,
                depthLimit = limit,
            ).state
        }

        val undoable = state as HighlightUndoState.Undoable
        assertEquals(limit, undoable.depth)
        assertEquals(listOf("h3", "h4", "h5"), undoable.undoStack.map { it.latestId() })
        assertEquals("h5", undoable.latest.latestId())
    }

    @Test
    fun `eviction count reported when depth over limit`() {
        var state: HighlightUndoState = HighlightUndoMachine.initial()
        var last: UndoMachineResult? = null
        repeat(4) { index ->
            val at = 1000L + index
            last = HighlightUndoMachine.delete(
                state = state,
                entries = listOf(entry(id = "h${index + 1}", deletedAt = at)),
                now = at,
                depthLimit = 2,
            )
            state = last!!.state
        }

        assertEquals(1, last!!.evictedDepth)
        assertEquals(0, last!!.evictedExpired)
        val undoable = last!!.state as HighlightUndoState.Undoable
        assertEquals(listOf("h3", "h4"), undoable.undoStack.map { it.latestId() })
    }

    // ---------- 撤销 / 重做 ----------

    @Test
    fun `undo pops top record onto redo stack`() {
        var state = delete(entry("a", 1000L))
        state = delete(entry("b", 1000L), state)

        val result = HighlightUndoMachine.undo(state)

        val undoable = result.state as HighlightUndoState.Undoable
        assertEquals(1, undoable.depth)
        assertEquals("a", undoable.latest.latestId())
        assertEquals(1, undoable.redoStack.size)
        assertEquals("b", undoable.redoStack.last().latestId())
    }

    @Test
    fun `redo pushes record back onto undo stack`() {
        var state = delete(entry("a", 1000L))
        state = delete(entry("b", 1000L), state)
        state = HighlightUndoMachine.undo(state).state

        val result = HighlightUndoMachine.redo(state)

        val undoable = result.state as HighlightUndoState.Undoable
        assertEquals(2, undoable.depth)
        assertEquals("b", undoable.latest.latestId())
        assertTrue(undoable.redoStack.isEmpty())
    }

    @Test
    fun `new delete clears redo stack`() {
        var state = delete(entry("a", 1000L))
        state = HighlightUndoMachine.undo(state).state
        assertTrue(state is HighlightUndoState.RedoOnly)

        val result = HighlightUndoMachine.delete(
            state = state,
            entries = listOf(entry("c", 2000L)),
            now = 2000L,
        )

        val undoable = result.state as HighlightUndoState.Undoable
        assertTrue(undoable.redoStack.isEmpty())
        assertEquals(1, undoable.depth)
        assertEquals("c", undoable.latest.latestId())
    }

    @Test
    fun `undo all reaches redo only state and redo restores`() {
        var state = delete(entry("a", 1000L))

        val undone = HighlightUndoMachine.undo(state).state
        assertTrue(undone is HighlightUndoState.RedoOnly)
        assertEquals("a", (undone as HighlightUndoState.RedoOnly).redoStack.last().latestId())

        val redone = HighlightUndoMachine.redo(undone).state
        val undoable = redone as HighlightUndoState.Undoable
        assertEquals(1, undoable.depth)
        assertEquals("a", undoable.latest.latestId())
    }

    @Test
    fun `alternating undo redo preserves stack order`() {
        var state = delete(entry("a", 1000L))
        state = delete(entry("b", 1000L), state)
        state = delete(entry("c", 1000L), state)

        state = HighlightUndoMachine.undo(state).state      // 弹出 c
        state = HighlightUndoMachine.redo(state).state      // 压回 c
        state = HighlightUndoMachine.undo(state).state      // 再弹出 c
        state = HighlightUndoMachine.undo(state).state      // 弹出 b

        val undoable = state as HighlightUndoState.Undoable
        assertEquals(listOf("a"), undoable.undoStack.map { it.latestId() })
        assertEquals(listOf("c", "b"), undoable.redoStack.map { it.latestId() })
        assertEquals("b", undoable.redoStack.last().latestId())
    }

    // ---------- 空链路态与拒绝边界 ----------

    @Test
    fun `empty state has no undo and no redo`() {
        val initial = HighlightUndoMachine.initial()
        assertTrue(initial is HighlightUndoState.Empty)

        val undoReject = HighlightUndoMachine.undo(initial).state
        assertEquals(UndoRejectReason.NOTHING_TO_UNDO, (undoReject as HighlightUndoState.Rejected).reason)

        val redoReject = HighlightUndoMachine.redo(initial).state
        assertEquals(UndoRejectReason.NOTHING_TO_REDO, (redoReject as HighlightUndoState.Rejected).reason)
    }

    @Test
    fun `delete rejected when entries list empty`() {
        val result = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = emptyList(),
            now = 1000L,
        )

        val rejected = result.state as HighlightUndoState.Rejected
        assertEquals(UndoRejectReason.ENTRY_EMPTY, rejected.reason)
        assertEquals(0, result.evictedDepth)
        assertEquals(0, result.evictedExpired)
    }

    @Test
    fun `delete rejected when depth limit is zero or negative`() {
        val zero = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = listOf(entry("h1", 1000L)),
            now = 1000L,
            depthLimit = 0,
        )
        assertEquals(
            UndoRejectReason.DEPTH_LIMIT_NON_POSITIVE,
            (zero.state as HighlightUndoState.Rejected).reason
        )

        val negative = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = listOf(entry("h1", 1000L)),
            now = 1000L,
            depthLimit = -3,
        )
        assertEquals(
            UndoRejectReason.DEPTH_LIMIT_NON_POSITIVE,
            (negative.state as HighlightUndoState.Rejected).reason
        )
    }

    @Test
    fun `bulk over limit rejected without truncating tail`() {
        val tooMany = List(HighlightUndoLimits.MAX_BULK_SIZE + 1) { index ->
            entry(id = "x$index", deletedAt = 1000L)
        }

        val result = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = tooMany,
            now = 1000L,
        )

        val rejected = result.state as HighlightUndoState.Rejected
        assertEquals(UndoRejectReason.BULK_OVER_LIMIT, rejected.reason)
        assertTrue(rejected.detail.contains(HighlightUndoLimits.MAX_BULK_SIZE.toString()))
    }

    @Test
    fun `malformed entry rejected under entry empty reason`() {
        val blankId = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = listOf(entry(id = "   ", deletedAt = 1000L)),
            now = 1000L,
        )
        assertEquals(
            UndoRejectReason.ENTRY_EMPTY,
            (blankId.state as HighlightUndoState.Rejected).reason
        )

        val inverted = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = listOf(entry(id = "h1", start = 8, end = 3, deletedAt = 1000L)),
            now = 1000L,
        )
        assertEquals(
            UndoRejectReason.ENTRY_EMPTY,
            (inverted.state as HighlightUndoState.Rejected).reason
        )
    }

    // ---------- 过期淘汰 ----------

    @Test
    fun `expired records evicted on next delete with reported count`() {
        var state: HighlightUndoState = HighlightUndoMachine.initial()
        state = HighlightUndoMachine.delete(
            state = state,
            entries = listOf(entry(id = "old", deletedAt = 0L)),
            now = 0L,
        ).state

        val later = HighlightUndoLimits.UNDO_TTL_MILLIS + 100L
        val result = HighlightUndoMachine.delete(
            state = state,
            entries = listOf(entry(id = "fresh", deletedAt = later)),
            now = later,
        )

        assertEquals(1, result.evictedExpired)
        val undoable = result.state as HighlightUndoState.Undoable
        assertEquals(1, undoable.depth)
        assertEquals("fresh", undoable.latest.latestId())
    }

    // ---------- 跨书隔离 ----------

    @Test
    fun `entries from two books stay in separate records without mixing`() {
        var state = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = listOf(entry(id = "a1", bookId = 1L, deletedAt = 1000L)),
            now = 1000L,
        ).state
        state = HighlightUndoMachine.delete(
            state = state,
            entries = listOf(entry(id = "b2", bookId = 2L, deletedAt = 1000L)),
            now = 1000L,
        ).state

        val undone = HighlightUndoMachine.undo(state).state as HighlightUndoState.Undoable
        val popped = undone.redoStack.last()
        assertEquals(setOf(2L), popped.bookIds)
        assertEquals(2L, popped.entries[0].bookId)
        assertEquals("b2", popped.latestId())

        val remaining = undone.latest
        assertEquals(setOf(1L), remaining.bookIds)
        assertEquals(1L, remaining.entries[0].bookId)
    }

    // ---------- 确定性 / 幂等 / 事件序 ----------

    @Test
    fun `same input produces identical result and does not mutate input`() {
        val entries = listOf(
            entry(id = "x1", bookId = 1L, deletedAt = 1000L),
            entry(id = "x2", bookId = 2L, deletedAt = 1000L),
        )
        val snapshot = entries.map { it.highlightId }

        val first = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = entries,
            now = 1000L,
        )
        val second = HighlightUndoMachine.delete(
            state = HighlightUndoMachine.initial(),
            entries = entries,
            now = 1000L,
        )

        assertEquals(first.state, second.state)
        assertEquals(first.evictedDepth, second.evictedDepth)
        assertEquals(first.evictedExpired, second.evictedExpired)
        assertEquals(snapshot, entries.map { it.highlightId })
    }

    @Test
    fun `stack order follows push order independent of hash order`() {
        var state = HighlightUndoMachine.initial()
        val ids = listOf("k", "a", "z", "m")
        ids.forEachIndexed { index, id ->
            state = HighlightUndoMachine.delete(
                state = state,
                entries = listOf(entry(id = id, deletedAt = 1000L + index)),
                now = 1000L + index,
            ).state
        }

        val undoable = state as HighlightUndoState.Undoable
        assertEquals(ids, undoable.undoStack.map { it.latestId() })
        // 撤销弹出撤销栈顶（最后入栈的 m）压入重做栈顶；重做栈顶即 m。
        assertEquals("m", HighlightUndoMachine.undo(state).let {
            (it.state as HighlightUndoState.Undoable).redoStack.last().latestId()
        })
    }

    @Test
    fun `full event sequence keeps stable final order`() {
        var state: HighlightUndoState = HighlightUndoMachine.initial()
        state = HighlightUndoMachine.delete(
            state = state,
            entries = listOf(entry(id = "a", deletedAt = 100L)),
            now = 100L,
        ).state
        state = HighlightUndoMachine.delete(
            state = state,
            entries = listOf(entry(id = "b", deletedAt = 200L)),
            now = 200L,
        ).state
        state = HighlightUndoMachine.undo(state).state
        state = HighlightUndoMachine.redo(state).state
        state = HighlightUndoMachine.delete(
            state = state,
            entries = listOf(entry(id = "c", deletedAt = 300L)),
            now = 300L,
        ).state

        val undoable = state as HighlightUndoState.Undoable
        assertEquals(listOf("a", "b", "c"), undoable.undoStack.map { it.latestId() })
        assertTrue(undoable.redoStack.isEmpty())
        assertEquals("c", undoable.latest.latestId())
    }

    // ---------- 夹具 ----------

    /** 取记录内唯一高亮 id；本批夹具每条记录只含单条条目。 */
    private fun HighlightUndoRecord.latestId(): String = entries[0].highlightId

    private fun entry(
        id: String,
        bookId: Long = 1L,
        chapter: String = "ch1",
        start: Int = 0,
        end: Int = 1,
        deletedAt: Long = 1000L,
    ): HighlightDeletedEntry = HighlightDeletedEntry(
        highlightId = id,
        bookId = bookId,
        chapterKey = chapter,
        start = start,
        end = end,
        deletedAt = deletedAt,
    )

    private fun delete(
        entry: HighlightDeletedEntry,
        state: HighlightUndoState = HighlightUndoMachine.initial(),
    ): HighlightUndoState = HighlightUndoMachine.delete(
        state = state,
        entries = listOf(entry),
        now = entry.deletedAt,
    ).state
}
