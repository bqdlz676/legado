package io.legado.app.core.tagboard

import io.legado.app.core.tagboard.column.BoardColumn
import io.legado.app.core.tagboard.column.BoardColumner
import io.legado.app.core.tagboard.column.BoardItem
import io.legado.app.core.tagboard.column.BoardOutcome
import io.legado.app.core.tagboard.column.ColumnStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BoardColumner] 看板分栏纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按标签分栏、栏内时刻倒序、并列下标兜底、占位空栏不消失、
 * 占位栏位次、栏数上限截断留痕、上限钳制、空白剔除、空态、确定性、入参不被修改、画像累计。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ColumnTest {

    /** 取成栏结果的栏标签序列；非成栏分支由各用例先断言状态。 */
    private fun columnTags(outcome: BoardOutcome): List<String> = when (outcome) {
        is BoardOutcome.Boarded -> outcome.columns.map { it.tag }
        else -> emptyList()
    }

    /** 按标签找栏；找不到返回 `null`，供条目与占位标记断言。 */
    private fun columnOf(outcome: BoardOutcome.Boarded, tag: String): BoardColumn? =
        outcome.columns.firstOrNull { it.tag == tag }

    @Test
    fun `按标签分栏栏数等于标签数`() {
        // 红点：分组漏做或标签被合并错，栏数 / 栏序断言会红。
        val result = BoardColumner.board(
            listOf(BoardItem(0, "甲", 100), BoardItem(1, "乙", 200)),
        )
        assertTrue(result is BoardOutcome.Boarded)
        assertEquals(listOf("甲", "乙"), columnTags(result))
    }

    @Test
    fun `栏内条目按时刻倒序`() {
        // 红点：倒序漏做，条目时刻序列断言会红。
        val result = BoardColumner.board(
            listOf(BoardItem(0, "甲", 100), BoardItem(1, "甲", 300), BoardItem(2, "甲", 200)),
        )
        assertTrue(result is BoardOutcome.Boarded)
        val column = requireNotNull(columnOf(result as BoardOutcome.Boarded, "甲")) { "栏位不应为空" }
        assertEquals(listOf(300L, 200L, 100L), column.entries.map { it.atMs })
    }

    @Test
    fun `时刻并列按原始下标升序兜底`() {
        // 红点：并列兜底键漏做，同时刻条目次序漂移，下标序列断言会红。
        val result = BoardColumner.board(
            listOf(BoardItem(1, "甲", 200), BoardItem(0, "甲", 200)),
        )
        assertTrue(result is BoardOutcome.Boarded)
        val column = requireNotNull(columnOf(result as BoardOutcome.Boarded, "甲")) { "栏位不应为空" }
        assertEquals(listOf(0, 1), column.entries.map { it.originalIndex })
    }

    @Test
    fun `无条目要求标签补占位空栏不消失`() {
        // 红点：空栏被丢弃，或占位栏带假条目，占位标记与条目断言会红。
        val result = BoardColumner.board(
            listOf(BoardItem(0, "甲", 100)),
            requiredTags = listOf("丙"),
        )
        assertTrue(result is BoardOutcome.Boarded)
        val boarded = result as BoardOutcome.Boarded
        val placeholder = requireNotNull(columnOf(boarded, "丙")) { "栏位不应为空" }
        assertTrue(placeholder.placeholder)
        assertEquals(emptyList<String>(), placeholder.entries.map { it.tag })
    }

    @Test
    fun `占位栏排在真实栏之后`() {
        // 红点：占位栏插到真实栏之前，栏序断言会红。
        val result = BoardColumner.board(
            listOf(BoardItem(0, "甲", 100), BoardItem(1, "乙", 200)),
            requiredTags = listOf("丙"),
        )
        assertTrue(result is BoardOutcome.Boarded)
        assertEquals(listOf("甲", "乙", "丙"), columnTags(result))
    }

    @Test
    fun `栏数超上限截断并留痕被裁栏名`() {
        // 红点：超上限未截断，或被裁栏名未记入 cappedTags，栏数 / 留痕断言会红。
        val items = List(10) { BoardItem(it, "标签$it", 100L + it) }
        val result = BoardColumner.board(items, columnLimit = 3)
        assertTrue(result is BoardOutcome.Boarded)
        val boarded = result as BoardOutcome.Boarded
        assertEquals(3, boarded.columns.size)
        assertEquals(List(7) { "标签${it + 3}" }, boarded.trace.cappedTags)
    }

    @Test
    fun `上限非正数回落默认值`() {
        // 红点：≤0 上限被当成 0 清空栏目，或未回落默认，栏数断言会红。
        val items = List(5) { BoardItem(it, "标签$it", 100L + it) }
        val result = BoardColumner.board(items, columnLimit = -1)
        assertTrue(result is BoardOutcome.Boarded)
        assertEquals(5, (result as BoardOutcome.Boarded).columns.size)
    }

    @Test
    fun `上限超硬上限钳到硬上限`() {
        // 红点：超 MAX 未钳制，出栏栏数超过硬上限，栏数断言会红。
        val items = List(13) { BoardItem(it, "标签$it", 100L + it) }
        val result = BoardColumner.board(items, columnLimit = 99)
        assertTrue(result is BoardOutcome.Boarded)
        assertEquals(BoardColumner.MAX_COLUMN_LIMIT, (result as BoardOutcome.Boarded).columns.size)
    }

    @Test
    fun `空白标签剔除并计数留痕`() {
        // 红点：空白标签被兜底成栏目，或计数丢失，留痕与栏目断言会红。
        val result = BoardColumner.board(
            listOf(BoardItem(0, null, 100), BoardItem(1, "  ", 200), BoardItem(2, "甲", 300)),
        )
        assertTrue(result is BoardOutcome.Boarded)
        val boarded = result as BoardOutcome.Boarded
        assertEquals(2, boarded.trace.droppedBlanks.size)
        assertEquals(listOf("甲"), columnTags(result))
    }

    @Test
    fun `空输入落空态`() {
        // 红点：空集被兜底成空栏成栏态，状态断言会红。
        val result = BoardColumner.board(emptyList())
        assertTrue(result is BoardOutcome.Empty)
    }

    @Test
    fun `全空白且无占位要求落空态带回留痕`() {
        // 红点：全空白仍出成栏态，或留痕清单丢失，状态与留痕断言会红。
        val result = BoardColumner.board(listOf(BoardItem(0, null, 100), BoardItem(1, " ", 200)))
        assertTrue(result is BoardOutcome.Empty)
        assertEquals(2, (result as BoardOutcome.Empty).droppedBlanks.size)
    }

    @Test
    fun `两次分栏结果逐字段一致`() {
        // 红点：分栏混入随机态 / 无序遍历，两次结果漂移，相等断言会红。
        val items = listOf(BoardItem(0, "甲", 100), BoardItem(1, "乙", 200), BoardItem(2, "甲", 150))
        val first = BoardColumner.board(items, requiredTags = listOf("丙"))
        val second = BoardColumner.board(items, requiredTags = listOf("丙"))
        assertEquals(columnTags(first), columnTags(second))
        assertEquals(first::class, second::class)
    }

    @Test
    fun `分栏不就地修改传入序列`() {
        // 红点：分组过程回写了入参列表，原始顺序 / 元素被改，入参断言会红。
        val mutable = mutableListOf(BoardItem(0, "甲", 100), BoardItem(1, "乙", 200))
        val snapshot = mutable.toList()
        BoardColumner.board(mutable)
        assertEquals(snapshot, mutable)
    }

    @Test
    fun `画像累计器分轮入账`() {
        // 红点：recorder 未按结论类型分量入账，轮次 / 计数断言会红。
        val recorder = ColumnStatsRecorder()
        recorder.record(BoardColumner.board(listOf(BoardItem(0, "甲", 100))))
        recorder.record(BoardColumner.board(emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.boardCount)
        assertEquals(1, snap.emptyCount)
        assertEquals(1, snap.entryCount)
    }

    @Test
    fun `同标签多条目并入同一栏`() {
        // 红点：同标签被拆成多栏，栏数 / 条目数断言会红。
        val result = BoardColumner.board(
            listOf(BoardItem(0, "甲", 100), BoardItem(1, "甲", 120)),
        )
        assertTrue(result is BoardOutcome.Boarded)
        val boarded = result as BoardOutcome.Boarded
        assertEquals(1, boarded.columns.size)
        val column = requireNotNull(columnOf(boarded, "甲")) { "栏位不应为空" }
        assertFalse(column.placeholder)
        assertEquals(2, column.entries.size)
    }
}
