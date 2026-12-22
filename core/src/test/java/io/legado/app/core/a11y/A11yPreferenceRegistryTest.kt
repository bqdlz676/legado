package io.legado.app.core.a11y

import io.legado.app.core.a11y.preference.A11yPreferenceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PRIV-ACCESS-01 无障碍偏好持久化注册表测试。
 * 断言：四开关落盘 map 往返一致；缺键回落默认；标签集中登记；未登记控件回落键本身；懒构建标识在位。
 * 纯 JVM。
 */
class A11yPreferenceRegistryTest {

    @Test
    fun `preference map round trips snapshot`() {
        val snapshot = A11yPreferenceSnapshot.derive(
            readAloud = true,
            largeText = true,
            highContrast = false,
            reduceMotion = true,
        )
        val map = A11yPreferenceRegistry.toPreferenceMap(snapshot)
        assertEquals(4, map.size)
        assertEquals(true, map[A11yPreferenceRegistry.KEY_LARGE_TEXT])
        val restored = A11yPreferenceRegistry.fromPreferenceMap(map)
        assertEquals(snapshot, restored)
    }

    @Test
    fun `missing keys fall back to default`() {
        val restored = A11yPreferenceRegistry.fromPreferenceMap(emptyMap())
        assertEquals(A11yPreferenceSnapshot.DEFAULT, restored)
        assertFalse(restored.largeText)
    }

    @Test
    fun `label registry covers main controls`() {
        val controls = A11yPreferenceRegistry.registeredControls()
        assertTrue(controls.contains("shelf.book"))
        assertTrue(controls.contains("reader.tts"))
        assertEquals("书架书籍", A11yPreferenceRegistry.labelFor("shelf.book"))
        // 未登记回落控件键本身，保证不缺文本替代。
        assertEquals("custom_control", A11yPreferenceRegistry.labelFor("custom_control"))
    }

    @Test
    fun `lazy tree per screen flag present`() {
        assertTrue(A11yPreferenceRegistry.LAZY_TREE_PER_SCREEN)
    }
}
