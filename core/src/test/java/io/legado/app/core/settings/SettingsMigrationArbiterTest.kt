package io.legado.app.core.settings

import io.legado.app.core.settings.SettingsMigrationArbiter.ConflictKind
import io.legado.app.core.settings.SettingsMigrationArbiter.ConfirmItem
import io.legado.app.core.settings.SettingsMigrationArbiter.DefaultSource
import io.legado.app.core.settings.SettingsMigrationArbiter.DeletedEntry
import io.legado.app.core.settings.SettingsMigrationArbiter.DeletionReason
import io.legado.app.core.settings.SettingsMigrationArbiter.MigrationRule
import io.legado.app.core.settings.SettingsMigrationArbiter.MigrationVerdict
import io.legado.app.core.settings.SettingsMigrationArbiter.ValueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SettingsMigrationArbiter] 迁移与回填裁决单测（纯 JVM，只用 org.junit）。
 * 锁定口径：同版本不动；老用户只回保守默认；转换失败留原值；三类删键；三类映射冲突；
 * 非法版本与空映射不可受理。每条用例标注「改坏哪条生产规则会让它红」。
 */
class SettingsMigrationArbiterTest {

    /** 夹具快捷规则：默认字符串直搬。 */
    private fun rule(
        old: String, new: String, kind: ValueKind = ValueKind.STRING,
        deprecated: Boolean = false, incompatible: Boolean = false,
        min: Long? = null, max: Long? = null, note: String = "",
    ) = MigrationRule(old, new, kind, deprecated, incompatible, min, max, note)

    /** 夹具快捷裁决：版本 1 → 2，其余表按需覆盖。 */
    private fun arbitrate(
        snapshot: Map<String, String>, oldV: Int = 1, targetV: Int = 2,
        rules: List<MigrationRule> = emptyList(),
        newDefaults: Map<String, String> = emptyMap(),
        legacyDefaults: Map<String, String> = emptyMap(),
        confirm: Set<String> = emptySet(),
    ) = SettingsMigrationArbiter.arbitrate(
        snapshot, oldV, targetV, rules, newDefaults, legacyDefaults, confirm,
    )

    @Test
    fun `same version returns snapshot unchanged`() {
        // 红点：同版本仍跑映射 / 回填，下面全等与清单空断言会红。
        val snapshot = mapOf("theme" to "dark", "font" to "song")
        val verdict = arbitrate(snapshot, oldV = 2, targetV = 2, rules = listOf(rule("theme", "app.theme")))
        assertEquals(true, verdict is MigrationVerdict.NoMigrationRequired)
        assertEquals(snapshot, verdict.result.migrated)
        assertTrue(verdict.result.deleted.isEmpty() && verdict.result.backfilled.isEmpty())
        assertEquals(0, verdict.result.failures.size)
    }

    @Test
    fun `fresh install empty snapshot backfills new user defaults`() {
        // 红点：首次安装错取保守默认，或缺键未回填，下面来源与值断言会红。
        val verdict = arbitrate(
            emptyMap(), rules = listOf(rule("legacy_font", "reading.fontSize")),
            newDefaults = mapOf("reading.fontSize" to "16", "anim" to "full"),
            legacyDefaults = mapOf("anim" to "restrained"),
        )
        assertEquals(true, verdict is MigrationVerdict.Migrated)
        assertEquals(2, verdict.result.backfilled.size)
        assertTrue(verdict.result.backfilled.all { it.source == DefaultSource.NEW_USER_DEFAULT })
        assertEquals("full", verdict.result.backfilled.first { it.newKey == "anim" }.value)
    }

    @Test
    fun `legacy user missing key backfills conservative default`() {
        // 红点：升级用户错吃新用户激进默认，下面来源断言会红。
        val verdict = arbitrate(
            mapOf("legacy_font" to "14"),
            rules = listOf(rule("legacy_font", "reading.fontSize")),
            newDefaults = mapOf("anim" to "full"), legacyDefaults = mapOf("anim" to "restrained"),
        )
        assertEquals(true, verdict is MigrationVerdict.Migrated)
        val anim = verdict.result.backfilled.first { it.newKey == "anim" }
        assertEquals(DefaultSource.LEGACY_CONSERVATIVE_DEFAULT, anim.source)
        assertEquals("restrained", anim.value)
        assertFalse(verdict.result.migrated.containsValue("full"))
    }

