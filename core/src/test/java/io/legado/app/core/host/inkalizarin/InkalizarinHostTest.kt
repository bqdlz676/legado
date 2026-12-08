package io.legado.app.core.host.inkalizarin

import io.legado.app.core.host.inkalizarin.InkalizarinHost
import io.legado.app.core.host.inkalizarin.InkalizarinStats
import io.legado.app.core.host.inkalizarin.AlizarinEvent
import io.legado.app.core.host.inkalizarin.AlizarinMark
import io.legado.app.core.host.inkalizarin.AlizarinStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkalizarin 茜素红状态机纯 JVM 单测。
 *
 * 判据回源派单 W-555 §B：茜根钳 [0,1]、明矾钳 [0,1]、牢度公式、
 * 明矾 >0.75 泛紫、同规格幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class InkalizarinHostTest {

    private fun readyHost(): InkalizarinHost {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(0.5f))
        host.accept(AlizarinEvent.SetAlum(0.5f))
        return host
    }

    // §B 初始态：未设茜根，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = InkalizarinHost()
        assertEquals(AlizarinStage.Empty, host.stage())
        assertEquals(InkalizarinStats.Empty, host.stats())
    }

    // §B 判据①：茜根浓度低于 0 钳到 0，计 clamped。
    @Test
    fun `root below lower bound clamps to zero`() {
        val host = InkalizarinHost()
        val result = host.accept(AlizarinEvent.SetRoot(-0.4f))
        assertEquals(0f, result.state.spec.rootStrength, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(AlizarinMark.CLAMPED, result.mark)
    }

    // §B 判据①：茜根浓度高于 1 钳到 1，计 clamped。
    @Test
    fun `root above upper bound clamps to one`() {
        val host = InkalizarinHost()
        val result = host.accept(AlizarinEvent.SetRoot(1.6f))
        assertEquals(1f, result.state.spec.rootStrength, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据②：明矾比例低于 0 钳到 0，计 clamped。
    @Test
    fun `alum below lower bound clamps to zero`() {
        val host = readyHost()
        val result = host.accept(AlizarinEvent.SetAlum(-0.2f))
        assertEquals(0f, result.state.spec.alumRatio, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据②：明矾比例高于 1 钳到 1，计 clamped。
    @Test
    fun `alum above upper bound clamps to one`() {
        val host = readyHost()
        val result = host.accept(AlizarinEvent.SetAlum(1.8f))
        assertEquals(1f, result.state.spec.alumRatio, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据④：明矾大于 0.75 判定泛紫，计 purpling。
    @Test
    fun `heavy alum marks purpling`() {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(0.5f))
        val result = host.accept(AlizarinEvent.SetAlum(0.9f))
        assertTrue(result.state.purpling)
        assertEquals(1, host.stats().purpling.toInt())
    }

    // §B 判据③：满量程输入牢度封顶 1。
    @Test
    fun `fastness reaches full mark at max inputs`() {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(1f))
        val result = host.accept(AlizarinEvent.SetAlum(1f))
        assertEquals(1f, result.state.fastness, 0.0001f)
        assertFalse(result.state.purpling)
    }

    // §B 判据③：中值输入按公式 0.5*0.65 + 0.5*0.35 = 0.5。
    @Test
    fun `fastness follows mid formula`() {
        val host = readyHost()
        assertEquals(0.5f, host.state().fastness, 0.0001f)
    }

    // §B 判据⑤：重复提交同一规格计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(AlizarinEvent.SetRoot(0.5f))
        host.accept(AlizarinEvent.SetAlum(0.5f))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §B 判据⑥：Reset 回到未设茜根初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(AlizarinEvent.Reset)
        assertEquals(AlizarinStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §B 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(1.6f))
        host.accept(AlizarinEvent.SetAlum(0.5f))
        assertEquals(AlizarinStage.Degraded, host.stage())
    }

    // §B 判据⑥：发生泛紫后宿主进入 Degraded。
    @Test
    fun `purpling state degrades stage`() {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(0.5f))
        host.accept(AlizarinEvent.SetAlum(0.9f))
        assertEquals(AlizarinStage.Degraded, host.stage())
    }

    // §B 判据⑥：规格齐全且无钳制无泛紫时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(AlizarinStage.Ready, host.stage())
    }

    // §B 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(AlizarinEvent.SetRoot(1.6f))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "purpling", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §B 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(0f))
        host.accept(AlizarinEvent.SetAlum(1f))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §B 判据④边界：明矾恰为 0.75 不判泛紫（严格大于）。
    @Test
    fun `alum exactly threshold does not purple`() {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(0.5f))
        val result = host.accept(AlizarinEvent.SetAlum(0.75f))
        assertFalse(result.state.purpling)
        assertEquals(0, host.stats().purpling.toInt())
    }

    // §B 边界兜底：茜根非有限浮点进 Failed，带原因；Reset 可清出。
    @Test
    fun `non finite root falls back to failed then reset clears`() {
        val host = InkalizarinHost()
        val result = host.accept(AlizarinEvent.SetRoot(Float.NaN))
        assertEquals(AlizarinStage.Failed, host.stage())
        assertEquals(AlizarinMark.FAILED, result.mark)
        assertNotNull(result.reason)
        host.accept(AlizarinEvent.Reset)
        assertEquals(AlizarinStage.Empty, host.stage())
    }

    // §B 边界兜底：明矾非有限浮点进 Failed。
    @Test
    fun `non finite alum falls back to failed`() {
        val host = InkalizarinHost()
        val result = host.accept(AlizarinEvent.SetAlum(Float.POSITIVE_INFINITY))
        assertEquals(AlizarinStage.Failed, host.stage())
        assertEquals(AlizarinMark.FAILED, result.mark)
        assertNotNull(result.reason)
    }

    // 半设规格：只设茜根时明矾回落 0，牢度按 0.5×0.65 计，不判泛紫。
    @Test
    fun `partial spec state and fastness`() {
        val host = InkalizarinHost()
        host.accept(AlizarinEvent.SetRoot(0.5f))
        assertEquals(0.5f, host.state().spec.rootStrength, 0.0001f)
        assertEquals(0f, host.state().spec.alumRatio, 0.0001f)
        assertEquals(0.325f, host.state().fastness, 0.0001f)
        assertFalse(host.state().purpling)
    }

    // Failed 原因文案：茜根非有限值带字段名回源。
    @Test
    fun `failed reason names root field`() {
        val host = InkalizarinHost()
        val result = host.accept(AlizarinEvent.SetRoot(Float.NaN))
        assertTrue(result.reason!!.contains("茜根浓度"))
    }
}
