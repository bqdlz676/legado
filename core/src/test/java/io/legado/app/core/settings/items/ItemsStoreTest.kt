package io.legado.app.core.settings.items

import io.legado.app.core.settings.items.model.SettingValue
import io.legado.app.core.settings.items.store.SettingDiff
import io.legado.app.core.settings.items.store.SettingMigrate
import io.legado.app.core.settings.items.store.SettingSearch
import io.legado.app.core.settings.items.store.SettingSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * items/store 层单测（纯 JVM，只用 org.junit）。
 * 覆盖：快照取值 / 不可变 / 版本时间戳校验、diff 新增删除改值三类、迁移缺键补缺与
 * 废弃键清理留痕、apply 落地刷新版本时间戳、检索空关键词返空表 / 子串命中 / 高亮区间 / 域优先级。
 */
class ItemsStoreTest {

    private fun snapshot(version: Int, nowMs: Long, values: Map<String, SettingValue>) =
        SettingSnapshot(version = version, timestampMs = nowMs, values = values)

    // ---- SettingSnapshot ----

    @Test
    fun `快照取键命中`() {
        val snap = snapshot(1, 100, mapOf("reader.fontScale" to SettingValue.FloatValue(1.2f)))
        assertEquals(1.2f, (snap["reader.fontScale"] as SettingValue.FloatValue).value, 1e-6f)
    }

    @Test
    fun `快照缺键返 null`() {
        val snap = snapshot(1, 100, mapOf("reader.fontScale" to SettingValue.FloatValue(1.2f)))
        assertNull(snap["reader.lineSpacing"])
    }

    @Test
    fun `快照条数与包含判定`() {
        val snap = snapshot(1, 100, mapOf("a" to SettingValue.BoolValue(true)))
        assertEquals(1, snap.size())
        assertTrue(snap.contains("a"))
    }

    @Test
    fun `入参 Map 后续改动不影响快照`() {
        val mutable = mutableMapOf("a" to SettingValue.BoolValue(true))
        val snap = snapshot(1, 100, mutable)
        mutable["b"] = SettingValue.BoolValue(false)
        assertNull(snap["b"])
        assertEquals(1, snap.size())
    }

