package io.legado.app.core.host.inkverdigris2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铜绿墨状态机单测：逐条对照派单判据，浮点断言用 1e-6f 容差，期望在左；改坏行为即变红。
 */
class InkverdigrisHostTest {

    private fun host() = InkverdigrisHost(VerdigrisSpec(0.5f, 0.3f))

    @Test
    fun `判据1 氧化比小于0抛IllegalArgumentException`() {
        var thrown = false
        try {
            VerdigrisSpec(-0.1f, 0.3f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 氧化比大于1抛IllegalArgumentException`() {
        var thrown = false
        try {
            VerdigrisSpec(1.1f, 0.3f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 边界0f与1f合法`() {
        assertEquals(0f, VerdigrisSpec(0f, 0.3f).oxidationRatio, 1e-6f)
        assertEquals(1f, VerdigrisSpec(1f, 0.3f).oxidationRatio, 1e-6f)
    }

    @Test
    fun `判据2 盐析比小于0抛IllegalArgumentException`() {
        var thrown = false
        try {
            VerdigrisSpec(0.5f, -0.1f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 盐析比大于1抛IllegalArgumentException`() {
        var thrown = false
        try {
            VerdigrisSpec(0.5f, 1.1f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 边界0f与1f合法`() {
        assertEquals(0f, VerdigrisSpec(0.5f, 0f).saltRatio, 1e-6f)
        assertEquals(1f, VerdigrisSpec(0.5f, 1f).saltRatio, 1e-6f)
    }

    @Test
    fun `判据3 派生量按公式氧化0.8盐析0.5得0.686`() {
        val h = InkverdigrisHost(VerdigrisSpec(0.8f, 0.5f))
        assertEquals(0.686f, h.state.patina, 1e-6f)
    }

    @Test
    fun `判据3 满氧化满盐析不超过1`() {
        val h = InkverdigrisHost(VerdigrisSpec(1f, 1f))
        assertEquals(0.94f, h.state.patina, 1e-6f)
        assertTrue(h.state.patina <= 1f)
    }

    @Test
    fun `判据4 包浆超过0.55封釉转入Patina`() {
        val h = InkverdigrisHost(VerdigrisSpec(1f, 1f))
        h.dispatch(InkverdigrisEvent.Seal)
        assertTrue(h.state.sealed)
        assertEquals(InkverdigrisStage.Patina, h.state.stage)
    }

    @Test
    fun `判据4 包浆低于0.55不封釉留在Oxidizing`() {
        val h = InkverdigrisHost(VerdigrisSpec(0.2f, 0f))
        h.dispatch(InkverdigrisEvent.Seal)
        assertFalse(h.state.sealed)
        assertEquals(InkverdigrisStage.Oxidizing, h.state.stage)
    }

    @Test
    fun `判据5 同参重复下发幂等不改状态`() {
        val h = host()
        val before = h.state
        h.dispatch(InkverdigrisEvent.SetOxidation(0.5f))
        assertEquals(before, h.state)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `判据5 不同参落改并计成功`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetSalt(0.8f))
        assertEquals(0.8f, h.state.spec.saltRatio, 1e-6f)
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `判据6 四态穷尽FreshOxidizingPatinaReset`() {
        val fresh = InkverdigrisHost(VerdigrisSpec(0f, 0f))
        assertEquals(InkverdigrisStage.Fresh, fresh.state.stage)
        val h = host()
        assertEquals(InkverdigrisStage.Oxidizing, h.state.stage)
        h.dispatch(InkverdigrisEvent.SetOxidation(1f))
        h.dispatch(InkverdigrisEvent.Seal)
        assertEquals(InkverdigrisStage.Patina, h.state.stage)
        h.dispatch(InkverdigrisEvent.Reset)
        assertEquals(InkverdigrisStage.Reset, h.state.stage)
    }

    @Test
    fun `复位后包浆归零未封釉`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.Reset)
        assertEquals(0f, h.state.patina, 1e-6f)
        assertFalse(h.state.sealed)
    }

    @Test
    fun `快照与当前状态一致`() {
        val h = host()
        h.dispatch(InkverdigrisEvent.SetSalt(0.4f))
        assertEquals(h.state, h.snapshot())
    }
}
