package io.legado.app.core.host.shelfstylobate

import io.legado.app.core.host.shelfstylobate.ShelfstylobateHost
import io.legado.app.core.host.shelfstylobate.ShelfstylobateStats
import io.legado.app.core.host.shelfstylobate.StylobateEvent
import io.legado.app.core.host.shelfstylobate.StylobateMark
import io.legado.app.core.host.shelfstylobate.StylobateStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfstylobate 柱座台状态机纯 JVM 单测。
 *
 * 判据回源派单 W-551 §A：进深钳 [50,1200]、阶数钳 [1,5]、找平度公式、
 * 阶数 <2 沉降、同规格幂等、四态显式。断言按字段全等比对，改坏即红。
 */
class ShelfstylobateHostTest {

    private fun readyHost(): ShelfstylobateHost {
        val host = ShelfstylobateHost()
        host.accept(StylobateEvent.SetDepth(600f))
        host.accept(StylobateEvent.SetSteps(3))
        return host
    }

    // §A 初始态：未设台面，统计全零。
    @Test
    fun `initial state is empty with zero stats`() {
        val host = ShelfstylobateHost()
        assertEquals(StylobateStage.Empty, host.stage())
        assertEquals(ShelfstylobateStats.Empty, host.stats())
    }

    // §A 判据①：进深低于 50 钳到 50，计 clamped。
    @Test
    fun `depth below lower bound clamps to fifty`() {
        val host = ShelfstylobateHost()
        val result = host.accept(StylobateEvent.SetDepth(10f))
        assertEquals(50f, result.state.spec.deckDepthMm, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
        assertEquals(StylobateMark.CLAMPED, result.mark)
    }

    // §A 判据①：进深高于 1200 钳到 1200，计 clamped。
    @Test
    fun `depth above upper bound clamps to twelve hundred`() {
        val host = ShelfstylobateHost()
        val result = host.accept(StylobateEvent.SetDepth(3000f))
        assertEquals(1200f, result.state.spec.deckDepthMm, 0.0001f)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据②：阶数低于 1 钳到 1，计 clamped。
    @Test
    fun `steps below one clamps to one`() {
        val host = readyHost()
        val result = host.accept(StylobateEvent.SetSteps(0))
        assertEquals(1, result.state.spec.stepCount)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据②：阶数高于 5 钳到 5，计 clamped。
    @Test
    fun `steps above five clamps to five`() {
        val host = readyHost()
        val result = host.accept(StylobateEvent.SetSteps(9))
        assertEquals(5, result.state.spec.stepCount)
        assertEquals(1, host.stats().clamped.toInt())
    }

    // §A 判据④：阶数小于 2 判定沉降，计 subsided。
    @Test
    fun `single step count marks subsided`() {
        val host = ShelfstylobateHost()
        host.accept(StylobateEvent.SetDepth(600f))
        val result = host.accept(StylobateEvent.SetSteps(1))
        assertTrue(result.state.subsided)
        assertEquals(1, host.stats().subsided.toInt())
    }

    // §A 判据③：满量程输入找平度封顶 1。
    @Test
    fun `levelness reaches full mark at max inputs`() {
        val host = ShelfstylobateHost()
        host.accept(StylobateEvent.SetDepth(1200f))
        val result = host.accept(StylobateEvent.SetSteps(5))
        assertEquals(1f, result.state.levelness, 0.0001f)
        assertFalse(result.state.subsided)
    }

    // §A 判据③：中值输入按公式 0.5*0.55 + 0.6*0.45 = 0.545。
    @Test
    fun `levelness follows mid formula`() {
        val host = readyHost()
        assertEquals(0.545f, host.state().levelness, 0.0001f)
    }

    // §A 判据⑤：重复提交同一规格计 idempotent。
    @Test
    fun `repeat same pair counts idempotent`() {
        val host = readyHost()
        host.accept(StylobateEvent.SetDepth(600f))
        host.accept(StylobateEvent.SetSteps(3))
        assertEquals(2, host.stats().idempotent.toInt())
    }

    // §A 判据⑥：Reset 回到未设台面初始态，累计统计不清零。
    @Test
    fun `reset returns to empty while stats persist`() {
        val host = readyHost()
        host.accept(StylobateEvent.Reset)
        assertEquals(StylobateStage.Empty, host.stage())
        assertTrue(host.stats().events > 0)
    }

    // §A 判据⑥：发生钳制后宿主进入 Degraded。
    @Test
    fun `clamped input degrades stage`() {
        val host = ShelfstylobateHost()
        host.accept(StylobateEvent.SetDepth(3000f))
        host.accept(StylobateEvent.SetSteps(3))
        assertEquals(StylobateStage.Degraded, host.stage())
    }

    // §A 判据⑥：发生沉降后宿主进入 Degraded。
    @Test
    fun `subsided state degrades stage`() {
        val host = ShelfstylobateHost()
        host.accept(StylobateEvent.SetDepth(600f))
        host.accept(StylobateEvent.SetSteps(1))
        assertEquals(StylobateStage.Degraded, host.stage())
    }

    // §A 判据⑥：规格齐全且无钳制无沉降时为 Ready。
    @Test
    fun `healthy pair reaches ready stage`() {
        val host = readyHost()
        assertEquals(StylobateStage.Ready, host.stage())
    }

    // §A 统计：快照键名固定，计数与累加器一致。
    @Test
    fun `stats snapshot carries fixed keys and counts`() {
        val host = readyHost()
        host.accept(StylobateEvent.SetDepth(3000f))
        val snapshot = host.stats().snapshot()
        assertEquals(setOf("events", "clamped", "subsided", "idempotent"), snapshot.keys)
        assertEquals(1, snapshot["clamped"])
        assertTrue(snapshot["events"]!! >= 3)
    }

    // §A 判据①②：区间内输入不计钳制。
    @Test
    fun `in range input does not clamp`() {
        val host = ShelfstylobateHost()
        host.accept(StylobateEvent.SetDepth(600f))
        assertEquals(0, host.stats().clamped.toInt())
    }

    // §A 边界兜底：非有限浮点输入进 Failed，带原因；Reset 可清出。
    @Test
    fun `non finite input falls back to failed then reset clears`() {
        val host = ShelfstylobateHost()
        val result = host.accept(StylobateEvent.SetDepth(Float.NaN))
        assertEquals(StylobateStage.Failed, host.stage())
        assertEquals(StylobateMark.FAILED, result.mark)
        assertNotNull(result.reason)
        host.accept(StylobateEvent.Reset)
        assertEquals(StylobateStage.Empty, host.stage())
    }
}
