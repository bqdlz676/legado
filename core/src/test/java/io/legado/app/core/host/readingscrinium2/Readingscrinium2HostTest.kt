package io.legado.app.core.host.readingscrinium2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 书匣室状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class Readingscrinium2HostTest {

    private fun fresh(seed: ScriniumSpec = ScriniumSpec(capsuleCount = 5, sealLevel = 0.3f)) =
        Readingscrinium2Host(seed)

    @Test
    fun `fresh host starts empty with seed seal`() {
        val h = fresh()
        assertEquals(ScriniumStage.Empty, h.stage)
        assertEquals(0, h.state.capsules)
        assertEquals(0.3f, h.state.seal, 1e-6f)
        assertEquals(5, h.state.spec.capsuleCount)
    }

    @Test
    fun `capsuleCount outside one eighty is clamped`() {
        val low = fresh(ScriniumSpec(capsuleCount = 0, sealLevel = 0.3f))
        assertEquals(1, low.state.spec.capsuleCount)
        val high = fresh(ScriniumSpec(capsuleCount = 99, sealLevel = 0.3f))
        assertEquals(80, high.state.spec.capsuleCount)
    }

    @Test
    fun `sealLevel outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Readingscrinium2Event.SetSeal(-0.2f))
        assertEquals(0f, h.state.seal, 1e-6f)
        h.dispatch(Readingscrinium2Event.SetSeal(1.3f))
        assertEquals(1f, h.state.seal, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ScriniumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `store caps at capsuleCount`() {
        val h = fresh(ScriniumSpec(capsuleCount = 3, sealLevel = 0.3f))
        repeat(4) { h.dispatch(Readingscrinium2Event.Store) }
        assertEquals(3, h.state.capsules)
    }

    @Test
    fun `reaching full enters sealed`() {
        val h = fresh(ScriniumSpec(capsuleCount = 2, sealLevel = 0.3f))
        h.dispatch(Readingscrinium2Event.Store)
        assertEquals(ScriniumStage.Stored, h.stage)
        h.dispatch(Readingscrinium2Event.Store)
        assertEquals(ScriniumStage.Sealed, h.stage)
        assertEquals(ScriniumMark.SEALED, h.lastMark)
        assertEquals(1, h.stats.sealedCount)
    }

    @Test
    fun `repeated identical seal is idempotent`() {
        val h = fresh()
        h.dispatch(Readingscrinium2Event.SetSeal(0.3f))
        h.dispatch(Readingscrinium2Event.SetSeal(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ScriniumMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `four stages empty stored sealed opened are reachable`() {
        val h = fresh(ScriniumSpec(capsuleCount = 2, sealLevel = 0.3f))
        assertEquals(ScriniumStage.Empty, h.stage)
        h.dispatch(Readingscrinium2Event.Store)
        assertEquals(ScriniumStage.Stored, h.stage)
        h.dispatch(Readingscrinium2Event.Store)
        assertEquals(ScriniumStage.Sealed, h.stage)
        h.dispatch(Readingscrinium2Event.Unseal)
        assertEquals(ScriniumStage.Opened, h.stage)
    }

    @Test
    fun `lower edge count one seal zero`() {
        val h = fresh(ScriniumSpec(capsuleCount = 1, sealLevel = 0f))
        h.dispatch(Readingscrinium2Event.Store)
        assertEquals(1, h.state.capsules)
        assertEquals(0f, h.state.seal, 1e-6f)
        assertEquals(ScriniumStage.Sealed, h.stage)
    }

    @Test
    fun `upper edge count eighty seal one`() {
        val h = fresh(ScriniumSpec(capsuleCount = 80, sealLevel = 1f))
        assertEquals(80, h.state.spec.capsuleCount)
        assertEquals(1f, h.state.seal, 1e-6f)
    }

    @Test
    fun `non finite seal enters invalid`() {
        val h = fresh()
        h.dispatch(Readingscrinium2Event.SetSeal(Float.NaN))
        assertEquals(ScriniumMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.seal.isNaN())
    }

    @Test
    fun `unseal from non sealed is rejected`() {
        val h = fresh()
        h.dispatch(Readingscrinium2Event.Unseal)
        assertEquals(ScriniumMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ScriniumStage.Empty, h.stage)
    }

    @Test
    fun `unseal from stored is rejected and keeps capsules`() {
        val h = fresh(ScriniumSpec(capsuleCount = 3, sealLevel = 0.3f))
        h.dispatch(Readingscrinium2Event.Store)
        h.dispatch(Readingscrinium2Event.Unseal)
        assertEquals(ScriniumMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ScriniumStage.Stored, h.stage)
        assertEquals(1, h.state.capsules)
    }

    @Test
    fun `reset lands capsules zero but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Readingscrinium2Event.Store)
        h.dispatch(Readingscrinium2Event.SetSeal(0.8f))
        h.dispatch(Readingscrinium2Event.Reset)
        assertEquals(0, h.state.capsules)
        assertEquals(ScriniumStage.Empty, h.stage)
        assertEquals(0.3f, h.state.seal, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Readingscrinium2Event.SetSeal(1.3f))
        h.dispatch(Readingscrinium2Event.Store)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Readingscrinium2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Readingscrinium2Stats.Empty.bump("successCount")
        val c = Readingscrinium2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Readingscrinium2Stats.Empty.merge(a))
        assertTrue(Readingscrinium2Stats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：入匣 + 设封缄两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = fresh()
        h.dispatch(Readingscrinium2Event.Store)
        h.dispatch(Readingscrinium2Event.SetSeal(0.6f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：匣容 3 连入两匣，在册 2 未满，仍落 Stored，未触发封缄。
    @Test
    fun `two stores below capacity stay stored`() {
        val h = fresh(ScriniumSpec(capsuleCount = 3, sealLevel = 0.3f))
        h.dispatch(Readingscrinium2Event.Store)
        h.dispatch(Readingscrinium2Event.Store)
        assertEquals(2, h.state.capsules)
        assertEquals(ScriniumStage.Stored, h.stage)
        assertEquals(0, h.stats.sealedCount)
    }
}
