package io.legado.app.core.a2.settings2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settings2 三包件（KeyRegistry / Migrator / SettingsStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：合法键登记、非法字符判 invalid、重复键标 dup 保留先登记；
 * 迁移缺源 noSource 跳过、目标已存 keepTarget 不覆盖；画像分母不除零。
 */
class Settings2Test {

    /** 正常：合法键名登记成功，回执带回规范键。 */
    @Test
    fun registerValidKey() {
        val registry = KeyRegistry()
        val result = registry.register("pref.general.font")
        assertEquals(KeyStatus.VALID, result.status)
        assertEquals("pref.general.font", result.canonical)
        assertEquals(1, registry.size())
    }

    /** 正常：含连字符与下划线的分段键合法。 */
    @Test
    fun registerHyphenUnderscoreSegment() {
        val registry = KeyRegistry()
        assertEquals(KeyStatus.VALID, registry.register("book-list_font.size").status)
    }

    /** 非法：空白键名判 invalid。 */
    @Test
    fun blankKeyInvalid() {
        val registry = KeyRegistry()
        val result = registry.register("   ")
        assertEquals(KeyStatus.INVALID, result.status)
        assertNull(result.canonical)
        assertEquals(1L, registry.snapshot().invalid)
    }

    /** 非法：含空格与感叹号等非法字符判 invalid。 */
    @Test
    fun illegalCharInvalid() {
        val registry = KeyRegistry()
        assertEquals(KeyStatus.INVALID, registry.register("pref font!").status)
        assertEquals(KeyStatus.INVALID, registry.register("pref#font").status)
    }

    /** 非法：首段以点起头或收尾判 invalid。 */
    @Test
    fun edgeSegmentInvalid() {
        val registry = KeyRegistry()
        assertEquals(KeyStatus.INVALID, registry.register(".pref").status)
        assertEquals(KeyStatus.INVALID, registry.register("pref.").status)
    }

    /** 非法：连续点形成空段判 invalid。 */
    @Test
    fun emptySegmentInvalid() {
        val registry = KeyRegistry()
        assertEquals(KeyStatus.INVALID, registry.register("pref..font").status)
    }

    /** 非法：数字起头判 invalid。 */
    @Test
    fun leadingDigitInvalid() {
        val registry = KeyRegistry()
        assertEquals(KeyStatus.INVALID, registry.register("9pref").status)
    }

    /** 边界：重复登记标 dup，先登记条目保留，不重复占位。 */
    @Test
    fun duplicateKeepsFirstRegistration() {
        val registry = KeyRegistry()
        registry.register("pref.font")
        val again = registry.register("pref.font")
        assertEquals(KeyStatus.DUP, again.status)
        assertEquals(1, registry.size())
        assertEquals(1L, registry.snapshot().dup)
    }

    /** 正常：写入键值后读回；未登记键读回 null，读次数照计。 */
    @Test
    fun writeThenRead() {
        val registry = KeyRegistry()
        registry.write("theme.mode", "dark")
        assertEquals("dark", registry.read("theme.mode"))
        assertNull(registry.read("theme.missing"))
        val stats = registry.snapshot()
        assertEquals(1L, stats.writes)
        assertEquals(2L, stats.reads)
    }

    /** 非法：写入非法键名被拒，不计入在册。 */
    @Test
    fun writeInvalidRejected() {
        val registry = KeyRegistry()
        val result = registry.write("bad key", "v")
        assertEquals(KeyStatus.INVALID, result.status)
        assertEquals(0, registry.size())
        assertEquals(1L, registry.snapshot().invalid)
    }

    /** 正常：迁移把空位旧值搬到新键，回执带迁入条目。 */
    @Test
    fun migrateMovesVacantTarget() {
        val migrator = Migrator()
        val result = migrator.migrate(
            listOf(MigrationMapping("old.font", "new.font")),
            source = mapOf("old.font" to "serif"),
            occupiedTargets = emptySet(),
        )
        assertEquals(1, result.migrated.size)
        assertEquals("serif", result.migrated.first().value)
        assertEquals(0, result.noSource)
        assertEquals(0, result.keepTarget)
    }

    /** 边界：源键缺失标 noSource 跳过，不产生迁入条目。 */
    @Test
    fun missingSourceSkipped() {
        val migrator = Migrator()
        val result = migrator.migrate(
            listOf(MigrationMapping("old.gone", "new.gone")),
            source = mapOf("other" to "x"),
            occupiedTargets = emptySet(),
        )
        assertTrue(result.migrated.isEmpty())
        assertEquals(1, result.noSource)
    }

    /** 边界：目标已存标 keepTarget 不覆盖，旧值不回灌。 */
    @Test
    fun occupiedTargetKept() {
        val migrator = Migrator()
        val result = migrator.migrate(
            listOf(MigrationMapping("old.mode", "new.mode")),
            source = mapOf("old.mode" to "light"),
            occupiedTargets = setOf("new.mode"),
        )
        assertTrue(result.migrated.isEmpty())
        assertEquals(1, result.keepTarget)
    }

    /** 非法：空旧键或空新键映射标 invalidMapping，计入 invalid 总账。 */
    @Test
    fun blankMappingRejected() {
        val migrator = Migrator()
        val result = migrator.migrate(
            listOf(MigrationMapping("", "new.key"), MigrationMapping("old.key", "  ")),
            source = emptyMap(),
            occupiedTargets = emptySet(),
        )
        assertEquals(2, result.invalidMapping)
        val stats = migrator.snapshot(SettingsStats.Empty)
        assertEquals(2L, stats.invalid)
    }

    /** 统计：迁移侧计数并入登记侧快照；空基线占比归零不除零。 */
    @Test
    fun statsMergeAndNoDivideByZero() {
        val registry = KeyRegistry()
        registry.write("a.b", "1")
        registry.write("a.b", "2")
        val migrator = Migrator()
        migrator.migrate(
            listOf(MigrationMapping("a.b", "c.d")),
            source = mapOf("a.b" to "1"),
            occupiedTargets = emptySet(),
        )
        val stats = migrator.snapshot(registry.snapshot())
        assertEquals(1L, stats.migrated)
        assertEquals(0L, stats.noSource)
        assertEquals(0.0, SettingsStats.Empty.rejectedRatio, 1e-9)
        assertFalse(stats.dup < 0L)
    }
}
