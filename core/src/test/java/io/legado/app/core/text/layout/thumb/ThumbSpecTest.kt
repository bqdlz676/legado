package io.legado.app.core.text.layout.thumb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩略规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①任一 ≤0 判 invalid；②scale 按最小比保持比例；③scale 过小钳到 1/64 标 clamped。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class ThumbSpecTest {

    // —— ① 任一 ≤0 判 invalid ——

    @Test
    fun `任一尺寸为零或负都判 invalid`() {
        val zeroW = ThumbSpec.of(targetW = 0, targetH = 50, srcW = 200, srcH = 100)
        assertTrue(zeroW.invalid)

        val negH = ThumbSpec.of(targetW = 100, targetH = -1, srcW = 200, srcH = 100)
        assertTrue(negH.invalid)

        val negSrcW = ThumbSpec.of(targetW = 100, targetH = 50, srcW = -10, srcH = 100)
        assertTrue(negSrcW.invalid)

        val zeroSrcH = ThumbSpec.of(targetW = 100, targetH = 50, srcW = 200, srcH = 0)
        assertTrue(zeroSrcH.invalid)

        val ok = ThumbSpec.of(targetW = 100, targetH = 50, srcW = 200, srcH = 100)
        assertFalse(ok.invalid)
    }

    // —— ② scale 按最小比保持比例 ——

    @Test
    fun `scale 取宽高比的最小者保持比例`() {
        // 宽比 0.5、高比 0.4 → 取 0.4，整页进框不裁边。
        constrainer(100, 40, 200, 100, expect = 0.4)
        // 宽比 0.5、高比 0.5 → 两者相等取 0.5。
        constrainer(100, 50, 200, 100, expect = 0.5)
        // 宽比 0.25、高比 0.5 → 取 0.25。
        constrainer(50, 100, 200, 200, expect = 0.25)
    }

    private fun constrainer(targetW: Int, targetH: Int, srcW: Int, srcH: Int, expect: Double) {
        val spec = ThumbSpec.of(targetW, targetH, srcW, srcH)
        assertFalse(spec.invalid)
        assertEquals(expect, spec.scale, 1e-9)
    }

    // —— ③ scale 过小钳到 1/64 标 clamped ——

    @Test
    fun `原始比例过小钳到六十四分之一并标 clamped`() {
        // 1x1 缩 1000x1000：原始 0.001 < 1/64，钳到下限。
        val tiny = ThumbSpec.of(targetW = 1, targetH = 1, srcW = 1000, srcH = 1000)
        assertFalse(tiny.invalid)
        assertTrue(tiny.clamped)
        assertEquals(ThumbSpec.MIN_SCALE, tiny.scale, 1e-12)

        // 20x20 缩 100x100：0.2 ≥ 1/64，不钳制。
        val fine = ThumbSpec.of(targetW = 20, targetH = 20, srcW = 100, srcH = 100)
        assertFalse(fine.clamped)
        assertEquals(0.2, fine.scale, 1e-9)
    }
}
