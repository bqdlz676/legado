package io.legado.app.core.text.layout.bleed2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收敛判定单测：间隙不足标 smear 给安全半径、最小笔画宽非法回落字号 0.08、
 * 字号非法返 0、不糊标 clean。纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class ConvergeTest {

    // ⑩ 间隙不足标 smear：安全半径 = (字号 − 最小笔画宽)/2，两侧各让一半保证不糊。
    @Test
    fun `insufficient gap flagged smear with safe radius`() {
        val result = ConvergeResult.converge(radius = 9.0, charSizePx = 20.0, minStrokePx = 3.0)
        assertTrue(result.smear)
        assertFalse(result.clean)
        assertEquals(8.5, result.safeRadiusPx, 1e-9)
        assertFalse(result.assumed)
        assertFalse(result.invalid)
    }

    // minStrokePx ≤0 判 invalid：回落字号的 0.08 标 assumed，仍走收敛判定。
    @Test
    fun `non positive min stroke falls back to eight percent of char size`() {
        val result = ConvergeResult.converge(radius = 1.0, charSizePx = 20.0, minStrokePx = 0.0)
        assertTrue(result.invalid)
        assertTrue(result.assumed)
        // 回落笔画宽 = 1.6；间隙 18 ≥ 1.6，不糊标 clean。
        assertTrue(result.clean)
        assertEquals(1.0, result.safeRadiusPx, 1e-9)
    }

    // charSizePx ≤0 判 invalid 返 0；非有限字号同样非法。
    @Test
    fun `non positive char size judged invalid and returns zero`() {
        val zero = ConvergeResult.converge(radius = 5.0, charSizePx = 0.0, minStrokePx = 3.0)
        assertTrue(zero.invalid)
        assertEquals(0.0, zero.safeRadiusPx, 1e-9)

        val negative = ConvergeResult.converge(radius = 5.0, charSizePx = -2.0, minStrokePx = 3.0)
        assertTrue(negative.invalid)
        assertEquals(0.0, negative.safeRadiusPx, 1e-9)
    }

    // 间隙充足标 clean：安全半径取原半径，不压。
    @Test
    fun `sufficient gap flagged clean`() {
        val result = ConvergeResult.converge(radius = 1.0, charSizePx = 20.0, minStrokePx = 3.0)
        assertTrue(result.clean)
        assertFalse(result.smear)
        assertEquals(1.0, result.safeRadiusPx, 1e-9)
    }
}
