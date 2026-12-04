package io.legado.app.core.a2.margin2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页边距 / 安全区纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：负边距 / 非有限归默认标 invalid、总和超版心标 overfull 同比例压缩标 scaled、
 * 安全区扣减后可用宽 ≤0 回落最小可用标 invalid、统计分桶与平均可用宽高不除零。
 */
class Margin2KernelTest {

    @Test
    fun `①四边合规原样保留不标 overfull`() {
        // 红点：合规边距被误判超版心，或数值被改动，断言会红。
        val e = Edge.resolve(16f, 16f, 16f, 16f, 360f, 640f)
        assertFalse(e.invalid)
        assertFalse(e.overfull)
        assertFalse(e.scaled)
        assertEquals(16f, e.left, 0f)
    }

    @Test
    fun `②负边距判 invalid 并四边归默认`() {
        // 红点：负边距仍参与压缩，或默认值未回填，断言会红。
        val e = Edge.resolve(-1f, 16f, 16f, 16f, 360f, 640f)
        assertTrue(e.invalid)
        assertEquals(Edge.DEFAULT_MARGIN, e.top, 0f)
        assertEquals(Edge.DEFAULT_MARGIN, e.bottom, 0f)
        assertEquals(Edge.DEFAULT_MARGIN, e.left, 0f)
        assertEquals(Edge.DEFAULT_MARGIN, e.right, 0f)
    }

    @Test
    fun `③NaN 边距判 invalid`() {
        // 红点：非有限边距仍走版心判断，断言会红。
        val e = Edge.resolve(Float.NaN, 16f, 16f, 16f, 360f, 640f)
        assertTrue(e.invalid)
    }

    @Test
    fun `④横向超版心标 overfull 同比例压缩`() {
        // 红点：横向超版心未标记，或压缩比不是按版心宽 / 横向总和反解，断言会红。
        val e = Edge.resolve(16f, 16f, 100f, 100f, 150f, 640f)
        assertTrue(e.overfull)
        assertTrue(e.scaled)
        assertFalse(e.invalid)
        assertEquals(75f, e.left, 1e-6f)
        assertEquals(75f, e.right, 1e-6f)
    }

    @Test
    fun `⑤纵向超版心按较小压缩比收口`() {
        // 红点：纵向超版心漏标，或压缩比取了横向那一档，断言会红。
        val e = Edge.resolve(100f, 100f, 16f, 16f, 360f, 150f)
        assertTrue(e.overfull)
        assertTrue(e.scaled)
        assertEquals(75f, e.top, 1e-6f)
        assertEquals(75f, e.bottom, 1e-6f)
    }

    @Test
    fun `⑥压缩后两向总和都进版心`() {
        // 红点：压缩比偏小 / 偏大导致某向仍越界，断言会红。
        val e = Edge.resolve(100f, 100f, 100f, 100f, 150f, 150f)
        assertTrue(e.overfull)
        assertTrue(e.left + e.right <= 150f + 1e-6f)
        assertTrue(e.top + e.bottom <= 150f + 1e-6f)
    }

    @Test
    fun `⑦版心宽为零判 invalid`() {
        // 红点：零版心仍做压缩判断，断言会红。
        val e = Edge.resolve(16f, 16f, 16f, 16f, 0f, 640f)
        assertTrue(e.invalid)
    }

    @Test
    fun `⑧安全区正常扣减可用宽高`() {
        // 红点：扣减方向算错，或可用宽高被改动，断言会红。
        val s = Safe.resolve(width = 360f, height = 640f, notch = 20f, gesture = 32f)
        assertFalse(s.invalid)
        assertEquals(340f, s.usableWidth, 0f)
        assertEquals(608f, s.usableHeight, 0f)
    }

    @Test
    fun `⑨扣减后可用宽小于等于零回落最小可用并标 invalid`() {
        // 红点：可用宽留负值，或未回落最小可用，断言会红。
        val s = Safe.resolve(width = 360f, height = 640f, notch = 400f, gesture = 32f)
        assertTrue(s.invalid)
        assertEquals(Safe.MIN_USABLE, s.usableWidth, 0f)
        assertEquals(Safe.MIN_USABLE, s.usableHeight, 0f)
    }

    @Test
    fun `⑩屏宽为零判 invalid 回落最小可用`() {
        // 红点：零屏宽仍出可用尺寸，断言会红。
        val s = Safe.resolve(width = 0f, height = 640f, notch = 20f, gesture = 32f)
        assertTrue(s.invalid)
        assertEquals(Safe.MIN_USABLE, s.usableWidth, 0f)
    }

    @Test
    fun `⑪扣减值为负判 invalid`() {
        // 红点：负扣减被当成正常扣减，断言会红。
        val s = Safe.resolve(width = 360f, height = 640f, notch = -5f, gesture = 32f)
        assertTrue(s.invalid)
    }

    @Test
    fun `⑫统计分桶并按有效安全区求平均可用宽高`() {
        // 红点：overfull / scaled / invalid 串桶，或均值把 invalid 摊进分母，断言会红。
        val recorder = MarginStats.Recorder()
        recorder.record(Edge.resolve(100f, 100f, 100f, 100f, 150f, 150f))
        recorder.record(Edge.resolve(16f, 16f, 16f, 16f, 360f, 640f))
        recorder.record(Edge.resolve(-1f, 16f, 16f, 16f, 360f, 640f))
        recorder.record(Safe.resolve(360f, 640f, 20f, 32f))
        recorder.record(Safe.resolve(360f, 640f, 400f, 32f))

        val s = recorder.snapshot()
        assertEquals(5, s.computeCount)
        assertEquals(1, s.overfullCount)
        assertEquals(1, s.scaledCount)
        assertEquals(2, s.invalidCount)
        assertEquals(340.0, s.avgUsableWidth, 1e-6)
        assertEquals(608.0, s.avgUsableHeight, 1e-6)
    }

    @Test
    fun `⑬空记录快照归零且等于 Empty`() {
        // 红点：无记录时均值留残值，或 Empty 口径与快照不一致，断言会红。
        val s = MarginStats.Recorder().snapshot()
        assertEquals(MarginStats.Empty, s)
        assertEquals(0, s.computeCount)
        assertEquals(0.0, s.avgUsableWidth, 0.0)
        assertEquals(0.0, s.avgUsableHeight, 0.0)
    }
}
