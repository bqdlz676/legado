package io.legado.app.core.host.readingcoenatio

import io.legado.app.core.host.readingcoenatio.CoenatioEvent
import io.legado.app.core.host.readingcoenatio.CoenatioMark
import io.legado.app.core.host.readingcoenatio.CoenatioStage
import io.legado.app.core.host.readingcoenatio.ReadingcoenatioHost
import io.legado.app.core.host.readingcoenatio.ReadingcoenatioStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingcoenatio 共读厅状态机纯 JVM 单测。
 *
 * 判据回源派单 W-551 §C：席数钳 [2,24]、节拍钳 [1,30]、顺畅度公式、
 * 节拍 <3 抢读、同配置幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class ReadingcoenatioHostTest {

    private fun readyHost(): ReadingcoenatioHost {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(13))
        host.accept(CoenatioEvent.SetBeat(15))
        return host
    }

    // §C 初始态：未设席数，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = ReadingcoenatioHost()
        assertEquals(CoenatioStage.Empty, host.stage())
        assertEquals(ReadingcoenatioStats.Empty, host.stats())
    }

    // §C 判据①：席数低于 2 钳到 2，计 clamped。
    @Test
    fun `readers below lower bound clamps to two`() {
        val host = ReadingcoenatioHost()
        val result = host.accept(CoenatioEvent.SetReaders(0))
        assertEquals(2, result.state.spec.readers)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(CoenatioMark.CLAMPED, result.mark)
    }

    // §C 判据①：席数高于 24 钳到 24，计 clamped。
    @Test
    fun `readers above upper bound clamps to twenty four`() {
        val host = ReadingcoenatioHost()
        val result = host.accept(CoenatioEvent.SetReaders(40))
        assertEquals(24, result.state.spec.readers)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据②：节拍低于 1 钳到 1，计 clamped。
    @Test
    fun `beat below lower bound clamps to one`() {
        val host = readyHost()
        val result = host.accept(CoenatioEvent.SetBeat(0))
        assertEquals(1, result.state.spec.beatInterval)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据②：节拍高于 30 钳到 30，计 clamped。
    @Test
    fun `beat above upper bound clamps to thirty`() {
        val host = readyHost()
        val result = host.accept(CoenatioEvent.SetBeat(60))
        assertEquals(30, result.state.spec.beatInterval)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据④：节拍小于 3 判定抢读，计 jostling。
    @Test
    fun `short beat marks jostling`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(13))
        val result = host.accept(CoenatioEvent.SetBeat(2))
        assertTrue(result.state.jostling)
        assertEquals(1, host.stats().jostling.toInt())
    }

    // §C 判据④：节拍恰为 3 不判抢读（阈值为严格小于）。
    @Test
    fun `beat at threshold does not mark jostling`() {
        val host = readyHost()
        val result = host.accept(CoenatioEvent.SetBeat(3))
        assertFalse(result.state.jostling)
    }

    // §C 判据③：满席满节拍，顺畅度封顶 1。
    @Test
    fun `smoothness reaches full mark at max inputs`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(24))
        val result = host.accept(CoenatioEvent.SetBeat(30))
        assertEquals(1f, result.state.smoothness, 0.0001f)
        assertFalse(result.state.jostling)
    }

    // §C 判据③：中值输入按公式 13/24*0.35 + 15/30*0.65 ≈ 0.514583。
    @Test
    fun `smoothness follows mid formula`() {
        val host = readyHost()
        assertEquals(0.514583f, host.state().smoothness, 0.0001f)
    }

    // §C 判据⑤：重复提交同一配置计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(CoenatioEvent.SetReaders(13))
        host.accept(CoenatioEvent.SetBeat(15))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §C 判据⑥：Reset 回到未设席数初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(CoenatioEvent.Reset)
        assertEquals(CoenatioStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §C 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(40))
        host.accept(CoenatioEvent.SetBeat(15))
        assertEquals(CoenatioStage.Degraded, host.stage())
    }

    // §C 判据⑥：发生抢读后宿主进入 Degraded。
    @Test
    fun `jostling state degrades stage`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(13))
        host.accept(CoenatioEvent.SetBeat(2))
        assertEquals(CoenatioStage.Degraded, host.stage())
    }

    // §C 判据⑥：配置齐全且无钳制无抢读时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(CoenatioStage.Ready, host.stage())
    }

    // §C 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(CoenatioEvent.SetReaders(40))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "jostling", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §C 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(13))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(13))
        host.accept(CoenatioEvent.SetBeat(15))
        assertEquals(2, host.stats().events.toInt())
    }

    // 边界：只设席数、节拍未设取下限 1，顺畅度 = 24/24×0.35 + 1/30×0.65 ≈ 0.3717，节拍 1 判抢读。
    @Test
    fun `readers only blends beat lower bound part`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(24))
        assertEquals(0.3717f, host.state().smoothness, 1e-3f)
        assertTrue(host.state().jostling)
    }

    // 抢读状态延续到席数事件时，席数事件只回读标记，不二次累计抢读计数。
    @Test
    fun `remaining jostling on readers event does not increment count again`() {
        val host = ReadingcoenatioHost()
        host.accept(CoenatioEvent.SetReaders(13))
        host.accept(CoenatioEvent.SetBeat(2))
        assertEquals(1, host.stats().jostling.toInt())
        host.accept(CoenatioEvent.SetReaders(14))
        assertTrue(host.state().jostling)
        assertEquals(1, host.stats().jostling.toInt())
    }
}
