package io.legado.app.core.a2.preset2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * preset2 对照实现单测：覆盖正常 / 边界 / 非法三类输入，断言合并继承与迁移链口径。
 */
class Preset2Test {

    private fun config(version: Int, vararg pairs: Pair<String, String>) =
        PresetConfig(version, pairs.toMap())

    // 正常：同键 override 覆盖 base。
    @Test
    fun mergeOverrideWinsSameKey() {
        val base = config(1, "theme" to "light", "font" to "sans")
        val override = config(2, "theme" to "dark")
        val result = PresetMerger.merge(base, override)
        assertEquals("dark", result.merged.values.getValue("theme"))
        assertTrue(result.overridden.contains("theme"))
    }

    // 正常：base 独有键被继承保留。
    @Test
    fun mergeInheritsBaseOnlyKeys() {
        val base = config(1, "theme" to "light", "font" to "sans")
        val override = config(2, "theme" to "dark")
        val result = PresetMerger.merge(base, override)
        assertEquals("sans", result.merged.values.getValue("font"))
        assertTrue(result.inherited.contains("font"))
    }

    // 正常：合并后版本取 override 版本。
    @Test
    fun mergedVersionFromOverride() {
        val result = PresetMerger.merge(config(1, "a" to "1"), config(3, "b" to "2"))
        assertEquals(3, result.merged.version)
    }

    // 边界：override 版本非正时沿用 base 版本。
    @Test
    fun mergeFallsBackBaseVersionWhenOverrideInvalid() {
        val result = PresetMerger.merge(config(2, "a" to "1"), config(0, "b" to "2"))
        assertEquals(2, result.merged.version)
    }

    // 边界：override 无键时 base 全部进入继承列表。
    @Test
    fun mergeEmptyOverrideInheritsAll() {
        val result = PresetMerger.merge(config(1, "a" to "1", "b" to "2"), config(1))
        assertEquals(2, result.inherited.size)
        assertEquals(0, result.overridden.size)
    }

    // 正常：单步迁移升到目标版本。
    @Test
    fun migrateSingleStepReachesTarget() {
        val step = MigrationStep(1, 2) { c -> c.copy(values = c.values + ("new" to "x")) }
        val result = PresetMigrator.migrate(config(1, "a" to "1"), 2, listOf(step))
        assertEquals(2, result.result.version)
        assertEquals("x", result.result.values.getValue("new"))
        assertEquals(EntryTag.ASSUMED, result.tag)
    }

    // 正常：多步迁移链逐级升到目标。
    @Test
    fun migrateMultiStepChain() {
        val steps = listOf(
            MigrationStep(1, 2) { it.copy(values = it.values + ("s1" to "1")) },
            MigrationStep(2, 3) { it.copy(values = it.values + ("s2" to "2")) },
        )
        val result = PresetMigrator.migrate(config(1), 3, steps)
        assertEquals(3, result.result.version)
        assertEquals(listOf(2, 3), result.applied)
    }

    // 边界：已是目标版本不做变换。
    @Test
    fun migrateAlreadyTargetNoOp() {
        val result = PresetMigrator.migrate(config(3, "a" to "1"), 3, emptyList())
        assertEquals(EntryTag.ASSUMED, result.tag)
        assertTrue(result.applied.isEmpty())
    }

    // 边界：缺迁移步骤时止步当前版本，标 CLAMPED。
    @Test
    fun migrateMissingStepStopsEarly() {
        val result = PresetMigrator.migrate(config(1), 4, emptyList())
        assertEquals(1, result.result.version)
        assertEquals(EntryTag.CLAMPED, result.tag)
    }

    // 非法：版本非正不执行迁移，标 INVALID。
    @Test
    fun migrateInvalidVersionRejected() {
        val result = PresetMigrator.migrate(config(0), 2, emptyList())
        assertEquals(EntryTag.INVALID, result.tag)
    }

    // 非法：要求降级不执行变换，标 INVALID。
    @Test
    fun migrateDowngradeRejected() {
        val result = PresetMigrator.migrate(config(5), 2, emptyList())
        assertEquals(EntryTag.INVALID, result.tag)
    }

    // 正常：迁移步内可改名 / 补键，变换结果落库。
    @Test
    fun migrateStepTransformsValues() {
        val step = MigrationStep(1, 2) { c ->
            c.copy(values = c.values - "old" + ("renamed" to c.values.getValue("old")))
        }
        val result = PresetMigrator.migrate(config(1, "old" to "v"), 2, listOf(step))
        assertEquals("v", result.result.values.getValue("renamed"))
        assertTrue(!result.result.values.containsKey("old"))
    }

    // 正常：差异预览分列新增 / 缺失 / 覆盖；空预设判定与迁移可达性校验。
    @Test
    fun diffAndReachabilityHelpers() {
        val base = config(1, "a" to "1", "b" to "2")
        val override = config(2, "a" to "9", "c" to "3")
        val diff = PresetMerger.diff(base, override)
        assertEquals(listOf("c"), diff.added)
        assertEquals(listOf("b"), diff.removed)
        assertEquals(listOf("a"), diff.changed)
        assertTrue(PresetMerger.isEmpty(config(0)))
        assertTrue(PresetMigrator.isDowngrade(5, 2))
        val steps = listOf(MigrationStep(1, 2) { it }, MigrationStep(2, 3) { it })
        assertTrue(PresetMigrator.canReach(config(1), 3, steps))
        assertFalse(PresetMigrator.canReach(config(1), 4, steps))
    }

    // 正常：记录仪合并继承 / 覆盖键次分别累计。
    @Test
    fun statsRecorderTracksMergeKeys() {
        val recorder = PresetStatsRecorder()
        recorder.recordMerge(PresetMerger.merge(config(1, "a" to "1", "b" to "2"), config(2, "a" to "9")))
        val snap = recorder.snapshot()
        assertEquals(1, snap.merges)
        assertEquals(1, snap.inheritedKeys)
        assertEquals(1, snap.overriddenKeys)
    }

    // 正常：记录仪迁移按达目标 / 非法分别入账；空基线归零。
    @Test
    fun statsRecorderTracksMigration() {
        val recorder = PresetStatsRecorder()
        recorder.recordMigration(PresetMigrator.migrate(config(1), 1, emptyList()))
        recorder.recordMigration(PresetMigrator.migrate(config(0), 2, emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.migrations)
        assertEquals(1, snap.reachedTarget)
        assertEquals(1, snap.invalidInputs)
        assertEquals(PresetStatsSnapshot.EMPTY.merges, 0)
    }
}
