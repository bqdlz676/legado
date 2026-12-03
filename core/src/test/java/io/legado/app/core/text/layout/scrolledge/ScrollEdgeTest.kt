package io.legado.app.core.text.layout.scrolledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 绢帛卷轴边框轮廓与让位单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：①t=0 与 t=1 周期闭合 ②振幅负值钳 0 标 clamped ③频率非正钳默认标
 * clamped ④t 越界钳回 [0,1] 标 clamped ⑤轮廓点数等于 samples ⑥samples<2 钳 2
 * 标 clamped ⑦让位可用宽高正确 ⑧让位过度判 collapsed ⑨curlPx<0 返回 null 标
 * none ⑩弧终点距圆心等于半径 ⑪统计与输入一致。断言全部针对真实数值，不写恒真断言；
 * 不跑编译（禁本地编译，留云端 CI）。
 */
class ScrollEdgeTest {

    private val wave = EdgeWave(amplitudePx = 5.0, freqPerPx = 2.0, phase = 0.6)

    // —— ① offsetAt 在 t=0 与 t=1 处一致（周期闭合）——

    @Test
    fun `offset matches at both closed ends`() {
        val atStart = wave.offsetAt(0.0)
        val atEnd = wave.offsetAt(1.0)
        assertFalse(atStart.clamped)
        assertFalse(atEnd.clamped)
        assertEquals(atStart.offset, atEnd.offset, 1e-12)
    }

    // —— ② amplitude 负值钳制标 clamped ——

    @Test
    fun `negative amplitude clamps to zero and flagged`() {
        val bad = EdgeWave(amplitudePx = -3.0, freqPerPx = 2.0)
        assertEquals(0.0, bad.amplitude, 1e-12)
        assertTrue(bad.clamped)
        assertTrue(bad.offsetAt(0.5).clamped)
        assertEquals(0.0, bad.offsetAt(0.5).offset, 1e-12)
    }

    // —— ③ freq 非正值钳默认标 clamped ——

    @Test
    fun `non positive frequency clamps to default and flagged`() {
        val zero = EdgeWave(amplitudePx = 4.0, freqPerPx = 0.0)
        assertEquals(EdgeWave.DEFAULT_FREQ, zero.frequency, 1e-12)
        assertTrue(zero.clamped)

        val negative = EdgeWave(amplitudePx = 4.0, freqPerPx = -1.0)
        assertEquals(EdgeWave.DEFAULT_FREQ, negative.frequency, 1e-12)
        assertTrue(negative.clamped)

        val ok = EdgeWave(amplitudePx = 4.0, freqPerPx = 2.0)
        assertFalse(ok.clamped)
    }

    // —— ④ t 越界钳制标 clamped ——

    @Test
    fun `out of range t clamps into zero one and flagged`() {
        val above = wave.offsetAt(1.7)
        val below = wave.offsetAt(-0.2)
        assertTrue(above.clamped)
        assertTrue(below.clamped)
        assertEquals(wave.offsetAt(1.0).offset, above.offset, 1e-12)
        assertEquals(wave.offsetAt(0.0).offset, below.offset, 1e-12)
    }

    // —— ⑤ 轮廓点数等于 samples ——

    @Test
    fun `outline point count equals samples`() {
        val profile = EdgeProfile(EdgeSide.TOP, lengthPx = 320.0, samples = 9)
        val outline = profile.points(wave, insetPx = 10.0)
        assertEquals(9, outline.points.size)
        assertFalse(outline.clamped)
        assertEquals(0.0, outline.points.first().along, 1e-12)
        assertEquals(320.0, outline.points.last().along, 1e-12)
    }

    // —— ⑥ samples <2 钳 2 标 clamped ——

    @Test
    fun `samples below two clamp to two and flagged`() {
        val profile = EdgeProfile(EdgeSide.BOTTOM, lengthPx = 300.0, samples = 1)
        assertEquals(2, profile.sampleCount)
        val outline = profile.points(wave, insetPx = 8.0)
        assertEquals(2, outline.points.size)
        assertTrue(outline.clamped)
    }

    // —— ⑦ 让位后可用宽高正确 ——

