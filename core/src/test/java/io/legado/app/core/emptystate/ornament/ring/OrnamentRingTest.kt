package io.legado.app.core.emptystate.ornament.ring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨渍环几何纯 JVM 校验（只用 org.junit）：内径小于外径、起伏不自交、
 * 文字区剔除后弧段正确、留痕计数。每条用例标注改坏哪条规则会让它红。
 */
class OrnamentRingTest {

    @Test
    fun `内径小于外径顶破时向内收`() {
        // 红点：内环顶破外环，或内径等于外径出空心环，本用例红。
        val ring = InkRing.create(20, 12, 2)
        assertTrue(ring.innerRadius < ring.outerRadius)
        val squeezed = InkRing.create(20, 30, 2)
        assertTrue(squeezed.innerRadius < squeezed.outerRadius)
        assertEquals(10, squeezed.innerRadius)
    }

    @Test
    fun `偏心率按档换算档三最扁`() {
        // 红点：偏心率档位倒挂，本用例红。
        assertTrue(
            InkRing.create(20, 10, 3).eccentricity >
                InkRing.create(20, 10, 1).eccentricity
        )
        assertEquals(1f / 3f, InkRing.create(20, 10, 1).eccentricity, 1e-6f)
    }

    @Test
    fun `起伏幅度有上限环带过窄不起伏`() {
        // 红点：幅度冲破上限，或窄环也起伏叠边，本用例红。
        assertTrue(RingWobble.amplitude(0, 20, 10) <= RingWobble.MAX_AMPLITUDE)
        assertEquals(0, RingWobble.amplitude(0, 10, 9))
    }

    @Test
    fun `起伏半径始终夹在内外径之间不自交`() {
        // 红点：起伏半径越出环带，内外环边相交，本用例红。
        repeat(360) { deg ->
            val r = RingWobble.radiusAt(2, 20, 12, deg)
            assertTrue(r >= 12)
            assertTrue(r <= 20)
        }
    }

    @Test
    fun `同环同角起伏两次一致相位由序号决定`() {
        // 红点：相位混入随机，两次编排漂移，本用例红。
        assertEquals(RingWobble.radiusAt(4, 20, 12, 77), RingWobble.radiusAt(4, 20, 12, 77))
        assertTrue(RingWobble.phase(4) in 0 until 360)
        assertEquals(RingWobble.phase(4), RingWobble.phase(4))
    }

    @Test
    fun `文字矩形覆盖的角度被剔除`() {
        // 红点：压在文字区上的环边没裁掉，本用例红。
        val rect = TextRect(x = 100, y = 95, width = 25, height = 10)
        val kept = RingMask.mask(100, 100, 20, rect, 0, 360)
        assertTrue(kept.isNotEmpty())
        // 0 度方向落在矩形内，保留段不得包住 0 度。
        assertFalse(kept.any { it.startDeg <= 0 && 0 < it.endDeg })
        // 180 度方向在矩形外，仍应有保留段覆盖对侧。
        assertTrue(kept.any { it.startDeg <= 180 && 180 < it.endDeg })
    }

    @Test
    fun `空矩形不裁环整周保留一段`() {
        // 红点：空矩形也误裁出缺口，本用例红。
        val empty = TextRect(0, 0, 0, 0)
        val kept = RingMask.mask(100, 100, 20, empty, 0, 360)
        assertEquals(1, kept.size)
        assertEquals(360, kept[0].endDeg - kept[0].startDeg)
    }

    @Test
    fun `留痕计数负数钳零降档布尔落痕`() {
        // 红点：负计数落库成负数，或降档布尔翻转，本用例红。
        val trace = OrnamentTrace.record(12, 3, 5, downgraded = true)
        assertEquals(12, trace.dotCount)
        assertEquals(3, trace.arcLaneCount)
        assertEquals(5, trace.ringSegmentCount)
        assertTrue(trace.downgraded)
        val clamped = OrnamentTrace.record(-2, -1, -4, downgraded = false)
        assertEquals(0, clamped.dotCount)
        assertEquals(0, clamped.arcLaneCount)
        assertEquals(0, clamped.ringSegmentCount)
        assertFalse(clamped.downgraded)
    }

    @Test
    fun `半周环裁后保留段按角度顺序排列`() {
        // 红点：裁后弧段乱序或回绕，本用例红。
        val rect = TextRect(x = 100, y = 100, width = 10, height = 10)
        val kept = RingMask.mask(100, 100, 20, rect, 0, 180)
        for (i in 1 until kept.size) {
            assertTrue(kept[i].startDeg >= kept[i - 1].endDeg)
        }
    }
}
