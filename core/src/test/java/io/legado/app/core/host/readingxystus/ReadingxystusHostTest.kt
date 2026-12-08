package io.legado.app.core.host.readingxystus

import io.legado.app.core.host.readingxystus.ReadingxystusHost
import io.legado.app.core.host.readingxystus.ReadingxystusMark
import io.legado.app.core.host.readingxystus.ReadingxystusStage
import io.legado.app.core.host.readingxystus.ReadingxystusStats
import io.legado.app.core.host.readingxystus.XystusEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 林荫廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingxystusHostTest {

    @Test
    fun `fresh host starts empty with zero calm and not bare`() {
        val h = ReadingxystusHost()
        assertEquals(ReadingxystusStage.Empty, h.stage)
        assertEquals(0f, h.state.calm, 1e-6f)
        assertFalse(h.state.bare)
    }

    @Test
    fun `set length lands ready with configured length`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        assertEquals(ReadingxystusStage.Ready, h.stage)
        assertEquals(3000, h.state.spec.lengthMm)
    }

    @Test
    fun `full length and twenty trees computes full calm`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(6000))
        h.dispatch(XystusEvent.SetTrees(20))
        assertEquals(1f, h.state.calm, 1e-6f)
    }

    @Test
    fun `short length and bare trees computes low calm`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(800))
        h.dispatch(XystusEvent.SetTrees(0))
        assertEquals(0.06f, h.state.calm, 1e-4f)
    }

    @Test
    fun `half length and half trees computes half calm`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        h.dispatch(XystusEvent.SetTrees(10))
        assertEquals(0.5f, h.state.calm, 1e-4f)
    }

    @Test
    fun `two trees marks bare and counts`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        h.dispatch(XystusEvent.SetTrees(2))
        assertTrue(h.state.bare)
        assertEquals(1, h.stats.bareCount)
        assertEquals(ReadingxystusMark.BARE, h.lastMark)
        assertEquals(ReadingxystusStage.Degraded, h.stage)
    }

    @Test
    fun `three trees stays not bare`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        h.dispatch(XystusEvent.SetTrees(3))
        assertFalse(h.state.bare)
        assertEquals(0, h.stats.bareCount)
    }

    @Test
    fun `length below eight hundred and above six thousand both clamp`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(400))
        assertEquals(800, h.state.spec.lengthMm)
        h.dispatch(XystusEvent.SetLength(9000))
        assertEquals(6000, h.state.spec.lengthMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingxystusStage.Degraded, h.stage)
    }

    @Test
    fun `trees below zero and above twenty both clamp`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        h.dispatch(XystusEvent.SetTrees(-3))
        assertEquals(0, h.state.spec.trees)
        h.dispatch(XystusEvent.SetTrees(25))
        assertEquals(20, h.state.spec.trees)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `trees before length is rejected and stays empty`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetTrees(10))
        assertEquals(ReadingxystusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingxystusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same length is idempotent and state unchanged`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        h.dispatch(XystusEvent.SetTrees(10))
        val before = h.state.calm
        h.dispatch(XystusEvent.SetLength(3000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingxystusMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.calm, 1e-6f)
        assertEquals(3000, h.state.spec.lengthMm)
    }

    @Test
    fun `repeated same trees is idempotent`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        h.dispatch(XystusEvent.SetTrees(10))
        h.dispatch(XystusEvent.SetTrees(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(10, h.state.spec.trees)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(400))
        h.dispatch(XystusEvent.SetTrees(25))
        h.dispatch(XystusEvent.Reset)
        assertEquals(ReadingxystusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.lengthMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(400))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingxystusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3000))
        h.dispatch(XystusEvent.SetTrees(10))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位廊长 3400、树数未设取 0，静气度 = 3400/6000×0.45 + 0/20×0.55 = 0.255；树数未设前不判光秃。
    @Test
    fun `length only blends zero trees part`() {
        val h = ReadingxystusHost()
        h.dispatch(XystusEvent.SetLength(3400))
        assertEquals(0.255f, h.state.calm, 1e-4f)
        assertFalse(h.state.bare)
    }
}
