package io.legado.app.core.settingsdeepen

import io.legado.app.core.settings.items.model.SettingValue
import io.legado.app.core.settingsdeepen.migrate.MigrationBackfill
import io.legado.app.core.settingsdeepen.migrate.MigrationConflict
import io.legado.app.core.settingsdeepen.migrate.MigrationEngine
import io.legado.app.core.settingsdeepen.migrate.MigrationEntry
import io.legado.app.core.settingsdeepen.migrate.MigrationMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settingsdeepen/migrate 单测（纯 JVM，只用 org.junit）。
 * 覆盖：条目与映射表构造校验、旧新键查表、缺键回填、已有新键不覆盖、旧值缺失不补、
 * 冲突新值优先留痕、旧值接管、双侧无值空结论、编排合并与版本时间戳校验。
 */
class MigrateTest {

    private fun bool(value: Boolean): SettingValue = SettingValue.BoolValue(value)

    private fun entry(oldKey: String, newKey: String) = MigrationEntry(oldKey, newKey)

    // ---- 映射表构造 ----

    @Test
    fun `条目空白旧键构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            entry("  ", "reader.a")
        }
    }

    @Test
    fun `条目旧新键相同构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            entry("reader.a", "reader.a")
        }
    }

    @Test
    fun `映射表旧键重复构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            MigrationMap(listOf(entry("old.a", "new.a"), entry("old.a", "new.b")))
        }
    }

    @Test
    fun `旧键查表命中与未收录返 null`() {
        val map = MigrationMap(listOf(entry("old.a", "new.a")))
        assertEquals("new.a", map.newKeyOf("old.a"))
        assertNull(map.newKeyOf("old.missing"))
        assertEquals(1, map.size())
        assertTrue(MigrationMap.Empty.entries.isEmpty())
    }

    // ---- 回填 ----

    @Test
    fun `缺新键按旧值回填并留痕`() {
        val map = MigrationMap(listOf(entry("old.a", "new.a")))
        val report = MigrationBackfill.fill(
            mapping = map,
            oldValues = mapOf("old.a" to bool(true)),
            newValues = emptyMap(),
        )
        assertEquals(1, report.size())
        assertEquals(bool(true), report.filled.getValue("new.a"))
        assertEquals("old.a", report.traces.first().oldKey)
    }

    @Test
    fun `已有新键不被回填覆盖`() {
        val map = MigrationMap(listOf(entry("old.a", "new.a")))
        val report = MigrationBackfill.fill(
            mapping = map,
            oldValues = mapOf("old.a" to bool(false)),
            newValues = mapOf("new.a" to bool(true)),
        )
        assertTrue(report.filled.isEmpty())
        assertTrue(report.traces.isEmpty())
    }

    @Test
    fun `旧侧缺值不产生回填`() {
        val map = MigrationMap(listOf(entry("old.a", "new.a")))
        val report = MigrationBackfill.fill(map, emptyMap(), emptyMap())
        assertTrue(report.filled.isEmpty())
    }

    // ---- 冲突裁决 ----

    @Test
    fun `新旧并存时新值优先旧值留痕`() {
        val outcome = MigrationConflict.resolve("new.a", oldValue = bool(false), newValue = bool(true))
        assertTrue(outcome is MigrationConflict.Outcome.KeptNew)
        val kept = outcome as MigrationConflict.Outcome.KeptNew
        assertEquals(bool(true), kept.newValue)
        assertEquals(bool(false), kept.oldValue)
    }

    @Test
    fun `只有旧值时旧值接管`() {
        val outcome = MigrationConflict.resolve("new.a", oldValue = bool(false), newValue = null)
        assertTrue(outcome is MigrationConflict.Outcome.TakenOver)
        assertEquals(bool(false), (outcome as MigrationConflict.Outcome.TakenOver).oldValue)
    }

    @Test
    fun `双侧无值返空结论`() {
        assertNull(MigrationConflict.resolve("new.a", oldValue = null, newValue = null))
    }

    // ---- 编排 ----

    @Test
    fun `编排合并新快照叠加回填冲突保留新值`() {
        val map = MigrationMap(
            listOf(
                entry("old.a", "new.a"),
                entry("old.b", "new.b"),
            ),
        )
        val report = MigrationEngine.run(
            mapping = map,
            oldValues = mapOf("old.a" to bool(false), "old.b" to bool(true)),
            currentNewValues = mapOf("new.b" to bool(false)),
            targetVersion = 3,
            nowMs = 200,
        )
        // new.a 缺键由旧值回填；new.b 新旧并存，保留新值 false。
        assertEquals(bool(false), report.merged.getValue("new.a"))
        assertEquals(bool(false), report.merged.getValue("new.b"))
        assertEquals(1, report.backfilled.size)
        assertEquals(1, report.conflicts.size)
        assertEquals(3, report.version)
        assertEquals(200, report.migratedAtMs)
    }

    @Test
    fun `负版本号编排拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            MigrationEngine.run(MigrationMap.Empty, emptyMap(), emptyMap(), targetVersion = -1, nowMs = 1)
        }
    }

    @Test
    fun `负时间戳编排拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            MigrationEngine.run(MigrationMap.Empty, emptyMap(), emptyMap(), targetVersion = 1, nowMs = -1)
        }
    }

    @Test
    fun `空映射空快照出空回执`() {
        val report = MigrationEngine.run(MigrationMap.Empty, emptyMap(), emptyMap(), targetVersion = 0, nowMs = 0)
        assertTrue(report.merged.isEmpty())
        assertTrue(report.backfilled.isEmpty())
        assertTrue(report.conflicts.isEmpty())
        assertFalse(report.size() < 0)
    }
}
