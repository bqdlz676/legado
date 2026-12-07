package io.legado.app.core.settings

import io.legado.app.core.settings.model.AppSettings
import io.legado.app.core.settings.model.SettingsChange
import io.legado.app.core.settings.model.SettingsKey
import io.legado.app.core.settings.model.SettingsScope
import io.legado.app.core.settings.model.scopeOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 偏好模型层单测（纯 JVM，只用 org.junit，禁 kotlin.test）。
 * 覆盖：clamped 各边界、起止小时相等归默认、作用域裁决、白名单与变更记录。
 */
class SettingsModelTest {

    private fun base() = AppSettings.DEFAULT.copy()

    @Test
    fun `fontScale 低于下限夹回 0 点 8`() {
        assertEquals(0.8f, base().copy(fontScale = 0.1f).clamped().fontScale, 1e-6f)
    }

    @Test
    fun `fontScale 高于上限夹回 1 点 6`() {
        assertEquals(1.6f, base().copy(fontScale = 9.9f).clamped().fontScale, 1e-6f)
    }

    @Test
    fun `fontScale 区间内保持原值`() {
        assertEquals(1.25f, base().copy(fontScale = 1.25f).clamped().fontScale, 1e-6f)
    }

    @Test
    fun `lineSpacing 低于下限夹回 1 点 0`() {
        assertEquals(1.0f, base().copy(lineSpacing = 0.2f).clamped().lineSpacing, 1e-6f)
    }

    @Test
    fun `lineSpacing 高于上限夹回 2 点 0`() {
        assertEquals(2.0f, base().copy(lineSpacing = 5f).clamped().lineSpacing, 1e-6f)
    }

    @Test
    fun `lineSpacing 区间内保持原值`() {
        assertEquals(1.75f, base().copy(lineSpacing = 1.75f).clamped().lineSpacing, 1e-6f)
    }

    @Test
    fun `起止小时相等归默认 22 点与 7 点`() {
        val clamped = base().copy(nightStartHour = 12, nightEndHour = 12).clamped()
        assertEquals(AppSettings.DEFAULT_NIGHT_START, clamped.nightStartHour)
        assertEquals(AppSettings.DEFAULT_NIGHT_END, clamped.nightEndHour)
    }

    @Test
    fun `越界小时夹到 0 到 23`() {
        val clamped = base().copy(nightStartHour = 30, nightEndHour = -5).clamped()
        assertEquals(23, clamped.nightStartHour)
        assertEquals(0, clamped.nightEndHour)
    }

    @Test
    fun `空主题标识归默认 silkInkGold`() {
        assertEquals(
            AppSettings.DEFAULT_THEME_ID,
            base().copy(themeId = "   ").clamped().themeId,
        )
    }

    @Test
    fun `非空主题标识保留`() {
        assertEquals("inkWash", base().copy(themeId = "inkWash").clamped().themeId)
    }

    @Test
    fun `未知键作用域归 Local`() {
        assertEquals(SettingsScope.Local, scopeOf("scrollPosition"))
    }

    @Test
    fun `已知键作用域归 Global`() {
        assertEquals(SettingsScope.Global, scopeOf("fontScale"))
    }

    @Test
    fun `device 前缀键作用域归 Device`() {
        assertEquals(SettingsScope.Device, scopeOf("device.deviceName"))
    }

    @Test
    fun `白名单内键 isKnown 为真`() {
        assertTrue(SettingsKey.isKnown("syncEnabled"))
        assertTrue(SettingsKey("themeId").isKnown)
    }

    @Test
    fun `白名单外键 isKnown 为假`() {
        assertFalse(SettingsKey.isKnown("scrollPosition"))
        assertFalse(SettingsKey("").isKnown)
    }

    @Test
    fun `变更记录保留四个字段`() {
        val change = SettingsChange("fontScale", "1.0", "1.2", 1700000000000L)
        assertEquals("fontScale", change.key)
        assertEquals("1.0", change.oldValue)
        assertEquals("1.2", change.newValue)
        assertEquals(1700000000000L, change.atMs)
    }

    @Test
    fun `夹到边界后仍相等的越界小时归默认时段`() {
        val clamped = base().copy(nightStartHour = 30, nightEndHour = 30).clamped()
        assertEquals(AppSettings.DEFAULT_NIGHT_START, clamped.nightStartHour)
        assertEquals(AppSettings.DEFAULT_NIGHT_END, clamped.nightEndHour)
    }
}