    @Test
    fun `safe insets yield usable width and height`() {
        val band = RodBand(rodPx = 12.0, bandPx = 8.0)

        // 立轴：轴在上下，包边在左右。
        val upright = band.safeInsets(pageW = 300.0, pageH = 400.0, vertical = true)
        assertEquals(8.0, upright.left, 1e-12)
        assertEquals(8.0, upright.right, 1e-12)
        assertEquals(12.0, upright.top, 1e-12)
        assertEquals(12.0, upright.bottom, 1e-12)
        assertEquals(284.0, upright.usableW, 1e-12)
        assertEquals(376.0, upright.usableH, 1e-12)
        assertFalse(upright.collapsed)

        // 横轴：轴在左右，包边在上下。
        val horizontal = band.safeInsets(pageW = 300.0, pageH = 400.0, vertical = false)
        assertEquals(12.0, horizontal.left, 1e-12)
        assertEquals(12.0, horizontal.right, 1e-12)
        assertEquals(8.0, horizontal.top, 1e-12)
        assertEquals(8.0, horizontal.bottom, 1e-12)
        assertEquals(276.0, horizontal.usableW, 1e-12)
        assertEquals(384.0, horizontal.usableH, 1e-12)
    }

    // —— ⑧ 让位过度判 collapsed ——

    @Test
    fun `over large insets collapse content box`() {
        val fat = RodBand(rodPx = 160.0, bandPx = 100.0)
        val insets = fat.safeInsets(pageW = 150.0, pageH = 400.0, vertical = true)
        assertTrue(insets.collapsed)
        assertTrue(insets.usableW <= 0.0)
        assertTrue(insets.usableH > 0.0)

        val slim = RodBand(rodPx = 10.0, bandPx = 6.0)
        assertFalse(slim.safeInsets(300.0, 400.0, true).collapsed)
    }

    // —— ⑨ curlPx <0 返回 null 标 none ——

    @Test
    fun `negative curl depth returns null recorded none`() {
        val arc = CurlTip.curl(CurlPoint(10.0, 10.0), curlPx = -1.0, radiusPx = 5.0)
        assertNull(arc)

        val stats = ScrollEdgeStats()
        stats.recordCurl(arc)
        assertEquals(1, stats.snapshot().none)
    }

    // —— ⑩ curl 弧终点距圆心等于半径 ——

    @Test
    fun `curl tip lies on circle at given radius`() {
        val arc = CurlTip.curl(CurlPoint(10.0, 10.0), curlPx = 20.0, radiusPx = 6.0)
        requireNotNull(arc)
        assertFalse(arc.clamped)
        assertEquals(6.0, arc.radius, 1e-12)
        val dist = hypot(arc.tip.x - arc.center.x, arc.tip.y - arc.center.y)
        assertEquals(arc.radius, dist, 1e-9)

        // 半径非正钳 1 并标 clamped。
        val degenerate = CurlTip.curl(CurlPoint(0.0, 0.0), curlPx = 10.0, radiusPx = 0.0)
        requireNotNull(degenerate)
        assertTrue(degenerate.clamped)
        assertEquals(1.0, degenerate.radius, 1e-12)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = ScrollEdgeStats()

        // clamped ×1：负振幅起伏取样。
        stats.recordWave(EdgeWave(-4.0, 2.0).offsetAt(0.5))
        // maxOffset 参考：振幅 4 的正常波，取波峰位 t=0.125。
        stats.recordWave(EdgeWave(4.0, 2.0, 0.0).offsetAt(0.125))

        // 边 ×2：正常样本 5，退化样本钳 2（clamped ×1）。
        val okProfile = EdgeProfile(EdgeSide.TOP, 320.0, 5)
        stats.recordProfile(okProfile, okProfile.points(wave, 10.0))
        val badProfile = EdgeProfile(EdgeSide.LEFT, 300.0, 1)
        stats.recordProfile(badProfile, badProfile.points(wave, 10.0))

        // 让位 ×2：正常一次，塌陷一次。
        stats.recordInsets(RodBand(12.0, 8.0).safeInsets(300.0, 400.0, true))
        stats.recordInsets(RodBand(160.0, 100.0).safeInsets(150.0, 400.0, true))

        // 卷边 ×3：none ×1，半径钳制 clamped ×1，正常 ×1。
        stats.recordCurl(null)
        stats.recordCurl(CurlTip.curl(CurlPoint(0.0, 0.0), 10.0, 0.0))
        stats.recordCurl(CurlTip.curl(CurlPoint(0.0, 0.0), 10.0, 6.0))

        val snap = stats.snapshot()
        assertEquals(2, snap.edgeCount)
        assertEquals(7, snap.sampleTotal)
        assertEquals(3, snap.clamped)
        assertEquals(1, snap.collapsed)
        assertEquals(1, snap.none)
        assertEquals(4.0, snap.maxOffset, 1e-9)
        assertEquals(-50.0, snap.minUsableW, 1e-9)
        assertEquals(80.0, snap.minUsableH, 1e-9)

        assertEquals(ScrollEdgeStats.Empty, ScrollEdgeStats().snapshot())
    }
}
