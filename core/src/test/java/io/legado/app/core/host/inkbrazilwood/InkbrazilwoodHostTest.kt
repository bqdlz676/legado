package io.legado.app.core.host.inkbrazilwood

import io.legado.app.core.host.inkbrazilwood.BrazilwoodEvent
import io.legado.app.core.host.inkbrazilwood.BrazilwoodHost
import io.legado.app.core.host.inkbrazilwood.BrazilwoodStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 巴西木红单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM，不读文件系统、网络与系统时钟。
 */
class InkbrazilwoodHostTest {

    @Test
    fun `判据1 浓度低于下限钳到0并计钳制`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(-0.2f))
        assertEquals(0f, host.state.spec.extractRatio, 1e-6f)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据1 浓度高于上限钳到1并计钳制`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(1.5f))
        assertEquals(1f, host.state.spec.extractRatio, 1e-6f)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据2 媒染低于下限钳到0并计钳制`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetMordant(-1))
        assertEquals(0, host.state.spec.mordantRounds)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据2 媒染高于上限钳到8并计钳制`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetMordant(9))
        assertEquals(8, host.state.spec.mordantRounds)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据3 满浓度满媒染艳丽度为1`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(1f))
        host.dispatch(BrazilwoodEvent.SetMordant(8))
        assertEquals(1f, host.state.scarlet, 1e-6f)
    }

    @Test
    fun `判据3 半浓度半媒染艳丽度为0点5`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(0.5f))
        host.dispatch(BrazilwoodEvent.SetMordant(4))
        assertEquals(0.5f, host.state.scarlet, 1e-6f)
    }

    @Test
    fun `判据4 媒染大于6判发褐并计数`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetMordant(7))
        assertTrue(host.state.browned)
        assertEquals(1, host.stats.brownedCount)
    }

    @Test
    fun `判据4 媒染等于6不发褐`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetMordant(6))
        assertFalse(host.state.browned)
    }

    @Test
    fun `判据5 重复相同浓度计幂等`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(0.6f))
        host.dispatch(BrazilwoodEvent.SetExtract(0.6f))
        assertEquals(1, host.stats.idempotentCount)
    }

    @Test
    fun `判据6 初始为Empty态`() {
        val host = BrazilwoodHost()
        assertEquals(BrazilwoodStage.Empty, host.stage)
    }

    @Test
    fun `判据6 干净取值落Ready态`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(0.5f))
        host.dispatch(BrazilwoodEvent.SetMordant(4))
        assertEquals(BrazilwoodStage.Ready, host.stage)
    }

    @Test
    fun `判据6 有钳制落Degraded态`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(1.5f))
        assertEquals(BrazilwoodStage.Degraded, host.stage)
    }

    @Test
    fun `复位回到Empty且事件统计不清零`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetMordant(3))
        host.dispatch(BrazilwoodEvent.Reset)
        assertEquals(BrazilwoodStage.Empty, host.stage)
        assertEquals(2, host.stats.eventTotal)
        assertEquals(0f, host.state.scarlet, 1e-6f)
    }

    @Test
    fun `浓度NaN落Failed并拒收后续常规事件`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(Float.NaN))
        assertEquals(BrazilwoodStage.Failed, host.stage)
        host.dispatch(BrazilwoodEvent.SetMordant(2))
        assertEquals(1, host.stats.rejectedCount)
        host.dispatch(BrazilwoodEvent.Reset)
        assertEquals(BrazilwoodStage.Empty, host.stage)
    }

    @Test
    fun `infinite extract clamps to one and does not fail`() {
        // 现状口径：非有限守卫只拦 NaN，Inf 走钳制落到上限 1，不落 Failed。
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetExtract(Float.POSITIVE_INFINITY))
        assertEquals(1f, host.state.spec.extractRatio, 1e-6f)
        assertFalse(host.stage == BrazilwoodStage.Failed)
    }

    @Test
    fun `repeat same mordant counts idempotent`() {
        val host = BrazilwoodHost()
        host.dispatch(BrazilwoodEvent.SetMordant(4))
        host.dispatch(BrazilwoodEvent.SetMordant(4))
        assertEquals(1, host.stats.idempotentCount)
    }
}
