package io.legado.app.core.host.searchinput

import io.legado.app.core.host.searchinput.InputEvent
import io.legado.app.core.host.searchinput.InputMark
import io.legado.app.core.host.searchinput.InputStage
import io.legado.app.core.host.searchinput.SearchInputHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索输入状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class SearchInputHostTest {

    private fun host() = SearchInputHost()

    @Test
    fun `trimmed trims whitespace while raw keeps original`() {
        val h = host()
        h.dispatch(InputEvent.Type("  春 眠  ", composing = false))
        assertEquals("  春 眠  ", h.query.raw)
        assertEquals("春 眠", h.query.trimmed)
        assertFalse(h.query.composing)
    }

    @Test
    fun `submit empty trimmed rejected and lastSubmitted unchanged`() {
        val h = host()
        h.dispatch(InputEvent.Type("   ", composing = false))
        h.dispatch(InputEvent.Submit)
        assertEquals(InputMark.REJECTED, h.lastMark)
        assertNull(h.query.lastSubmitted)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `submit nonempty trimmed sets lastSubmitted and prepends history`() {
        val h = host()
        h.dispatch(InputEvent.Type("落花", composing = false))
        h.dispatch(InputEvent.Submit)
        assertEquals(InputMark.SUBMITTED, h.lastMark)
        assertEquals("落花", h.query.lastSubmitted)
        assertEquals(listOf("落花"), h.history)
    }

    @Test
    fun `composing submit rejected and does not touch lastSubmitted`() {
        val h = host()
        h.dispatch(InputEvent.Type("luo", composing = true))
        h.dispatch(InputEvent.Submit)
        assertEquals(InputMark.REJECTED, h.lastMark)
        assertEquals("COMPOSING", h.lastHint)
        assertNull(h.query.lastSubmitted)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `type during composing updates raw but stays composing`() {
        val h = host()
        h.dispatch(InputEvent.Type("chun", composing = true))
        assertEquals("chun", h.query.raw)
        assertTrue(h.query.composing)
        assertNull(h.query.lastSubmitted)
    }

    @Test
    fun `commit ends composing then submit accepted`() {
        val h = host()
        h.dispatch(InputEvent.Type("chun", composing = true))
        h.dispatch(InputEvent.Commit("春"))
        assertFalse(h.query.composing)
        h.dispatch(InputEvent.Submit)
        assertEquals("春", h.query.lastSubmitted)
        assertEquals(InputMark.SUBMITTED, h.lastMark)
    }

    @Test
    fun `history caps at twenty`() {
        val h = host()
        val words = (1..25).map { "词$it" }
        h.dispatch(InputEvent.RestoreHistory(words))
        assertEquals(20, h.history.size)
        assertEquals(InputMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `duplicate history word moves to front deduped`() {
        val h = host()
        h.dispatch(InputEvent.RestoreHistory(listOf("a", "b", "a")))
        assertEquals(listOf("a", "b"), h.history)
    }

    @Test
    fun `restore history over cap marked clamped`() {
        val h = host()
        h.dispatch(InputEvent.RestoreHistory((1..21).map { "w$it" }))
        assertEquals(20, h.history.size)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `clear keeps history and is idempotent`() {
        val h = host()
        h.dispatch(InputEvent.RestoreHistory(listOf("a", "b")))
        h.dispatch(InputEvent.Type("临时", composing = false))
        h.dispatch(InputEvent.Clear)
        assertEquals("", h.query.raw)
        assertEquals("", h.query.trimmed)
        assertFalse(h.query.composing)
        assertEquals(listOf("a", "b"), h.history)
        h.dispatch(InputEvent.Clear)
        assertEquals("", h.query.raw)
        assertEquals(listOf("a", "b"), h.history)
    }

    @Test
    fun `type null clamps to empty and marked clamped`() {
        val h = host()
        h.dispatch(InputEvent.Type(null, composing = false))
        assertEquals("", h.query.raw)
        assertEquals(InputMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `type over two hundred clamps length`() {
        val h = host()
        val longText = "字".repeat(205)
        h.dispatch(InputEvent.Type(longText, composing = false))
        assertEquals(200, h.query.raw.length)
        assertEquals(InputMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `degraded stage when history entry skipped`() {
        val h = host()
        h.dispatch(InputEvent.RestoreHistory(listOf("ok", null, "  ")))
        assertEquals(InputStage.Degraded, h.stage)
        // null 与纯空白串 trim 后均为空，都按损坏条目跳过，共 2。
        assertEquals(2, h.stats.skippedCount)
        assertEquals(listOf("ok"), h.history)
    }

    @Test
    fun `empty stage when no history and no input`() {
        val h = host()
        assertEquals(InputStage.Empty, h.stage)
        h.dispatch(InputEvent.Type("   ", composing = false))
        assertEquals(InputStage.Empty, h.stage)
    }

    @Test
    fun `ready stage after restore valid history`() {
        val h = host()
        h.dispatch(InputEvent.RestoreHistory(listOf("a", "b")))
        assertEquals(InputStage.Ready, h.stage)
    }

    // 主路径：一次成功提交计入 successCount，历史词落队首。
    @Test
    fun `successful submit increments success count`() {
        val h = host()
        h.dispatch(InputEvent.Type("落花", composing = false))
        h.dispatch(InputEvent.Submit)
        assertEquals(1, h.stats.successCount)
        assertEquals("落花", h.history.first())
    }

    // 边界：回填历史单条目超长，截断到 200 字符。
    @Test
    fun `restored long history entry clamps to two hundred`() {
        val h = host()
        h.dispatch(InputEvent.RestoreHistory(listOf("字".repeat(205))))
        assertEquals(200, h.history.first().length)
        assertEquals(InputMark.CLAMPED, h.lastMark)
    }
}
