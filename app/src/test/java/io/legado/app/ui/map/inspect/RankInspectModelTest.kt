package io.legado.app.ui.map.inspect

import io.legado.app.core.host.battlerank.BattlerankStage
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战功榜面板模型单测：状态流转 / 加权排序与截断边界 / 桥确实被调 / 空态 / Failed reason。
 *
 * 断言经 [RankInspectModel] → [RankInspectBridge] 打到 core
 * [io.legado.app.core.host.battlerank.BattlerankHost]；分值按权重 3.0 / 1.0 / 2.0 手算。
 */
class RankInspectModelTest {

    private val fixedClock = object : ClockPort {
        override fun nowMillis(): Long = 1000L
    }

    private fun model() = RankInspectModel(RankInspectBridge(fixedClock))

    @Test
    fun `ready rows ordered by weighted score descending`() {
        val m = model()
        val view = m.rank(
            listOf(
                RankEntryInput("B", "1", "2", "0"),
                RankEntryInput("A", "2", "1", "1"),
            ),
        )
        assertEquals(BattlerankStage.Ready, view.stage)
        assertEquals(listOf("A", "B"), view.rows.map { it.id })
        assertEquals(9.0, view.rows.first().score, 1e-9)
    }

    @Test
    fun `tie score breaks by survived before kills`() {
        val m = model()
        val view = m.rank(
            listOf(
                RankEntryInput("Y", "2", "0", "0"),
                RankEntryInput("X", "0", "0", "3"),
            ),
        )
        assertEquals(BattlerankStage.Ready, view.stage)
        assertEquals(listOf("X", "Y"), view.rows.map { it.id })
    }

    @Test
    fun `over cap degrades and counts clipped rows`() {
        val m = model()
        val entries = (0 until 33).map { RankEntryInput("E$it", "$it", "0", "0") }
        val view = m.rank(entries)
        assertEquals(BattlerankStage.Degraded, view.stage)
        assertEquals(33, view.total)
        assertEquals(1, view.clipped)
        assertEquals(32, view.rows.size)
        assertEquals(32, view.rows.last().rank)
    }

    @Test
    fun `bridge probe count advances on rank`() {
        val bridge = RankInspectBridge(fixedClock)
        val m = RankInspectModel(bridge)
        assertEquals(0, bridge.stats().snapshot().probes)
        m.rank(listOf(RankEntryInput("A", "1", "0", "0")))
        assertEquals(1, bridge.stats().snapshot().probes)
    }

    @Test
    fun `empty batch yields empty state`() {
        val m = model()
        val view = m.rank(emptyList())
        assertEquals(BattlerankStage.Empty, view.stage)
        assertTrue(view.rows.isEmpty())
    }

    @Test
    fun `negative kills fails through core`() {
        val m = model()
        val view = m.rank(listOf(RankEntryInput("A", "-1", "0", "0")))
        assertEquals(BattlerankStage.Failed, view.stage)
        assertTrue(view.reason?.contains("kills") == true)
    }

    @Test
    fun `blank id fails through core`() {
        val m = model()
        val view = m.rank(listOf(RankEntryInput("  ", "1", "0", "0")))
        assertEquals(BattlerankStage.Failed, view.stage)
        assertTrue(view.reason?.contains("blank") == true)
    }

    @Test
    fun `unparsable count fails locally without host probe`() {
        val bridge = RankInspectBridge(fixedClock)
        val m = RankInspectModel(bridge)
        val view = m.rank(listOf(RankEntryInput("A", "abc", "0", "0")))
        assertNull(view.stage)
        assertTrue(view.reason?.contains("无法解析") == true)
        assertEquals(0, bridge.stats().snapshot().probes)
    }
}
