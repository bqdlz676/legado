package io.legado.app.core.host.readingchartarium

import io.legado.app.core.host.readingchartarium.ReadingchartariumHost
import io.legado.app.core.host.readingchartarium.ReadingchartariumStats
import io.legado.app.core.host.readingchartarium.ChartariumEvent
import io.legado.app.core.host.readingchartarium.ChartariumMark
import io.legado.app.core.host.readingchartarium.ChartariumStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium 典籍厅状态机纯 JVM 单测。
 *
 * 判据回源派单 W-555 §C：架列钳 [1,80]、阅案位钳 [0,30]、效率公式、
 * 阅案位 < 架列/4 堆压、同规格幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class ReadingchartariumHostTest {

    private fun readyHost(): ReadingchartariumHost {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(40))
        host.accept(ChartariumEvent.SetSlots(15))
        return host
    }

    // §C 初始态：未设架列，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = ReadingchartariumHost()
        assertEquals(ChartariumStage.Empty, host.stage())
        assertEquals(ReadingchartariumStats.Empty, host.stats())
    }

    // §C 判据①：架列低于 1 钳到 1，计 clamped。
    @Test
    fun `rows below one clamps to one`() {
        val host = ReadingchartariumHost()
        val result = host.accept(ChartariumEvent.SetRows(0))
        assertEquals(1, result.state.spec.shelfRows)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(ChartariumMark.CLAMPED, result.mark)
    }

    // §C 判据①：架列高于 80 钳到 80，计 clamped。
    @Test
    fun `rows above eighty clamps to eighty`() {
        val host = ReadingchartariumHost()
        val result = host.accept(ChartariumEvent.SetRows(120))
        assertEquals(80, result.state.spec.shelfRows)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据②：阅案位低于 0 钳到 0，计 clamped。
    @Test
    fun `slots below zero clamps to zero`() {
        val host = readyHost()
        val result = host.accept(ChartariumEvent.SetSlots(-3))
        assertEquals(0, result.state.spec.readingSlots)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据②：阅案位高于 30 钳到 30，计 clamped。
    @Test
    fun `slots above thirty clamps to thirty`() {
        val host = readyHost()
        val result = host.accept(ChartariumEvent.SetSlots(45))
        assertEquals(30, result.state.spec.readingSlots)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据④：阅案位少于架列四分之一判定堆压，计 piled。
    @Test
    fun `few slots marks piled`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(8))
        val result = host.accept(ChartariumEvent.SetSlots(1))
        assertTrue(result.state.piled)
        assertEquals(1, host.stats().piled.toInt())
    }

    // §C 判据③：满量程输入效率封顶 1。
    @Test
    fun `efficiency reaches full mark at max inputs`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(80))
        val result = host.accept(ChartariumEvent.SetSlots(30))
        assertEquals(1f, result.state.efficiency, 0.0001f)
        assertFalse(result.state.piled)
    }

    // §C 判据③：中值输入按公式 0.5*0.45 + 0.5*0.55 = 0.5。
    @Test
    fun `efficiency follows mid formula`() {
        val host = readyHost()
        assertEquals(0.5f, host.state().efficiency, 0.0001f)
    }

    // §C 判据⑤：重复提交同一规格计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(ChartariumEvent.SetRows(40))
        host.accept(ChartariumEvent.SetSlots(15))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §C 判据⑥：Reset 回到未设架列初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(ChartariumEvent.Reset)
        assertEquals(ChartariumStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §C 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(120))
        host.accept(ChartariumEvent.SetSlots(15))
        assertEquals(ChartariumStage.Degraded, host.stage())
    }

    // §C 判据⑥：发生堆压后宿主进入 Degraded。
    @Test
    fun `piled state degrades stage`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(8))
        host.accept(ChartariumEvent.SetSlots(1))
        assertEquals(ChartariumStage.Degraded, host.stage())
    }

    // §C 判据⑥：规格齐全且无钳制无堆压时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(ChartariumStage.Ready, host.stage())
    }

    // §C 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(ChartariumEvent.SetRows(120))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "piled", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §C 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(1))
        host.accept(ChartariumEvent.SetSlots(0))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §C 判据④边界：阅案位恰为架列四分之一不判堆压（严格小于）。
    @Test
    fun `slots exactly quarter does not pile`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(8))
        val result = host.accept(ChartariumEvent.SetSlots(2))
        assertFalse(result.state.piled)
        assertEquals(0, host.stats().piled.toInt())
    }

    // §C 输入全 Int：正常路径不会进入 Failed 预留态。
    @Test
    fun `int input path never reaches failed stage`() {
        val host = readyHost()
        host.accept(ChartariumEvent.SetRows(8))
        host.accept(ChartariumEvent.SetSlots(1))
        host.accept(ChartariumEvent.Reset)
        assertTrue(host.stage() != ChartariumStage.Failed)
    }

    // §C 统计：事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(40))
        host.accept(ChartariumEvent.SetSlots(15))
        host.accept(ChartariumEvent.SetSlots(15))
        assertEquals(3, host.stats().events.toInt())
    }

    // §C 判据④：阅案位补足到四分之一后堆压标记翻回，降级锁保持。
    @Test
    fun `piled clears when slots added`() {
        val host = ReadingchartariumHost()
        host.accept(ChartariumEvent.SetRows(8))
        host.accept(ChartariumEvent.SetSlots(1))
        assertTrue(host.state().piled)
        host.accept(ChartariumEvent.SetSlots(2))
        assertFalse(host.state().piled)
        assertEquals(1, host.stats().piled.toInt())
        assertEquals(ChartariumStage.Degraded, host.stage())
    }
}
