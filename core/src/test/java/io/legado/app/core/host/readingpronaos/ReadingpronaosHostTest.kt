package io.legado.app.core.host.readingpronaos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 前殿纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpronaosHostTest {

    private fun host() = ReadingpronaosHost()

    private fun doors(h: ReadingpronaosHost, n: Int) {
        h.dispatch(PronaosEvent.SetDoors(n))
    }

    private fun depth(h: ReadingpronaosHost, v: Float) {
        h.dispatch(PronaosEvent.SetDepth(v))
    }

    @Test
    fun `initial state empty with zero throughput`() {
        val h = host()
        assertFalse(h.state.congested)
        assertEquals(0f, h.state.throughput, 1e-6f)
        assertEquals(1, h.state.spec.doorways)
        assertEquals(1f, h.state.spec.forecourtDepthM, 1e-6f)
        assertEquals(PronaosStage.Empty, h.stage)
    }

    @Test
    fun `set doors ready with plain mark`() {
        val h = host()
        doors(h, 6)
        assertEquals(6, h.state.spec.doorways)
        assertEquals(PronaosMark.PLAIN, h.lastMark)
        assertEquals(PronaosStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.2975f, h.state.throughput, 1e-6f)
    }

    @Test
    fun `set depth ready and raises throughput`() {
        val h = host()
        doors(h, 6)
        depth(h, 10f)
        assertEquals(10f, h.state.spec.forecourtDepthM, 1e-6f)
        assertFalse(h.state.congested)
        assertEquals(PronaosStage.Ready, h.stage)
        assertEquals(0.5f, h.state.throughput, 1e-6f)
    }

    @Test
    fun `doors below min clamped to one`() {
        val h = host()
        doors(h, 0)
        assertEquals(1, h.state.spec.doorways)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PronaosMark.CLAMPED, h.lastMark)
        assertEquals(PronaosStage.Degraded, h.stage)
    }

    @Test
    fun `doors above max clamped to twelve`() {
        val h = host()
        doors(h, 20)
        assertEquals(12, h.state.spec.doorways)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PronaosStage.Degraded, h.stage)
    }

    @Test
    fun `depth below min clamped to one`() {
        val h = host()
        doors(h, 6)
        depth(h, 0.5f)
        assertEquals(1f, h.state.spec.forecourtDepthM, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PronaosMark.CLAMPED, h.lastMark)
        assertEquals(PronaosStage.Degraded, h.stage)
    }

    @Test
    fun `depth above max clamped to twenty`() {
        val h = host()
        doors(h, 6)
        depth(h, 30f)
        assertEquals(20f, h.state.spec.forecourtDepthM, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PronaosStage.Degraded, h.stage)
    }

    @Test
    fun `single door congestes and degrades`() {
        val h = host()
        doors(h, 1)
        assertTrue(h.state.congested)
        assertEquals(1, h.stats.congestedCount)
        assertEquals(PronaosMark.CONGESTED, h.lastMark)
        assertEquals(PronaosStage.Degraded, h.stage)
    }

    @Test
    fun `two doors stay uncongested`() {
        val h = host()
        doors(h, 2)
        assertFalse(h.state.congested)
        assertEquals(0, h.stats.congestedCount)
        assertEquals(PronaosStage.Ready, h.stage)
    }

    @Test
    fun `repeat same values idempotent`() {
        val h = host()
        doors(h, 6)
        depth(h, 10f)
        doors(h, 6)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(PronaosMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `depth before doors rejected stays empty`() {
        val h = host()
        depth(h, 10f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PronaosMark.REJECTED, h.lastMark)
        assertEquals(PronaosStage.Empty, h.stage)
    }

    @Test
    fun `nan depth fails invalid`() {
        val h = host()
        doors(h, 6)
        depth(h, Float.NaN)
        assertEquals(PronaosMark.INVALID, h.lastMark)
        assertEquals(PronaosStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite depth fails invalid`() {
        val h = host()
        doors(h, 6)
        depth(h, Float.POSITIVE_INFINITY)
        assertEquals(PronaosStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        doors(h, 1)
        depth(h, 5f)
        h.dispatch(PronaosEvent.Reset)
        assertFalse(h.state.congested)
        assertEquals(0f, h.state.throughput, 1e-6f)
        assertEquals(PronaosStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max throughput reaches one`() {
        val h = host()
        doors(h, 12)
        depth(h, 20f)
        assertEquals(1f, h.state.throughput, 1e-6f)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        doors(h, 6)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["congestedCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    // 主路径：设门数 + 设进深两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        doors(h, 6)
        depth(h, 10f)
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅门数 12、进深未设取 1，通行 = 12/12×0.55 + 1/20×0.45 = 0.5725；门数不小于 2 不拥堵。
    @Test
    fun `doors only blends minimum depth part`() {
        val h = host()
        doors(h, 12)
        assertEquals(0.5725f, h.state.throughput, 1e-6f)
        assertFalse(h.state.congested)
    }
}