    @Test
    fun `legacy conservative missing key does not fall back to new user default`() {
        // 红点：保守表缺项静默落新用户默认，下面「未进迁移表」断言会红。
        val verdict = arbitrate(
            mapOf("legacy_font" to "14"), rules = listOf(rule("legacy_font", "reading.fontSize")),
            newDefaults = mapOf("anim" to "full"),
        )
        assertEquals(true, verdict is MigrationVerdict.NeedsConfirmation)
        assertEquals(0, verdict.result.backfilled.size)
        assertTrue(verdict.result.unresolvedBackfill.contains("anim"))
        assertFalse(verdict.result.migrated.containsKey("anim"))
    }

    @Test
    fun `mapped integer converts and writes new key`() {
        val verdict = arbitrate(mapOf("font_size" to "42"),
            rules = listOf(rule("font_size", "reading.fontSize", ValueKind.INTEGER)))
        assertEquals(true, verdict is MigrationVerdict.Migrated)
        assertEquals("42", verdict.result.migrated["reading.fontSize"])
    }

    @Test
    fun `mapped boolean normalizes true`() {
        val verdict = arbitrate(mapOf("bold" to "1"),
            rules = listOf(rule("bold", "reading.bold", ValueKind.BOOLEAN)))
        assertEquals("true", verdict.result.migrated["reading.bold"])
    }

    @Test
    fun `mapped decimal parses`() {
        val verdict = arbitrate(mapOf("scale" to "1.5"),
            rules = listOf(rule("scale", "reading.scale", ValueKind.DECIMAL)))
        assertEquals("1.5", verdict.result.migrated["reading.scale"])
    }

    @Test
    fun `string kind preserves empty value`() {
        // 红点：空串被当缺失丢弃，下面保留断言会红。
        val verdict = arbitrate(mapOf("note" to ""),
            rules = listOf(rule("note", "reading.note", ValueKind.STRING)))
        assertEquals("", verdict.result.migrated["reading.note"])
        assertEquals(0, verdict.result.failures.size)
    }

    @Test
    fun `deprecated old key deleted with deprecated reason`() {
        // 红点：弃用键残留进新快照，或删键原因错标，下面断言会红。
        val verdict = arbitrate(mapOf("old_theme" to "dark"),
            rules = listOf(rule("old_theme", "app.theme", deprecated = true, note = "主题键并入新框架")))
        val deleted = verdict.result.deleted.first()
        assertEquals("old_theme", deleted.oldKey)
        assertEquals(DeletionReason.DEPRECATED, deleted.reason)
        assertFalse(verdict.result.migrated.containsKey("old_theme"))
        assertFalse(verdict.result.migrated.containsKey("app.theme"))
        assertTrue(verdict.result.rollback.removedKeys.contains("old_theme"))
    }

    @Test
    fun `incompatible old key deleted with incompatible reason`() {
        val verdict = arbitrate(mapOf("legacy_trio" to "mixed"),
            rules = listOf(rule("legacy_trio", "new.mode", incompatible = true)))
        assertEquals(DeletionReason.TYPE_INCOMPATIBLE, verdict.result.deleted.first().reason)
        assertTrue(verdict.result.rollback.removedKeys.contains("legacy_trio"))
    }

    @Test
    fun `integer out of range deleted and flagged for confirmation`() {
        // 红点：越界值被静默接受，下面删键原因与待确认项断言会红。
        val verdict = arbitrate(mapOf("brightness" to "42"),
            rules = listOf(rule("brightness", "reading.brightness", ValueKind.INTEGER, min = 0, max = 10)))
        assertEquals(DeletionReason.OUT_OF_RANGE, verdict.result.deleted.first().reason)
        val confirm = verdict.result.confirmItems.first { it.key == "reading.brightness" }
        assertEquals("42", confirm.currentValue)
    }

