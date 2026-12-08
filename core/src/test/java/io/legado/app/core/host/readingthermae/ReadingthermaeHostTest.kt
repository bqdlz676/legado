package io.legado.app.core.host.readingthermae

import io.legado.app.core.host.readingthermae.ReadingthermaeHost
import io.legado.app.core.host.readingthermae.ReadingthermaeStats
import io.legado.app.core.host.readingthermae.ThermaeEvent
import io.legado.app.core.host.readingthermae.ThermaeMark
import io.legado.app.core.host.readingthermae.ThermaeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingthermae 浴场读室状态机纯 JVM 单测。
 *
 * 判据回源派单 W-561 §C：temp 钳 [10,60]、pools 钳 [1,5]、舒适度公式、
 * temp > 45 闷浊、同规格幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class ReadingthermaeHostTest {

    private fun readyHost(): ReadingthermaeHost {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetTemp(30))
        host.accept(ThermaeEvent.SetPools(3))
        return host
    }

    // §C 初始态：未设水温，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = ReadingthermaeHost()
        assertEquals(ThermaeStage.Empty, host.stage())
        assertEquals(ReadingthermaeStats.Empty, host.stats())
    }

    // §C 判据①：水温低于 10 钳到 10，计 clamped。
    @Test
    fun `temp below lower bound clamps to ten`() {
        val host = ReadingthermaeHost()
        val result = host.accept(ThermaeEvent.SetTemp(5))
        assertEquals(10, result.state.spec.waterTempC)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(ThermaeMark.CLAMPED, result.mark)
    }

    // §C 判据①：水温高于 60 钳到 60，计 clamped。
    @Test
    fun `temp above upper bound clamps to sixty`() {
        val host = readyHost()
        val result = host.accept(ThermaeEvent.SetTemp(90))
        assertEquals(60, result.state.spec.waterTempC)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据②：池数低于 1 钳到 1，计 clamped。
    @Test
    fun `pools below one clamps to one`() {
        val host = ReadingthermaeHost()
        val result = host.accept(ThermaeEvent.SetPools(0))
        assertEquals(1, result.state.spec.pools)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据②：池数高于 5 钳到 5，计 clamped。
    @Test
    fun `pools above five clamps to five`() {
        val host = readyHost()
        val result = host.accept(ThermaeEvent.SetPools(9))
        assertEquals(5, result.state.spec.pools)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §C 判据③：最低温最多池舒适度封顶 1。
    @Test
    fun `comfort reaches full mark at best inputs`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetTemp(10))
        val result = host.accept(ThermaeEvent.SetPools(5))
        assertEquals(1f, result.state.comfort, 0.0001f)
        assertFalse(result.state.stuffy)
    }

    // §C 判据③：最高温最少池舒适度 1/5*0.45 = 0.09。
    @Test
    fun `comfort stays low at worst inputs`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetTemp(60))
        val result = host.accept(ThermaeEvent.SetPools(1))
        assertEquals(0.09f, result.state.comfort, 0.0001f)
    }

    // §C 判据③：中值按公式 (30/50)*0.55 + 3/5*0.45 = 0.6。
    @Test
    fun `comfort follows mid formula`() {
        val host = readyHost()
        assertEquals(0.6f, host.state().comfort, 0.0001f)
        assertFalse(host.state().stuffy)
    }

    // §C 判据④：水温 50 大于 45 判闷浊，计 stuffy。
    @Test
    fun `hot water marks stuffy`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetPools(3))
        val result = host.accept(ThermaeEvent.SetTemp(50))
        assertTrue(result.state.stuffy)
        assertEquals(1, host.stats().stuffy.toInt())
        assertEquals(ThermaeMark.STUFFY, result.mark)
    }

    // §C 判据④：水温恰为 45 不闷浊；46 闷浊（严格大于）。
    @Test
    fun `stuffy boundary stays off at forty five`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetPools(3))
        val atLimit = host.accept(ThermaeEvent.SetTemp(45))
        assertFalse(atLimit.state.stuffy)
        val above = host.accept(ThermaeEvent.SetTemp(46))
        assertTrue(above.state.stuffy)
    }

    // §C 判据⑤：重复提交同一规格计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(ThermaeEvent.SetTemp(30))
        host.accept(ThermaeEvent.SetPools(3))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §C 判据⑥：Reset 回到未设水温初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(ThermaeEvent.Reset)
        assertEquals(ThermaeStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §C 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetTemp(90))
        host.accept(ThermaeEvent.SetPools(3))
        assertEquals(ThermaeStage.Degraded, host.stage())
    }

    // §C 判据⑥：发生闷浊后宿主进入 Degraded。
    @Test
    fun `stuffy state degrades stage`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetPools(3))
        host.accept(ThermaeEvent.SetTemp(50))
        assertEquals(ThermaeStage.Degraded, host.stage())
    }

    // §C 判据⑥：规格齐全且无钳制无闷浊时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(ThermaeStage.Ready, host.stage())
    }

    // §C 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(ThermaeEvent.SetTemp(90))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "stuffy", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §C 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetTemp(30))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §C 判据⑤：次字段缺失时重复同值不计幂等。
    @Test
    fun `single repeated field is not idempotent`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetTemp(30))
        host.accept(ThermaeEvent.SetTemp(30))
        assertEquals(0, host.stats().idempotent.toInt())
    }

    // 主路径：成对合规输入各计一次事件，events=2。
    @Test
    fun `event count accumulates on accepted pair`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetTemp(30))
        host.accept(ThermaeEvent.SetPools(3))
        assertEquals(2, host.stats().events.toInt())
    }

    // 边界：只设中位水温 30、池数未设取 1，舒适度 = 30/50×0.55 + 1/5×0.45 = 0.42，不闷浊。
    @Test
    fun `temp only blends minimum pool part`() {
        val host = ReadingthermaeHost()
        val result = host.accept(ThermaeEvent.SetTemp(30))
        assertEquals(0.42f, result.state.comfort, 0.0001f)
        assertFalse(result.state.stuffy)
    }

    @Test
    fun `repeated pools event does not re-count stuffy`() {
        val host = ReadingthermaeHost()
        host.accept(ThermaeEvent.SetPools(3))
        host.accept(ThermaeEvent.SetTemp(50))
        assertTrue(host.state().stuffy)
        assertEquals(1, host.stats().stuffy.toInt())
        host.accept(ThermaeEvent.SetPools(4))
        assertTrue(host.state().stuffy)
        assertEquals(1, host.stats().stuffy.toInt())
    }
}
