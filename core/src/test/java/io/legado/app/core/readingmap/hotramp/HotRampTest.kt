package io.legado.app.core.readingmap.hotramp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hotramp 子包单测：计数落档取色、零值透明、分位阈值插值、脏值过滤、ARGB 通道往返与非法参数裁决。
 * 纯 JVM；只写不跑，编译留待云端 CI。分位插值结果为浮点，断言侧用 1e-9 容差；
 * 整数通道与透明色按精确等值断言。
 */
class HotRampTest {

    private val low = RampStop(10.0, RampArgb.build(255, 200, 100, 50))
    private val mid = RampStop(50.0, RampArgb.build(255, 120, 60, 20))
    private val high = RampStop(100.0, RampArgb.build(255, 60, 20, 10))
    private val stops = listOf(low, mid, high)

    @Test
    fun `零值负值与非有限值落透明`() {
        assertEquals(RampArgb.TRANSPARENT, RampMapper.map(0.0, stops))
        assertEquals(RampArgb.TRANSPARENT, RampMapper.map(-3.0, stops))
        assertEquals(RampArgb.TRANSPARENT, RampMapper.map(Double.NaN, stops))
        assertEquals(RampArgb.TRANSPARENT, RampMapper.map(Double.POSITIVE_INFINITY, stops))
    }

    @Test
    fun `正值按阈值落档等号归上一档`() {
        assertEquals(low.argb, RampMapper.map(9.0, stops))
        assertEquals(low.argb, RampMapper.map(10.0, stops))
        assertEquals(low.argb, RampMapper.map(49.0, stops))
        assertEquals(mid.argb, RampMapper.map(50.0, stops))
        assertEquals(mid.argb, RampMapper.map(99.0, stops))
        assertEquals(high.argb, RampMapper.map(100.0, stops))
        assertEquals(high.argb, RampMapper.map(300.0, stops))
    }

    @Test
    fun `空档表正值也回透明`() {
        assertEquals(RampArgb.TRANSPARENT, RampMapper.map(42.0, emptyList()))
    }

    @Test
    fun `分位阈值线性插值`() {
        val values = (1..10).map { it.toDouble() }
        val thresholds = RampQuantile.thresholds(values, listOf(0.25, 0.5, 0.75))
        assertEquals(3, thresholds.size)
        assertEquals(3.25, thresholds[0], 1e-9)
        assertEquals(5.5, thresholds[1], 1e-9)
        assertEquals(7.75, thresholds[2], 1e-9)
    }

    @Test
    fun `分位池剔除非正与非有限值`() {
        val thresholds = RampQuantile.thresholds(
            listOf(1.0, -2.0, 0.0, Double.NaN, Double.POSITIVE_INFINITY, 9.0),
            listOf(0.5),
        )
        assertEquals(1, thresholds.size)
        assertEquals(5.0, thresholds.first(), 1e-9)  // 入池仅 [1, 9]，中位为 5
    }

    @Test
    fun `空池返空表单值池返单点`() {
        assertTrue(RampQuantile.thresholds(emptyList(), listOf(0.5)).isEmpty())
        assertTrue(RampQuantile.thresholds(listOf(-1.0, 0.0), listOf(0.5)).isEmpty())
        assertEquals(1, RampQuantile.thresholds(listOf(7.0), listOf(0.5)).size)
    }

    @Test
    fun `ARGB 通道提取与拼装往返`() {
        val argb = RampArgb.build(255, 200, 100, 50)
        assertEquals(255, RampArgb.alpha(argb))
        assertEquals(200, RampArgb.red(argb))
        assertEquals(100, RampArgb.green(argb))
        assertEquals(50, RampArgb.blue(argb))
    }

    @Test
    fun `拼装通道越界钳位不串相邻位`() {
        val argb = RampArgb.build(300, -1, 256, 128)
        assertEquals(255, RampArgb.alpha(argb))
        assertEquals(0, RampArgb.red(argb))
        assertEquals(255, RampArgb.green(argb))
        assertEquals(128, RampArgb.blue(argb))
    }

    @Test
    fun `分位系数越界裁决`() {
        assertThrows(IllegalArgumentException::class.java) {
            RampQuantile.thresholds(listOf(1.0, 2.0), listOf(0.0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RampQuantile.thresholds(listOf(1.0, 2.0), listOf(1.0))
        }
    }
}
