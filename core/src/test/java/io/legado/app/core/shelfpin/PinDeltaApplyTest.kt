package io.legado.app.core.shelfpin

import io.legado.app.core.shelfpin.pin.PinEntry
import io.legado.app.core.shelfpin.sync.PinDelta
import io.legado.app.core.shelfpin.sync.PinDeltaApply
import io.legado.app.core.shelfpin.sync.PinDeltaCompact
import io.legado.app.core.shelfpin.sync.PinDeltaConflict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinDeltaApplyTest {

    private fun delta(bookId: String, op: PinDelta.Op, atMs: Long) =
        PinDelta(bookId, op, atMs)

    @Test
    fun `ADD delta 回放后书籍进入固定位`() {
        val applied = PinDeltaApply.apply(
            emptyList(),
            listOf(delta("b1", PinDelta.Op.ADD, 100L)),
            5
        )
        assertEquals(1, applied.size)
        assertEquals("b1", applied[0].bookId)
        assertEquals(100L, applied[0].pinnedAtMs)
    }

    @Test
    fun `REMOVE delta 回放后书籍被解除固定`() {
        val seed = listOf(PinEntry("b1", 100L, 0), PinEntry("b2", 200L, 1))
        val applied = PinDeltaApply.apply(
            seed,
            listOf(delta("b1", PinDelta.Op.REMOVE, 300L)),
            5
        )
        assertEquals(1, applied.size)
        assertEquals("b2", applied[0].bookId)
    }

    @Test
    fun `乱序 delta 按 atMs 升序回放`() {
        val deltas = listOf(
            delta("later", PinDelta.Op.ADD, 500L),
            delta("earlier", PinDelta.Op.ADD, 100L),
            delta("middle", PinDelta.Op.ADD, 300L)
        )
        val applied = PinDeltaApply.apply(emptyList(), deltas, 10)
        assertEquals(3, applied.size)
        assertEquals("later", applied[0].bookId)
        assertEquals("middle", applied[1].bookId)
        assertEquals("earlier", applied[2].bookId)
    }

    @Test
    fun `同一 bookId 后到操作覆盖先到操作`() {
        val deltas = listOf(
            delta("b1", PinDelta.Op.ADD, 100L),
            delta("b1", PinDelta.Op.REMOVE, 200L),
            delta("b1", PinDelta.Op.ADD, 300L)
        )
        val applied = PinDeltaApply.apply(emptyList(), deltas, 5)
        assertEquals(1, applied.size)
        assertEquals("b1", applied[0].bookId)
        assertEquals(300L, applied[0].pinnedAtMs)
    }

    @Test
    fun `冲突检测：同 bookId 多条 delta 记录被覆盖时间戳`() {
        val deltas = listOf(
            delta("b1", PinDelta.Op.ADD, 100L),
            delta("b1", PinDelta.Op.ADD, 300L),
            delta("b2", PinDelta.Op.REMOVE, 200L)
        )
        val conflicts = PinDeltaConflict.detect(deltas)
        assertEquals(1, conflicts.size)
        assertEquals("b1", conflicts[0].bookId)
        assertEquals(300L, conflicts[0].keptAtMs)
        assertEquals(100L, conflicts[0].droppedAtMs)
    }

    @Test
    fun `无重复 bookId 时冲突列表为空`() {
        val deltas = listOf(
            delta("a", PinDelta.Op.ADD, 100L),
            delta("b", PinDelta.Op.REMOVE, 200L)
        )
        assertTrue(PinDeltaConflict.detect(deltas).isEmpty())
    }

    @Test
    fun `compact 同 bookId 只留 atMs 最大一条并保原顺序`() {
        val deltas = listOf(
            delta("a", PinDelta.Op.ADD, 100L),
            delta("b", PinDelta.Op.ADD, 200L),
            delta("a", PinDelta.Op.ADD, 300L),
            delta("c", PinDelta.Op.REMOVE, 400L)
        )
        val compacted = PinDeltaCompact.compact(deltas)
        assertEquals(3, compacted.size)
        assertEquals("a", compacted[0].bookId)
        assertEquals("b", compacted[1].bookId)
        assertEquals("c", compacted[2].bookId)
        assertEquals(300L, compacted[0].atMs)
    }

    @Test
    fun `compact 单条 delta 原样保留`() {
        val deltas = listOf(delta("only", PinDelta.Op.ADD, 1L))
        assertEquals(deltas, PinDeltaCompact.compact(deltas))
    }

    @Test
    fun `空 delta 回放返回原列表`() {
        val seed = listOf(PinEntry("b", 50L, 0))
        assertEquals(seed, PinDeltaApply.apply(seed, emptyList(), 5))
    }
}