    @Test
    fun `boolean parse failure keeps original in failure list not deleted`() {
        // 红点：转换失败丢原值或进删键清单，下面失败清单与保留断言会红。
        val verdict = arbitrate(mapOf("vibrate" to "yes"),
            rules = listOf(rule("vibrate", "reading.vibrate", ValueKind.BOOLEAN)))
        assertEquals(1, verdict.result.failures.size)
        assertEquals("yes", verdict.result.failures.first().rawValue)
        assertEquals(0, verdict.result.deleted.size)
        assertTrue(verdict.result.rollback.unresolvedRetained.contains("vibrate"))
        assertEquals(0, verdict.result.confirmItems.size)
    }

    @Test
    fun `non numeric integer goes to failure`() {
        val verdict = arbitrate(mapOf("count" to "abc"),
            rules = listOf(rule("count", "new.count", ValueKind.INTEGER)))
        assertEquals(1, verdict.result.failures.size)
        assertTrue(verdict.result.failures.first().detail.contains("整数"))
    }

    @Test
    fun `value over ten thousand chars goes to failure`() {
        // 红点：超长值被截断或静默写入，下面失败条数断言会红。
        val longValue = "字".repeat(SettingsMigrationArbiter.MAX_VALUE_LENGTH + 1)
        val verdict = arbitrate(mapOf("blob" to longValue),
            rules = listOf(rule("blob", "new.blob", ValueKind.STRING)))
        assertEquals(1, verdict.result.failures.size)
        assertTrue(verdict.result.failures.first().detail.contains("超长"))
    }

    @Test
    fun `unknown snapshot key retained as is`() {
        // 红点：未映射未知键被静默剔除，下面保留断言会红。
        val verdict = arbitrate(mapOf("old_theme" to "dark", "orphan" to "x"),
            rules = listOf(rule("old_theme", "app.theme")))
        assertTrue(verdict.result.retainedUnknown.contains("orphan"))
        assertEquals("x", verdict.result.migrated["orphan"])
    }

    @Test
    fun `old version zero is not acceptable`() {
        val verdict = arbitrate(mapOf("a" to "1"), oldV = 0, rules = listOf(rule("a", "b")))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
        assertFalse(verdict.reversible)
        assertEquals(0, (verdict as MigrationVerdict.NotAcceptable).conflicts.size)
    }

    @Test
    fun `negative old version is not acceptable`() {
        val verdict = arbitrate(mapOf("a" to "1"), oldV = -3, rules = listOf(rule("a", "b")))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
    }

    @Test
    fun `target version zero is not acceptable`() {
        val verdict = arbitrate(mapOf("a" to "1"), oldV = 1, targetV = 0, rules = listOf(rule("a", "b")))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
    }

    @Test
    fun `old version above target is not acceptable`() {
        val verdict = arbitrate(mapOf("a" to "1"), oldV = 3, targetV = 2, rules = listOf(rule("a", "b")))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
        assertTrue(verdict.notes.first().contains("拒绝回退迁移"))
    }

    @Test
    fun `empty mapping table is not acceptable`() {
        val verdict = arbitrate(mapOf("a" to "1"))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
        assertTrue(verdict.notes.first().contains("映射表为空"))
    }

    @Test
    fun `one old key targeting two new keys reports conflict`() {
        val verdict = arbitrate(mapOf("a" to "1"), rules = listOf(rule("a", "x"), rule("a", "y")))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
        val rejected = verdict as MigrationVerdict.NotAcceptable
        assertEquals(1, rejected.conflicts.size)
        assertEquals(ConflictKind.OLD_KEY_MULTI_TARGET, rejected.conflicts.first().kind)
    }

    @Test
    fun `mapping chain cycle reports conflict`() {
        val verdict = arbitrate(mapOf("a" to "1", "b" to "2"),
            rules = listOf(rule("a", "b"), rule("b", "a")))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
        assertTrue((verdict as MigrationVerdict.NotAcceptable).conflicts.any { it.kind == ConflictKind.CHAIN_CYCLE })
    }

    @Test
    fun `two old keys pointing to one new key reports conflict`() {
        val verdict = arbitrate(mapOf("a" to "1", "b" to "2"),
            rules = listOf(rule("a", "x"), rule("b", "x")))
        assertEquals(true, verdict is MigrationVerdict.NotAcceptable)
        assertEquals(ConflictKind.NEW_KEY_MULTI_SOURCE, (verdict as MigrationVerdict.NotAcceptable).conflicts.first().kind)
    }

