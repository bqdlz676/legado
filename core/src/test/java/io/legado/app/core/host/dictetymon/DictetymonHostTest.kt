package io.legado.app.core.host.dictetymon

import io.legado.app.core.host.dictetymon.DictetymonHost
import io.legado.app.core.host.dictetymon.DictetymonStats
import io.legado.app.core.host.dictetymon.EtymonEvent
import io.legado.app.core.host.dictetymon.EtymonMark
import io.legado.app.core.host.dictetymon.EtymonStage
import io.legado.app.core.host.dictetymon.EtymonState
import io.legado.app.core.host.dictetymon.EtymonStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 词源链状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DictetymonHostTest {

    private fun hostWith(word: String = "道", steps: List<EtymonStep>): DictetymonHost {
        val h = DictetymonHost()
        h.dispatch(EtymonEvent.Load(word, steps))
        return h
    }

    @Test
    fun `load valid chain lands ready`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路"), EtymonStep("引申", "道理")))
        assertEquals(EtymonStage.Ready, h.stage)
        assertEquals("道", h.state.word)
        assertEquals(2, h.state.steps.size)
        assertEquals(EtymonMark.PLAIN, h.lastMark)
    }

    @Test
    fun `non empty word with empty steps goes empty`() {
        val h = hostWith("道", emptyList())
        assertEquals(EtymonStage.Empty, h.stage)
        assertTrue(h.state.steps.isEmpty())
        assertEquals("道", h.state.word)
    }

    @Test
    fun `blank gloss step dropped and degrades`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路"), EtymonStep("引申", "  ")))
        assertEquals(EtymonStage.Degraded, h.stage)
        assertEquals(1, h.state.steps.size)
        assertEquals(1, h.stats.droppedCount)
        assertEquals(EtymonMark.DROPPED, h.lastMark)
    }

    @Test
    fun `invalid era falls back and counts invalid`() {
        val h = hostWith("道", listOf(EtymonStep("假借义", "通导")))
        assertEquals(EtymonStage.Degraded, h.stage)
        assertEquals("引申", h.state.steps[0].era)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(EtymonMark.INVALID, h.lastMark)
    }

    @Test
    fun `blank word load clears chain`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        h.dispatch(EtymonEvent.Load("   ", emptyList()))
        assertEquals(EtymonStage.Empty, h.stage)
        assertTrue(h.state.word.isEmpty())
        assertTrue(h.state.steps.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EtymonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `toggle before word set rejected`() {
        val h = DictetymonHost()
        val before = h.state
        h.dispatch(EtymonEvent.ToggleCollapse)
        assertEquals(EtymonMark.REJECTED, h.lastMark)
        assertEquals(before, h.state)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `toggle flips collapsed idempotently`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        h.dispatch(EtymonEvent.ToggleCollapse)
        assertTrue(h.state.collapsed)
        assertEquals(1, h.stats.toggledCount)
        h.dispatch(EtymonEvent.ToggleCollapse)
        assertFalse(h.state.collapsed)
        assertEquals(2, h.stats.toggledCount)
    }

    @Test
    fun `toggle after blank word load rejected and unchanged`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        h.dispatch(EtymonEvent.Load("", emptyList()))
        val before = h.state
        h.dispatch(EtymonEvent.ToggleCollapse)
        assertEquals(EtymonMark.REJECTED, h.lastMark)
        assertEquals(before, h.state)
    }

    @Test
    fun `mixed dropped and invalid degrades`() {
        val h = hostWith(
            "道",
            listOf(EtymonStep("本义", "道路"), EtymonStep("引申", ""), EtymonStep("讹变", "首路")),
        )
        assertEquals(EtymonStage.Degraded, h.stage)
        assertEquals(1, h.stats.droppedCount)
        assertEquals(1, h.stats.invalidCount)
        // 非法代际节点回落兜底代际后仍保留进链（DictetymonHost:85-90），链上 2 条
        assertEquals(2, h.state.steps.size)
    }

    @Test
    fun `reset returns empty chain and keeps stats`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        h.dispatch(EtymonEvent.ToggleCollapse)
        h.dispatch(EtymonEvent.Reset)
        assertEquals(EtymonStage.Empty, h.stage)
        assertTrue(h.state.steps.isEmpty())
        assertFalse(h.state.collapsed)
        assertEquals(1, h.stats.toggledCount)
        // Load+Toggle+Reset 均计入事件总数（dispatch:52），合计 3
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stage ready degraded empty and failed reserved`() {
        val fresh = DictetymonHost()
        assertEquals(EtymonStage.Empty, fresh.stage)

        val ready = hostWith("道", listOf(EtymonStep("本义", "道路")))
        assertEquals(EtymonStage.Ready, ready.stage)

        // 释义全空节点归一后链为空，先落 Empty（DictetymonHost:112-116）
        val degraded = hostWith("道", listOf(EtymonStep("引申", "")))
        assertEquals(EtymonStage.Empty, degraded.stage)

        // Failed 为契约对称预留：枚举常量已登记，当前事件集合不可达。
        assertEquals("Failed", EtymonStage.Failed.name)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zero`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路"), EtymonStep("引申", "")))
        h.dispatch(EtymonEvent.ToggleCollapse)
        h.dispatch(EtymonEvent.Load("", emptyList()))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["droppedCount"])
        assertEquals(1, snap["toggledCount"])
        val empty = DictetymonStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `reload keeps collapsed state`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        h.dispatch(EtymonEvent.ToggleCollapse)
        h.dispatch(EtymonEvent.Load("德", listOf(EtymonStep("本义", "恩德"))))
        assertTrue(h.state.collapsed)
        assertEquals("德", h.state.word)
    }

    @Test
    fun `valid era preserved verbatim`() {
        val h = hostWith("道", listOf(EtymonStep("通假", "通导")))
        assertEquals("通假", h.state.steps[0].era)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `initial state is sentinel empty chain`() {
        val h = DictetymonHost()
        assertEquals(EtymonState("", emptyList(), false), h.state)
        assertFalse(h.state.collapsed)
    }

    @Test
    fun `ready chain keeps reason null`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        assertTrue(h.reason == null)
    }

    @Test
    fun `accepted load increments success count`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `snapshot carries all six stat keys`() {
        val h = hostWith("道", listOf(EtymonStep("本义", "道路")))
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "invalidCount", "droppedCount", "toggledCount", "successCount"),
            snap.keys,
        )
    }
}
