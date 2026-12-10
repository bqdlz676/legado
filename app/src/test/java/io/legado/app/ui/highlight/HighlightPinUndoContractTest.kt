package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 撤销 / 重做状态与阈值现状契约 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径；
 * 钉 [HighlightUndoLimits] 三处常量现状、记录结构、拒绝原因枚举、密封状态四分支与
 * 密封事件三变体。断言逐条回源 app/src/main/java/io/legado/app/ui/highlight/HighlightUndoState.kt 行号。
 *
 * 与既有 HighlightUndoMachineTest 的分工：既有件覆盖状态机迁移行为（入栈 / 淘汰 /
 * 撤销重做 / 拒绝路径）；本件只钉状态件自身的常量值、数据结构字段与密封分支构成，
 * 不重复推演机器编排。
 */
class HighlightPinUndoContractTest {

    // ---------- 阈值常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `undo depth limit pins twenty`() {
        // 被 pin：HighlightUndoState.kt:17 MAX_UNDO_DEPTH = 20（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(20, HighlightUndoLimits.MAX_UNDO_DEPTH)
    }

    @Test
    fun `bulk size pins one hundred`() {
        // 被 pin：HighlightUndoState.kt:23 MAX_BULK_SIZE = 100（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(100, HighlightUndoLimits.MAX_BULK_SIZE)
    }

    @Test
    fun `undo ttl pins five minutes millis`() {
        // 被 pin：HighlightUndoState.kt:29 UNDO_TTL_MILLIS = 300_000L（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(300_000L, HighlightUndoLimits.UNDO_TTL_MILLIS)
    }

    // ---------- 条目与记录结构 ----------

    @Test
    fun `deleted entry snapshot pins six fields`() {
        // 被 pin：HighlightUndoState.kt:45-52 HighlightDeletedEntry 六字段原样固化，纯数据不挂实体
        val entry = HighlightDeletedEntry(
            highlightId = "h-pin-1",
            bookId = 7L,
            chapterKey = "ch-pin",
            start = 12,
            end = 34,
            deletedAt = 1_700_000_000_000L,
        )
        assertEquals("h-pin-1", entry.highlightId)
        assertEquals(7L, entry.bookId)
        assertEquals("ch-pin", entry.chapterKey)
        assertEquals(12, entry.start)
        assertEquals(34, entry.end)
        assertEquals(1_700_000_000_000L, entry.deletedAt)
    }

    @Test
    fun `record size and bookIds pin entry order and distinct set`() {
        // 被 pin：HighlightUndoState.kt:69 size 取条目条数；:72 bookIds 取 bookId 去重集合，不参与定序
        val entries = listOf(
            entry(id = "a1", bookId = 1L),
            entry(id = "a2", bookId = 1L),
            entry(id = "a3", bookId = 2L),
        )
        val record = HighlightUndoRecord(entries = entries, deletedAt = 1000L)

        assertEquals(3, record.size)
        assertEquals(setOf(1L, 2L), record.bookIds)
        // 记录内条目顺序与入参顺序一致（HighlightUndoState.kt:60 注释口径）
        assertEquals(listOf("a1", "a2", "a3"), record.entries.map { it.highlightId })
    }

    @Test
    fun `record deletedAt pins snapshot timestamp`() {
        // 被 pin：HighlightUndoState.kt:65 deletedAt 为记录删除时刻快照字段
        val record = HighlightUndoRecord(entries = listOf(entry(id = "b1", deletedAt = 2500L)), deletedAt = 2500L)
        assertEquals(2500L, record.deletedAt)
    }

    // ---------- 拒绝原因枚举 ----------

    @Test
    fun `reject reason enum pins five reasons in declaration order`() {
        // 被 pin：HighlightUndoState.kt:79 ENTRY_EMPTY；:82 DEPTH_LIMIT_NON_POSITIVE；
        // :85 BULK_OVER_LIMIT；:88 NOTHING_TO_UNDO；:91 NOTHING_TO_REDO
        assertEquals(
            listOf(
                UndoRejectReason.ENTRY_EMPTY,
                UndoRejectReason.DEPTH_LIMIT_NON_POSITIVE,
                UndoRejectReason.BULK_OVER_LIMIT,
                UndoRejectReason.NOTHING_TO_UNDO,
                UndoRejectReason.NOTHING_TO_REDO,
            ),
            UndoRejectReason.entries.toList(),
        )
    }

    // ---------- 密封状态四分支 ----------

    @Test
    fun `undoable depth and latest pin stack top semantics`() {
        // 被 pin：HighlightUndoState.kt:114 depth 取撤销栈深；:117 latest 取撤销栈顶（末位）记录
        val top = HighlightUndoRecord(entries = listOf(entry(id = "top")), deletedAt = 1000L)
        val undoable = HighlightUndoState.Undoable(undoStack = listOf(top), redoStack = emptyList())

        assertEquals(1, undoable.depth)
        assertEquals("top", undoable.latest.entries[0].highlightId)
        assertTrue(undoable.redoStack.isEmpty())
    }

    @Test
    fun `sealed undo state exhaustively covers four branches`() {
        // 被 pin：HighlightUndoState.kt:108 Undoable；:125 RedoOnly；:128 Empty；:136 Rejected
        val top = HighlightUndoRecord(entries = listOf(entry(id = "s1")), deletedAt = 1000L)
        val states: List<HighlightUndoState> = listOf(
            HighlightUndoState.Undoable(listOf(top), emptyList()),
            HighlightUndoState.RedoOnly(listOf(top)),
            HighlightUndoState.Empty,
            HighlightUndoState.Rejected(UndoRejectReason.ENTRY_EMPTY, "待删除条目清单为空"),
        )

        val labels = states.map { state ->
            when (state) {
                is HighlightUndoState.Undoable -> "Undoable"
                is HighlightUndoState.RedoOnly -> "RedoOnly"
                HighlightUndoState.Empty -> "Empty"
                is HighlightUndoState.Rejected -> "Rejected"
            }
        }
        assertEquals(listOf("Undoable", "RedoOnly", "Empty", "Rejected"), labels)
    }

    @Test
    fun `rejected state pins reason and non-blank detail`() {
        // 被 pin：HighlightUndoState.kt:136 Rejected 携带原因码与人读明细，不回退默认栈
        val rejected = HighlightUndoState.Rejected(
            reason = UndoRejectReason.BULK_OVER_LIMIT,
            detail = "批量条目 101 超过上限 100",
        )
        assertEquals(UndoRejectReason.BULK_OVER_LIMIT, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    // ---------- 密封事件三变体 ----------

    @Test
    fun `sealed undo event exhaustively covers three variants`() {
        // 被 pin：HighlightUndoState.kt:150 Deleted；:153 Undo；:156 Redo
        val events: List<HighlightUndoEvent> = listOf(
            HighlightUndoEvent.Deleted(listOf(entry(id = "e1")), 1000L),
            HighlightUndoEvent.Undo,
            HighlightUndoEvent.Redo,
        )

        val labels = events.map { event ->
            when (event) {
                is HighlightUndoEvent.Deleted -> "Deleted"
                HighlightUndoEvent.Undo -> "Undo"
                HighlightUndoEvent.Redo -> "Redo"
            }
        }
        assertEquals(listOf("Deleted", "Undo", "Redo"), labels)
    }

    // ---------- 夹具 ----------

    private fun entry(id: String, bookId: Long = 1L, deletedAt: Long = 1000L): HighlightDeletedEntry =
        HighlightDeletedEntry(
            highlightId = id,
            bookId = bookId,
            chapterKey = "ch1",
            start = 0,
            end = 1,
            deletedAt = deletedAt,
        )
}