    @Test
    fun `confirm key present in snapshot goes to needs confirmation`() {
        val verdict = arbitrate(mapOf("theme" to "dark"),
            rules = listOf(rule("theme", "app.theme")), confirm = setOf("theme"))
        assertEquals(true, verdict is MigrationVerdict.NeedsConfirmation)
        assertEquals(1, verdict.result.confirmItems.size)
        assertEquals("dark", verdict.result.confirmItems.first().currentValue)
        assertEquals(0, verdict.result.confirmMissing.size)
    }

    @Test
    fun `confirm key absent from snapshot recorded as missing not item`() {
        // 红点：不在快照的确认键被当成命中确认项，下面计数断言会红。
        val verdict = arbitrate(mapOf("theme" to "dark"),
            rules = listOf(rule("theme", "app.theme")), confirm = setOf("ghost"))
        assertEquals(true, verdict is MigrationVerdict.Migrated)
        assertEquals(0, verdict.result.confirmItems.size)
        assertEquals(listOf("ghost"), verdict.result.confirmMissing)
    }

    @Test
    fun `one failure one success yields partial migration`() {
        val verdict = arbitrate(mapOf("ok" to "5", "bad" to "maybe"),
            rules = listOf(rule("ok", "new.ok", ValueKind.INTEGER),
                rule("bad", "new.bad", ValueKind.BOOLEAN)))
        assertEquals(true, verdict is MigrationVerdict.PartialMigration)
        assertEquals(1, verdict.result.failures.size)
        assertEquals("5", verdict.result.migrated["new.ok"])
    }

    @Test
    fun `successful migration is reversible with rollback fields`() {
        val snapshot = mapOf("theme" to "dark", "font_size" to "14")
        val verdict = arbitrate(snapshot,
            rules = listOf(rule("theme", "app.theme"),
                rule("font_size", "reading.fontSize", ValueKind.INTEGER)))
        assertEquals(true, verdict is MigrationVerdict.Migrated)
        assertEquals(true, verdict.reversible)
        assertEquals(snapshot, verdict.result.rollback.originalSnapshot)
        assertEquals(0, verdict.result.rollback.unresolvedRetained.size)
    }

    @Test
    fun `backfill does not overwrite migrated value`() {
        val verdict = arbitrate(mapOf("font_size" to "7"),
            rules = listOf(rule("font_size", "reading.fontSize", ValueKind.INTEGER)),
            newDefaults = mapOf("reading.fontSize" to "9"),
            legacyDefaults = mapOf("reading.fontSize" to "8"))
        assertEquals("7", verdict.result.migrated["reading.fontSize"])
        assertTrue(verdict.result.backfilled.none { it.newKey == "reading.fontSize" })
    }

    @Test
    fun `invalid decimal goes to failure`() {
        val verdict = arbitrate(mapOf("ratio" to "xyz"),
            rules = listOf(rule("ratio", "new.ratio", ValueKind.DECIMAL)))
        assertEquals(1, verdict.result.failures.size)
        assertTrue(verdict.result.failures.first().detail.contains("数值"))
    }

    @Test
    fun `deleted entries carry reason and detail`() {
        val verdict = arbitrate(mapOf("legacy_trio" to "mixed", "old_theme" to "dark"),
            rules = listOf(rule("legacy_trio", "new.mode", incompatible = true),
                rule("old_theme", "app.theme", deprecated = true)))
        assertEquals(2, verdict.result.deleted.size)
        assertTrue(verdict.result.deleted.all { it.detail.isNotEmpty() })
        val reasons = verdict.result.deleted.map(DeletedEntry::reason).toSet()
        assertTrue(reasons.contains(DeletionReason.TYPE_INCOMPATIBLE))
        assertTrue(reasons.contains(DeletionReason.DEPRECATED))
    }

    @Test
    fun `confirm item lists preserved value alongside failure`() {
        val verdict = arbitrate(mapOf("vibrate" to "yes"),
            rules = listOf(rule("vibrate", "reading.vibrate", ValueKind.BOOLEAN)),
            confirm = setOf("vibrate"))
        val items = verdict.result.confirmItems.map(ConfirmItem::key)
        assertTrue(items.contains("vibrate"))
        assertEquals(1, verdict.result.failures.size)
    }
}
