package io.legado.app.core.a11y

import io.legado.app.core.a11y.preference.A11yPreferenceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [A11yPreferenceSnapshot] 无障碍偏好快照单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：出厂默认四开关全关；derive 空值回落默认；显式布尔原样保留；
 * 快照不可变，copy 不改动原对象。每条用例标注「改坏哪条规则会让它红」。
 */
class A11yPreferenceSnapshotTest {

    @Test
    fun `出厂默认快照四开关全关`() {
        // 红点：默认任一开关默认为开，本用例红。
        with(A11yPreferenceSnapshot.DEFAULT) {
            assertFalse(readAloud)
            assertFalse(largeText)
            assertFalse(highContrast)
            assertFalse(reduceMotion)
        }
    }

    @Test
    fun `derive 全空值回落出厂默认`() {
        // 红点：null 入参被当成 true 或抛异常，本用例红。
        val derived = A11yPreferenceSnapshot.derive()
        assertEquals(A11yPreferenceSnapshot.DEFAULT, derived)
    }

    @Test
    fun `derive 显式覆盖其余开关走默认`() {
        // 红点：未覆盖的开关被显式值污染，或覆盖项丢失，本用例红。
        val derived = A11yPreferenceSnapshot.derive(readAloud = true)
        assertTrue(derived.readAloud)
        assertFalse(derived.largeText)
        assertFalse(derived.highContrast)
        assertFalse(derived.reduceMotion)
    }

    @Test
    fun `多开关显式派生逐字段保留`() {
        // 红点：任一显式布尔未进快照，本用例红。
        val derived = A11yPreferenceSnapshot.derive(
            largeText = true,
            highContrast = true,
            reduceMotion = true,
        )
        assertFalse(derived.readAloud)
        assertTrue(derived.largeText)
        assertTrue(derived.highContrast)
        assertTrue(derived.reduceMotion)
    }

    @Test
    fun `copy 产出新快照原对象不变`() {
        // 红点：快照可变，或 copy 回写原对象，本用例红。
        val original = A11yPreferenceSnapshot.DEFAULT
        val adjusted = original.copy(readAloud = true)
        assertFalse(original.readAloud)
        assertTrue(adjusted.readAloud)
    }
}
