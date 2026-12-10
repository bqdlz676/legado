package io.legado.app.ui.main.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * S-10 墨粉层 / 滚动前倾纯逻辑单测（纯 JVM，离线可跑）。
 *
 * 锁住验收口径：
 *  - 分档粒数上限 低端 ≤40 / 中端 ≤120 / 高端 ≤240；
 *  - 档位启发式边界与非法输入兜底 LOW；
 *  - 粒子池种子可复现、越界夹到高端上限，帧间复用不重建；
 *  - 点位不越界、循环 0/1 同相位不硬跳；
 *  - 前倾状态：关闭态恒零；滚动出带方向倾角；静止超延迟回正。
 */
class ShelfDustFieldTest {

    @Test
    fun `墨粉分档粒数对齐验收上限 40 120 240`() {
        assertEquals(ShelfTokens.DUST_LOW_MAX, dustCountFor(ShelfDustTier.LOW))
        assertEquals(ShelfTokens.DUST_MID_MAX, dustCountFor(ShelfDustTier.MID))
        assertEquals(ShelfTokens.DUST_HIGH_MAX, dustCountFor(ShelfDustTier.HIGH))
        assertTrue(ShelfTokens.DUST_LOW_MAX <= 40)
        assertTrue(ShelfTokens.DUST_MID_MAX <= 120)
        assertTrue(ShelfTokens.DUST_HIGH_MAX <= 240)
    }

    @Test
    fun `档位启发式按核数与内存落档，非法输入兜底 LOW`() {
        assertEquals(ShelfDustTier.HIGH, shelfDustTierOf(cores = 8, memoryMb = 6000))
        assertEquals(ShelfDustTier.MID, shelfDustTierOf(cores = 4, memoryMb = 3072))
        assertEquals(ShelfDustTier.LOW, shelfDustTierOf(cores = 2, memoryMb = 1024))
        assertEquals(ShelfDustTier.LOW, shelfDustTierOf(cores = -1, memoryMb = -1))
    }

    @Test
    fun `粒子池同种子可复现，越界夹到高端上限`() {
        val first = seedDustPool(240)
        val second = seedDustPool(240)
        assertEquals(first.size, second.size)
        assertEquals(first.toList(), second.toList())
        assertTrue(seedDustPool(9999).size == ShelfTokens.DUST_HIGH_MAX)
        assertEquals(0, seedDustPool(0).size)
    }

    @Test
    fun `墨粉点位落在画布之内，循环首尾同相位`() {
        val pool = seedDustPool(40)
        val width = 1080f
        val height = 1920f
        repeat(20) { frame ->
            val t = frame / 20f
            pool.forEach { p ->
                val pos = dustAt(p, t, width, height)
                assertTrue("x 越界: ${pos.x}", pos.x in 0f..width)
                assertTrue("y 越界: ${pos.y}", pos.y in 0f..height)
            }
        }
        val sample = pool.first()
        val atStart = dustAt(sample, 0f, width, height)
        val atEnd = dustAt(sample, 1f, width, height)
        assertEquals(atStart.x, atEnd.x, 1e-4f)
        assertEquals(atStart.y, atEnd.y, 1e-4f)
    }

    @Test
    fun `前倾状态关闭态恒零，滚动出带方向倾角，静止后回正`() {
        // 关闭态：任意采样倾角归零，不残留。
        val disabled = ShelfScrollTiltState(enabled = false)
        disabled.onSample(100f, inProgress = true, nowMs = 0L)
        assertEquals(0f, disabled.tiltX, 1e-6f)
        assertEquals(0f, disabled.tiltY, 1e-6f)

        // 开启态：首帧对齐采样起点；第二帧位置上移 50px，应出俯仰 / 偏航倾角。
        val active = ShelfScrollTiltState(enabled = true)
        active.onSample(0f, inProgress = true, nowMs = 0L)
        active.onSample(50f, inProgress = true, nowMs = 16L)
        assertTrue("滚动应产生非零俯仰倾角", kotlin.math.abs(active.tiltX) > 0f)
        assertTrue("偏航倾角弱于俯仰", kotlin.math.abs(active.tiltY) < kotlin.math.abs(active.tiltX) + 1e-6f)

        // 静止超过复位延迟：目标值归零，倾角回正中。
        active.onSample(50f, inProgress = false, nowMs = 1000L)
        assertEquals(0f, active.tiltX, 1e-6f)
        assertEquals(0f, active.tiltY, 1e-6f)
    }
}
