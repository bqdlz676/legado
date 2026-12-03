package io.legado.app.core.text.layout.seal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨损遮罩单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑨同 seed 两次生成逐字段相等；强度越界钳制标 clamped；零强度无磨损。
 */
class SealMaskTest {

    private val spec = SealSpec.of(sizePx = 64, borderPx = 8, style = SealStyle.ZHU_WEN)

    @Test
    fun `同种子两次生成逐字段相等`() {
        // 改坏：随机源未按种子派生、或次序漂移导致两遍结果不一致，即红。
        val first = SealMask.mask(spec, seed = 20261203L, wearStrength = 0.6)
        val second = SealMask.mask(spec, seed = 20261203L, wearStrength = 0.6)
        assertEquals(first.entries.size, second.entries.size)
        first.entries.zip(second.entries).forEach { (a, b) ->
            assertEquals(a.slot, b.slot)
            assertEquals(a.missing, b.missing)
            assertEquals(a.corner, b.corner)
        }
    }

    @Test
    fun `磨损强度越界钳制并标 clamped`() {
        // 改坏：强度 <0 / >1 漏钳，或钳了不标 clamped，即红。
        val over = SealMask.mask(spec, seed = 7L, wearStrength = 1.5)
        assertTrue(over.clamped)
        val under = SealMask.mask(spec, seed = 7L, wearStrength = -0.2)
        assertTrue(under.clamped)

        val inRange = SealMask.mask(spec, seed = 7L, wearStrength = 0.5)
        assertFalse(inRange.clamped)
    }

    @Test
    fun `零强度无磨损缺角`() {
        // 改坏：强度 0 仍吐出缺墨格或非 NONE 缺角，即红。
        val fresh = SealMask.mask(spec, seed = 1L, wearStrength = 0.0)
        fresh.entries.forEach {
            assertFalse(it.missing)
            assertEquals(WearCorner.NONE, it.corner)
        }
    }
}
