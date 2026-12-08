package io.legado.app.core.host.inklogwood

import io.legado.app.core.host.inklogwood.InklogwoodHost
import io.legado.app.core.host.inklogwood.InklogwoodStats
import io.legado.app.core.host.inklogwood.LogwoodEvent
import io.legado.app.core.host.inklogwood.LogwoodMark
import io.legado.app.core.host.inklogwood.LogwoodStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inklogwood 苏木黑状态机纯 JVM 单测。
 *
 * 判据回源派单 W-561 §B：steeps 钳 [0,12]、iron 钳 [0,1]、浓重度公式、
 * iron > 0.7 偏灰、同规格幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class InklogwoodHostTest {

    private fun readyHost(): InklogwoodHost {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(6))
        host.accept(LogwoodEvent.SetIron(0.5f))
        return host
    }

    // §B 初始态：未设浸出次数，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = InklogwoodHost()
        assertEquals(LogwoodStage.Empty, host.stage())
        assertEquals(InklogwoodStats.Empty, host.stats())
    }

    // §B 判据①：浸出次数低于 0 钳到 0，计 clamped。
    @Test
    fun `steeps below zero clamps to zero`() {
        val host = InklogwoodHost()
        val result = host.accept(LogwoodEvent.SetSteeps(-1))
        assertEquals(0, result.state.spec.steeps)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(LogwoodMark.CLAMPED, result.mark)
    }

    // §B 判据①：浸出次数高于 12 钳到 12，计 clamped。
    @Test
    fun `steeps above twelve clamps to twelve`() {
        val host = readyHost()
        val result = host.accept(LogwoodEvent.SetSteeps(20))
        assertEquals(12, result.state.spec.steeps)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据②：铁媒量低于 0 钳到 0，计 clamped。
    @Test
    fun `iron below lower bound clamps to zero`() {
        val host = InklogwoodHost()
        val result = host.accept(LogwoodEvent.SetIron(-0.2f))
        assertEquals(0f, result.state.spec.ironMordant, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据②：铁媒量高于 1 钳到 1，计 clamped。
    @Test
    fun `iron above upper bound clamps to one`() {
        val host = InklogwoodHost()
        val result = host.accept(LogwoodEvent.SetIron(1.5f))
        assertEquals(1f, result.state.spec.ironMordant, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据③：满量程输入浓重度封顶 1。
    @Test
    fun `depth reaches full mark at max inputs`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(12))
        val result = host.accept(LogwoodEvent.SetIron(1f))
        assertEquals(1f, result.state.depth, 0.0001f)
        assertFalse(result.state.greying)
    }

    // §B 判据③：零量程输入浓重度为 0。
    @Test
    fun `depth stays zero at min inputs`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(0))
        val result = host.accept(LogwoodEvent.SetIron(0f))
        assertEquals(0f, result.state.depth, 0.0001f)
    }

    // §B 判据③：中值按公式 6/12*0.65 + 0.5*0.35 = 0.5。
    @Test
    fun `depth follows mid formula`() {
        val host = readyHost()
        assertEquals(0.5f, host.state().depth, 0.0001f)
        assertFalse(host.state().greying)
    }

    // §B 判据④：铁媒 0.8 大于 0.7 判偏灰，计 greying。
    @Test
    fun `excess iron marks greying`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(6))
        val result = host.accept(LogwoodEvent.SetIron(0.8f))
        assertTrue(result.state.greying)
        assertEquals(1, host.stats().greying.toInt())
        assertEquals(LogwoodMark.GREYING, result.mark)
    }

    // §B 判据④：铁媒恰为 0.7 不偏灰；0.71 偏灰（严格大于）。
    @Test
    fun `greying boundary stays off at point seven`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(6))
        val atLimit = host.accept(LogwoodEvent.SetIron(0.7f))
        assertFalse(atLimit.state.greying)
        val above = host.accept(LogwoodEvent.SetIron(0.71f))
        assertTrue(above.state.greying)
    }

    // §B 判据⑤：重复提交同一规格计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(LogwoodEvent.SetSteeps(6))
        host.accept(LogwoodEvent.SetIron(0.5f))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §B 判据⑥：Reset 回到未设浸出初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(LogwoodEvent.Reset)
        assertEquals(LogwoodStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §B 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetIron(1.5f))
        host.accept(LogwoodEvent.SetSteeps(6))
        assertEquals(LogwoodStage.Degraded, host.stage())
    }

    // §B 判据⑥：发生偏灰后宿主进入 Degraded。
    @Test
    fun `greying state degrades stage`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(6))
        host.accept(LogwoodEvent.SetIron(0.8f))
        assertEquals(LogwoodStage.Degraded, host.stage())
    }

    // §B 判据⑥：规格齐全且无钳制无偏灰时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(LogwoodStage.Ready, host.stage())
    }

    // §B 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(LogwoodEvent.SetIron(1.5f))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "greying", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §B 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(6))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §B 判据⑤：次字段缺失时重复同值不计幂等。
    @Test
    fun `single repeated field is not idempotent`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetSteeps(6))
        host.accept(LogwoodEvent.SetSteeps(6))
        assertEquals(0, host.stats().idempotent.toInt())
    }

    // §B 边界兜底：非有限浮点输入进 Failed，带原因；Reset 可清出。
    @Test
    fun `non finite input falls back to failed then reset clears`() {
        val host = InklogwoodHost()
        val result = host.accept(LogwoodEvent.SetIron(Float.NaN))
        assertEquals(LogwoodStage.Failed, host.stage())
        assertEquals(LogwoodMark.FAILED, result.mark)
        assertNotNull(result.reason)
        host.accept(LogwoodEvent.Reset)
        assertEquals(LogwoodStage.Empty, host.stage())
    }

    // §B 边界兜底：失败原因回源铁媒字段。
    @Test
    fun `failed reason names iron field`() {
        val host = InklogwoodHost()
        val result = host.accept(LogwoodEvent.SetIron(Float.NaN))
        assertTrue(result.reason!!.contains("铁媒"))
    }

    // §B 边界兜底：Failed 后 Reset 清原因并回 OK 标记。
    @Test
    fun `reset after failed clears reason and mark`() {
        val host = InklogwoodHost()
        host.accept(LogwoodEvent.SetIron(Float.POSITIVE_INFINITY))
        val resetResult = host.accept(LogwoodEvent.Reset)
        assertEquals(LogwoodStage.Empty, host.stage())
        assertEquals(null, resetResult.reason)
        assertEquals(LogwoodMark.OK, resetResult.mark)
    }
}