    @Test
    fun `版本号为负构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            snapshot(-1, 100, emptyMap())
        }
    }

    @Test
    fun `时间戳为负构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            snapshot(1, -1, emptyMap())
        }
    }

    // ---- SettingDiff ----

    @Test
    fun `diff 识别新增键`() {
        val old = snapshot(1, 100, mapOf("a" to SettingValue.BoolValue(true)))
        val new = snapshot(1, 200, mapOf(
            "a" to SettingValue.BoolValue(true),
            "b" to SettingValue.IntValue(2),
        ))
        val diff = SettingDiff.between(old, new)
        assertEquals(listOf("b"), diff.added)
        assertEquals(0, diff.removed.size)
        assertEquals(0, diff.changed.size)
    }

    @Test
    fun `diff 识别删除键`() {
        val old = snapshot(1, 100, mapOf(
            "a" to SettingValue.BoolValue(true),
            "b" to SettingValue.IntValue(2),
        ))
        val new = snapshot(1, 200, mapOf("a" to SettingValue.BoolValue(true)))
        val diff = SettingDiff.between(old, new)
        assertEquals(listOf("b"), diff.removed)
        assertEquals(0, diff.added.size)
    }

    @Test
    fun `diff 识别改值`() {
        val old = snapshot(1, 100, mapOf("a" to SettingValue.IntValue(1)))
        val new = snapshot(1, 200, mapOf("a" to SettingValue.IntValue(2)))
        val diff = SettingDiff.between(old, new)
        assertEquals(0, diff.added.size)
        assertEquals(0, diff.removed.size)
        assertEquals(1, diff.changed.size)
        assertEquals("a", diff.changed.first().key)
    }

    @Test
    fun `两快照一致时三类差异全空`() {
        val values = mapOf("a" to SettingValue.BoolValue(true))
        val diff = SettingDiff.between(snapshot(1, 100, values), snapshot(1, 200, values))
        assertEquals(0, diff.added.size)
        assertEquals(0, diff.removed.size)
        assertEquals(0, diff.changed.size)
    }

    // ---- SettingMigrate ----

    @Test
    fun `缺键补默认并留痕`() {
        val old = snapshot(1, 100, mapOf("reader.fontScale" to SettingValue.FloatValue(1f)))
        val defaults = mapOf(
            "reader.fontScale" to SettingValue.FloatValue(1.5f),
            "reader.lineSpacing" to SettingValue.FloatValue(1.5f),
        )
        val plan = SettingMigrate.plan(old, defaults, emptySet(), targetVersion = 2)
        assertTrue(plan.filled.containsKey("reader.lineSpacing"))
        assertTrue(plan.trace.any { it is SettingMigrate.MigrationTrace.MissingKeyFilled })
    }

    @Test
    fun `废弃键清理并留痕原值`() {
        val old = snapshot(1, 100, mapOf(
            "theme.old" to SettingValue.StringValue("legacy"),
            "reader.fontScale" to SettingValue.FloatValue(1f),
        ))
        val plan = SettingMigrate.plan(
            snapshot = old,
            defaults = emptyMap(),
            deprecatedKeys = setOf("theme.old"),
            targetVersion = 2,
        )
        assertEquals(listOf("theme.old"), plan.removed)
        assertTrue(plan.trace.any { it is SettingMigrate.MigrationTrace.DeprecatedKeyRemoved })
    }

    @Test
    fun `apply 落地刷新版本时间戳并完成补缺清理`() {
        val old = snapshot(1, 100, mapOf(
            "theme.old" to SettingValue.StringValue("legacy"),
            "reader.fontScale" to SettingValue.FloatValue(1f),
        ))
        val defaults = mapOf("reader.lineSpacing" to SettingValue.FloatValue(1.5f))
        val plan = SettingMigrate.plan(old, defaults, setOf("theme.old"), targetVersion = 2)
        val applied = SettingMigrate.apply(plan, old, nowMs = 200)
        assertEquals(2, applied.version)
        assertEquals(200, applied.timestampMs)
        assertEquals(false, applied.contains("theme.old"))
        assertTrue(applied.contains("reader.lineSpacing"))
    }

    // ---- SettingSearch ----

    private fun entries() = listOf(
        SettingSearch.SearchEntry("reader.fontScale", "fontScale", "阅读", "字号倍率"),
        SettingSearch.SearchEntry("reader.lineSpacing", "lineSpacing", "阅读", "行距倍数"),
    )

    @Test
    fun `空关键词返空表`() {
        assertEquals(0, SettingSearch.search(entries(), "").size)
    }

    @Test
    fun `纯空白关键词返空表`() {
        assertEquals(0, SettingSearch.search(entries(), "   　 ").size)
    }

    @Test
    fun `键名子串命中并带回高亮区间`() {
        val hits = SettingSearch.search(entries(), "font")
        assertEquals(1, hits.size)
        assertEquals(SettingSearch.MatchField.NAME, hits.first().field)
        assertEquals(0, hits.first().spans.first().start)
        assertEquals(4, hits.first().spans.first().endExclusive)
    }

    @Test
    fun `分组中文子串命中`() {
        val hits = SettingSearch.search(entries(), "阅读")
        assertEquals(2, hits.size)
        assertTrue(hits.all { it.field == SettingSearch.MatchField.GROUP })
    }

    @Test
    fun `无命中返空表`() {
        assertEquals(0, SettingSearch.search(entries(), "zzz").size)
    }

    @Test
    fun `同名域命中时键名域优先`() {
        val mixed = listOf(
            SettingSearch.SearchEntry("theme.silk", "silk", "外观", "silkInkGold 主题"),
        )
        val hits = SettingSearch.search(mixed, "silk")
        assertEquals(1, hits.size)
        assertEquals(SettingSearch.MatchField.NAME, hits.first().field)
    }
}
