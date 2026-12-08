package io.legado.app.core.host.skinblend

import io.legado.app.core.host.skinblend.BlendEvent
import io.legado.app.core.host.skinblend.BlendMark
import io.legado.app.core.host.skinblend.BlendStage
import io.legado.app.core.host.skinblend.SkinblendHost
import io.legado.app.core.host.skinblend.SkinblendStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 皮肤混算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * A = 0x102030（16,32,48），B = 0xA0B0C0（160,176,192）。
 */
class SkinblendHostTest {

    private val a = 0x102030
    private val b = 0xA0B0C0

    private fun mix(weight: Float, nowMs: Long = 1000L): SkinblendHost {
        val h = SkinblendHost()
        h.dispatch(BlendEvent.Mix(a = a, b = b, weight = weight, nowMs = nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with no blends`() {
        val h = SkinblendHost()
        assertEquals(BlendStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.totalMixes)
    }

    @Test
    fun `weight zero returns color a exactly`() {
        val h = mix(0f)
        val r = h.state.entries[0]
        assertEquals(16, r.red)
        assertEquals(32, r.green)
        assertEquals(48, r.blue)
        assertEquals(a, r.packed)
        assertEquals(BlendMark.PLAIN, r.mark)
    }

    @Test
    fun `weight one returns color b exactly`() {
        val h = mix(1f)
        val r = h.state.entries[0]
        assertEquals(160, r.red)
        assertEquals(176, r.green)
        assertEquals(192, r.blue)
        assertEquals(b, r.packed)
    }

    @Test
    fun `half weight averages the two channels`() {
        val h = mix(0.5f)
        val r = h.state.entries[0]
        assertEquals(88, r.red)
        assertEquals(104, r.green)
        assertEquals(120, r.blue)
    }

    @Test
    fun `quarter weight moves one quarter toward b`() {
        val h = mix(0.25f)
        val r = h.state.entries[0]
        assertEquals(52, r.red)
        assertEquals(68, r.green)
        assertEquals(84, r.blue)
    }

    @Test
    fun `result packed equals reconstructed rgb`() {
        val h = mix(0.5f)
        val r = h.state.entries[0]
        val rebuilt = (r.red shl 16) or (r.green shl 8) or r.blue
        assertEquals(rebuilt, r.packed)
    }

    @Test
    fun `accepted blend reaches ready stage`() {
        val h = mix(0.5f)
        assertEquals(BlendStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `weight above one clamps to one and returns b`() {
        val h = mix(1.6f)
        val r = h.state.entries[0]
        assertEquals(1f, r.weight, 1e-6f)
        assertEquals(160, r.red)
        assertEquals(192, r.blue)
        assertEquals(BlendMark.WEIGHT_CLAMPED, r.mark)
        assertEquals(BlendStage.Degraded, h.stage)
        assertEquals(1, h.stats.weightClampedCount)
    }

    @Test
    fun `weight below zero clamps to zero and returns a`() {
        val h = mix(-0.4f)
        val r = h.state.entries[0]
        assertEquals(0f, r.weight, 1e-6f)
        assertEquals(16, r.red)
        assertEquals(48, r.blue)
        assertEquals(1, h.stats.weightClampedCount)
    }

    @Test
    fun `every output channel stays within zero to two fifty five`() {
        val h = mix(0.73f)
        val r = h.state.entries[0]
        assertTrue(r.red in 0..255)
        assertTrue(r.green in 0..255)
        assertTrue(r.blue in 0..255)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = mix(0.5f)
        h.dispatch(BlendEvent.Reset)
        assertEquals(BlendStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `negative packed color is rejected`() {
        val h = SkinblendHost()
        h.dispatch(BlendEvent.Mix(a = -1, b = b, weight = 0.5f, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BlendMark.REJECTED, h.lastMark)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `packed color above white is rejected`() {
        val h = SkinblendHost()
        h.dispatch(BlendEvent.Mix(a = a, b = 0x1000000, weight = 0.5f, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BlendStage.Empty, h.stage)
    }

    @Test
    fun `nan weight moves host to failed stage`() {
        val h = SkinblendHost()
        h.dispatch(BlendEvent.Mix(a = a, b = b, weight = Float.NaN, nowMs = 1L))
        assertEquals(BlendStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `infinite weight moves host to failed stage`() {
        val h = SkinblendHost()
        h.dispatch(BlendEvent.Mix(a = a, b = b, weight = Float.POSITIVE_INFINITY, nowMs = 1L))
        assertEquals(BlendStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        // -∞ 同为非有限，同样拒收
        val neg = SkinblendHost()
        neg.dispatch(BlendEvent.Mix(a = a, b = b, weight = Float.NEGATIVE_INFINITY, nowMs = 1L))
        assertEquals(BlendStage.Failed, neg.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = mix(1.6f)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["weightClampedCount"])
        val emptySnap = SkinblendStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：色值 0x000000 为打包色下限等号合法，参与混算不拒入。
    @Test
    fun `black zero lower bound color accepted`() {
        val h = SkinblendHost()
        h.dispatch(BlendEvent.Mix(a = 0x000000, b = b, weight = 0.5f, nowMs = 1L))
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.state.entries.size)
    }

    // 边界：色值 0xFFFFFF 为打包色上限等号合法，参与混算不拒入。
    @Test
    fun `white upper bound color accepted`() {
        val h = SkinblendHost()
        h.dispatch(BlendEvent.Mix(a = a, b = 0xFFFFFF, weight = 0.5f, nowMs = 1L))
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.state.entries.size)
    }
}
