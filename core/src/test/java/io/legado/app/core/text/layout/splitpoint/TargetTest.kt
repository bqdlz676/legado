package io.legado.app.core.text.layout.splitpoint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分卷目标归一化单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单③parts <1 归 1 标 assumed；④byChars ≤0 归 0 标 assumed。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class TargetTest {

    @Test
    fun `份数小于 1 归 1 标 assumed`() {
        // 改坏：parts <1 漏归 1，或回落了不标 assumed / invalid，即红。
        val zeroParts = Target.of(parts = 0, byChars = 1)
        assertEquals(1, zeroParts.parts)
        assertTrue(zeroParts.assumed)
        assertTrue(zeroParts.invalid)

        val negativeParts = Target.of(parts = -3, byChars = 1)
        assertEquals(1, negativeParts.parts)
        assertTrue(negativeParts.assumed)
    }

    @Test
    fun `byChars 非正归 0 标 assumed 落章数模式`() {
        // 改坏：byChars ≤0 漏归 0，或漏标 assumed，或模式仍判成字数模式，即红。
        val zeroMode = Target.of(parts = 3, byChars = 0)
        assertEquals(0, zeroMode.byChars)
        assertTrue(zeroMode.assumed)
        assertTrue(zeroMode.invalid)
        assertFalse(zeroMode.byCharMode)

        val negativeMode = Target.of(parts = 3, byChars = -2)
        assertEquals(0, negativeMode.byChars)
        assertTrue(negativeMode.assumed)
        assertFalse(negativeMode.byCharMode)
    }

    @Test
    fun `合法目标不标回落`() {
        // 改坏：合法入参被误标 assumed / invalid，即红。
        val valid = Target.of(parts = 4, byChars = 1)
        assertEquals(4, valid.parts)
        assertEquals(1, valid.byChars)
        assertFalse(valid.assumed)
        assertFalse(valid.invalid)
        assertTrue(valid.byCharMode)
    }
}
