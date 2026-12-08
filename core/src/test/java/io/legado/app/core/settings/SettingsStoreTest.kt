package io.legado.app.core.settings

import io.legado.app.core.settings.model.AppSettings
import io.legado.app.core.settings.model.SettingsKey
import io.legado.app.core.settings.store.InMemorySettingsStore
import io.legado.app.core.settings.store.SettingsCodec
import io.legado.app.core.settings.store.SettingsMigrator
import io.legado.app.core.settings.store.SettingsVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 存储与编解码层单测（纯 JVM，只用 org.junit，禁 kotlin.test）。
 * 覆盖：encode/decode 往返、坏值取默认且记 issue、缺键默认、迁移改名、未知旧键保留。
 */
class SettingsStoreTest {

    @Test
    fun `encode 与 decode 往返字段一致`() {
        val original = AppSettings.DEFAULT.copy(
            themeId = "inkWash",
            fontScale = 1.25f,
            lineSpacing = 1.75f,
            pageAnim = "curl",
            keepScreenOn = true,
            autoNight = true,
            nightStartHour = 21,
            nightEndHour = 6,
            syncEnabled = false,
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(original))
        assertEquals(original.themeId, decoded.themeId)
        assertEquals(original.fontScale, decoded.fontScale, 1e-6f)
        assertEquals(original.lineSpacing, decoded.lineSpacing, 1e-6f)
        assertEquals(original.pageAnim, decoded.pageAnim)
        assertEquals(original.keepScreenOn, decoded.keepScreenOn)
        assertEquals(original.autoNight, decoded.autoNight)
        assertEquals(original.nightStartHour, decoded.nightStartHour)
        assertEquals(original.nightEndHour, decoded.nightEndHour)
        assertEquals(original.syncEnabled, decoded.syncEnabled)
    }

    @Test
    fun `空 Map 解码全部取默认`() {
        val decoded = SettingsCodec.decode(emptyMap())
        assertEquals(AppSettings.DEFAULT, decoded)
    }

    @Test
    fun `坏 fontScale 取默认并记入 issue`() {
        val decoded = SettingsCodec.decode(mapOf("fontScale" to "abc"))
        assertEquals(AppSettings.DEFAULT.fontScale, decoded.fontScale, 1e-6f)
        assertTrue(SettingsCodec.decodeIssues(mapOf("fontScale" to "abc")).any {
            it.contains("fontScale")
        })
    }

    @Test
    fun `坏 lineSpacing 取默认并记入 issue`() {
        val issues = SettingsCodec.decodeIssues(mapOf("lineSpacing" to "NaN"))
        assertTrue(issues.any { it.contains("lineSpacing") })
    }

    @Test
    fun `坏起始小时取默认并记入 issue`() {
        val issues = SettingsCodec.decodeIssues(mapOf("nightStartHour" to "深夜"))
        assertTrue(issues.any { it.contains("nightStartHour") })
    }

    @Test
    fun `坏布尔值取默认并记入 issue`() {
        val issues = SettingsCodec.decodeIssues(mapOf("keepScreenOn" to "yes"))
        assertTrue(issues.any { it.contains("keepScreenOn") })
    }

    @Test
    fun `合法输入 decodeIssues 为空表`() {
        val encoded = SettingsCodec.encode(AppSettings.DEFAULT)
        assertEquals(0, SettingsCodec.decodeIssues(encoded).size)
    }

    @Test
    fun `read 返回快照副本，后续写入不影响先前读到的视图`() {
        val store = InMemorySettingsStore(mapOf("a" to "1"))
        val firstView = store.read()
        store.write(mapOf("b" to "2"))
        assertEquals("1", firstView["a"])
        assertFalse(firstView.containsKey("b"))
    }

    @Test
    fun `write 整体覆盖先前值`() {
        val store = InMemorySettingsStore(mapOf("a" to "1"))
        store.write(mapOf("b" to "2"))
        assertEquals(mapOf("b" to "2"), store.read())
    }

    @Test
    fun `初始值可读出`() {
        val store = InMemorySettingsStore(mapOf("themeId" to "inkWash"))
        assertEquals("inkWash", store.read()["themeId"])
    }

    @Test
    fun `主版本升级时旧键改名到新键`() {
        val migrated = SettingsMigrator.migrate(
            old = mapOf("fontSize" to "1.1"),
            from = SettingsVersion(1, 0),
            to = SettingsVersion(2, 0),
        )
        assertEquals("1.1", migrated["fontScale"])
        assertFalse(migrated.containsKey("fontSize"))
    }

    @Test
    fun `同主版本不做改名迁移`() {
        val migrated = SettingsMigrator.migrate(
            old = mapOf("fontSize" to "1.1"),
            from = SettingsVersion(1, 2),
            to = SettingsVersion(1, 9),
        )
        assertEquals("1.1", migrated["fontSize"])
        assertFalse(migrated.containsKey("fontScale"))
    }

    @Test
    fun `未知旧键原样保留`() {
        val migrated = SettingsMigrator.migrate(
            old = mapOf("customLayout" to "grid", "fontSize" to "1.1"),
            from = SettingsVersion(1, 0),
            to = SettingsVersion(2, 0),
        )
        assertEquals("grid", migrated["customLayout"])
    }

    @Test
    fun `主版本回退不反向迁移，原样保留`() {
        val migrated = SettingsMigrator.migrate(
            old = mapOf("fontSize" to "1.1", "nightMode" to "true"),
            from = SettingsVersion(3, 0),
            to = SettingsVersion(1, 0),
        )
        assertEquals("1.1", migrated["fontSize"])
        assertEquals("true", migrated["nightMode"])
    }

    @Test
    fun `改名时新键已有值不被旧值覆盖`() {
        val migrated = SettingsMigrator.migrate(
            old = mapOf("fontSize" to "1.1", "fontScale" to "1.4"),
            from = SettingsVersion(1, 0),
            to = SettingsVersion(2, 0),
        )
        assertEquals("1.4", migrated["fontScale"])
    }

    @Test
    fun `编码产出的键全部落在白名单内`() {
        val encoded = SettingsCodec.encode(AppSettings.DEFAULT)
        assertTrue(encoded.keys.all { SettingsKey.isKnown(it) })
    }
}
