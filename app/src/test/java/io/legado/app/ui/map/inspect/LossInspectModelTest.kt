package io.legado.app.ui.map.inspect

import io.legado.app.core.host.battleloss.BattlelossStage
import io.legado.app.core.host.battleloss.Verdict
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 战损推演面板模型单测：状态流转 / 平方律余量边界 / 桥确实被调 / 空态 / Failed reason。
 *
 * 断言经 [LossInspectModel] → [LossInspectBridge] 打到 core
 * [io.legado.app.core.host.battleloss.BattlelossHost]；剩余兵力按 core 公式手算，容差 1e-3。
 * 本类不证明壳层 `CombatResolver` 损耗池分摊口径等价——两者模型不同，互不替换。
 */
class LossInspectModelTest {

    private val fixedClock = object : ClockPort {
        override fun nowMillis(): Long = 1000L
    }

    private fun model() = LossInspectModel(LossInspectBridge(fixedClock))

    @Test
    fun `stronger side wins with square law remainder`() {
        val m = model()
        val view = m.estimate(LossInput("100", "50", "1.0", "1.0"))
        assertEquals(BattlelossStage.Ready, view.stage)
        assertEquals(Verdict.AWon, view.verdict)
        assertEquals(86.6025, view.aRemaining, 1e-3)
        assertEquals(0.0, view.bRemaining, 1e-9)
    }

    @Test
    fun `weaker side loses and is annihilated`() {
        val m = model()
        val view = m.estimate(LossInput("50", "100", "1.0", "1.0"))
        assertEquals(BattlelossStage.Ready, view.stage)
        assertEquals(Verdict.BWon, view.verdict)
        assertEquals(0.0, view.aRemaining, 1e-9)
        assertEquals(86.6025, view.bRemaining, 1e-3)
    }

    @Test
    fun `bridge probe and resolved counts advance`() {
        val bridge = LossInspectBridge(fixedClock)
        val m = LossInspectModel(bridge)
        assertEquals(0, bridge.stats().snapshot().probes)
        m.estimate(LossInput("100", "50", "1.0", "1.0"))
        val snap = bridge.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(1, snap.resolved)
        assertEquals(0, snap.misses)
    }

    @Test
    fun `both sides zero yields empty state`() {
        val m = model()
        val view = m.estimate(LossInput("0", "0", "1.0", "1.0"))
        assertEquals(BattlelossStage.Empty, view.stage)
        assertNull(view.verdict)
    }

    @Test
    fun `negative force fails through core`() {
        val m = model()
        val view = m.estimate(LossInput("-1", "50", "1.0", "1.0"))
        assertEquals(BattlelossStage.Failed, view.stage)
        assertNull(view.verdict)
        assertTrueReason(view.reason, "force")
    }

    @Test
    fun `non positive power fails through core`() {
        val m = model()
        val view = m.estimate(LossInput("100", "50", "0.0", "1.0"))
        assertEquals(BattlelossStage.Failed, view.stage)
        assertTrueReason(view.reason, "power")
    }

    @Test
    fun `unparsable input fails locally without host probe`() {
        val bridge = LossInspectBridge(fixedClock)
        val m = LossInspectModel(bridge)
        val view = m.estimate(LossInput("abc", "50", "1.0", "1.0"))
        assertNull(view.stage)
        assertTrueReason(view.reason, "无法解析")
        assertEquals(0, bridge.stats().snapshot().probes)
    }

    private fun assertTrueReason(reason: String?, needle: String) {
        org.junit.Assert.assertTrue("reason should contain $needle, got $reason", reason?.contains(needle) == true)
    }
}
