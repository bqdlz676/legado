package io.legado.app.core.host.inkdutchpink

import io.legado.app.core.host.inkdutchpink.DutchpinkEvent
import io.legado.app.core.host.inkdutchpink.DutchpinkMark
import io.legado.app.core.host.inkdutchpink.DutchpinkStage
import io.legado.app.core.host.inkdutchpink.InkdutchpinkHost
import io.legado.app.core.host.inkdutchpink.InkdutchpinkStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkdutchpink 荷兰粉状态机纯 JVM 单测。
 *
 * 判据回源派单 W-551 §B：双端钳 [0,1]、暖粉公式、白垩 >0.8 泛碱、
 * 同配比幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class InkdutchpinkHostTest {

    private fun readyHost(): InkdutchpinkHost {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(0.5f))
        host.accept(DutchpinkEvent.SetChalk(0.5f))
        return host
    }

    // §B 初始态：未设茜素底，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = InkdutchpinkHost()
        assertEquals(DutchpinkStage.Empty, host.stage())
        assertEquals(InkdutchpinkStats.Empty, host.stats())
    }

    // §B 判据①：茜素底低于 0 钳到 0，计 clamped。
    @Test
    fun `base below lower bound clamps to zero`() {
        val host = InkdutchpinkHost()
        val result = host.accept(DutchpinkEvent.SetBase(-0.4f))
        assertEquals(0f, result.state.spec.madderBase, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(DutchpinkMark.CLAMPED, result.mark)
    }

    // §B 判据①：茜素底高于 1 钳到 1，计 clamped。
    @Test
    fun `base above upper bound clamps to one`() {
        val host = InkdutchpinkHost()
        val result = host.accept(DutchpinkEvent.SetBase(1.6f))
        assertEquals(1f, result.state.spec.madderBase, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据②：白垩量低于 0 钳到 0，计 clamped。
    @Test
    fun `chalk below lower bound clamps to zero`() {
        val host = readyHost()
        val result = host.accept(DutchpinkEvent.SetChalk(-0.2f))
        assertEquals(0f, result.state.spec.chalkLoad, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据②：白垩量高于 1 钳到 1，计 clamped。
    @Test
    fun `chalk above upper bound clamps to one`() {
        val host = readyHost()
        val result = host.accept(DutchpinkEvent.SetChalk(2f))
        assertEquals(1f, result.state.spec.chalkLoad, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §B 判据④：白垩量大于 0.8 判定泛碱，计 chalky。
    @Test
    fun `heavy chalk marks chalky`() {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(0.5f))
        val result = host.accept(DutchpinkEvent.SetChalk(0.95f))
        assertTrue(result.state.chalky)
        assertEquals(1, host.stats().chalky.toInt())
    }

    // §B 判据④：白垩量恰为 0.8 不判泛碱（阈值为严格大于）。
    @Test
    fun `chalk at threshold does not mark chalky`() {
        val host = readyHost()
        val result = host.accept(DutchpinkEvent.SetChalk(0.8f))
        assertFalse(result.state.chalky)
    }

    // §B 判据③：底满 chalk 空，暖粉封顶 1。
    @Test
    fun `warmth reaches full mark at rich base`() {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(1f))
        val result = host.accept(DutchpinkEvent.SetChalk(0f))
        assertEquals(1f, result.state.warmth, 0.0001f)
        assertFalse(result.state.chalky)
    }

    // §B 判据③：中值输入按公式 0.5*0.7 + 0.5*0.3 = 0.5。
    @Test
    fun `warmth follows mid formula`() {
        val host = readyHost()
        assertEquals(0.5f, host.state().warmth, 0.0001f)
    }

    // §B 判据⑤：重复提交同一配比计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(DutchpinkEvent.SetBase(0.5f))
        host.accept(DutchpinkEvent.SetChalk(0.5f))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §B 判据⑥：Reset 回到未设茜素底初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(DutchpinkEvent.Reset)
        assertEquals(DutchpinkStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §B 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(1.6f))
        host.accept(DutchpinkEvent.SetChalk(0.5f))
        assertEquals(DutchpinkStage.Degraded, host.stage())
    }

    // §B 判据⑥：发生泛碱后宿主进入 Degraded。
    @Test
    fun `chalky state degrades stage`() {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(0.5f))
        host.accept(DutchpinkEvent.SetChalk(0.95f))
        assertEquals(DutchpinkStage.Degraded, host.stage())
    }

    // §B 判据⑥：配比齐全且无钳制无泛碱时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(DutchpinkStage.Ready, host.stage())
    }

    // §B 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(DutchpinkEvent.SetBase(1.6f))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "chalky", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §B 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(0.5f))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §B 边界兜底：非有限浮点输入进 Failed，带原因；Reset 可清出。
    @Test
    fun `non finite input falls back to failed then reset clears`() {
        val host = InkdutchpinkHost()
        val result = host.accept(DutchpinkEvent.SetBase(Float.POSITIVE_INFINITY))
        assertEquals(DutchpinkStage.Failed, host.stage())
        assertEquals(DutchpinkMark.FAILED, result.mark)
        assertNotNull(result.reason)
        host.accept(DutchpinkEvent.Reset)
        assertEquals(DutchpinkStage.Empty, host.stage())
    }

    @Test
    fun `failed reason names base field`() {
        val host = InkdutchpinkHost()
        val result = host.accept(DutchpinkEvent.SetBase(Float.NaN))
        assertTrue(result.reason!!.contains("茜素"))
    }

    @Test
    fun `failed reason names chalk field`() {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(0.5f))
        val result = host.accept(DutchpinkEvent.SetChalk(Float.NaN))
        assertEquals(DutchpinkStage.Failed, host.stage())
        assertTrue(result.reason!!.contains("白垩"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val host = InkdutchpinkHost()
        host.accept(DutchpinkEvent.SetBase(Float.POSITIVE_INFINITY))
        val result = host.accept(DutchpinkEvent.Reset)
        assertEquals(DutchpinkStage.Empty, host.stage())
        assertEquals(null, result.reason)
        assertEquals(DutchpinkMark.OK, result.mark)
    }
}
