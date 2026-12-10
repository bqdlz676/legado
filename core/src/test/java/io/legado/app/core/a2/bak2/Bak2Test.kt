package io.legado.app.core.a2.bak2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bak2 三件（Plan / Verify / BakStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：基准在且有变动判 INCREMENTAL；基准缺失降级全量标
 * baseMissing；空清单标 emptyInput；校验缺表进 missing、和不符进 mismatch；
 * 统计计数与平均耗时体积逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Bak2Test {

    /** 正常：基准在、部分表时间戳更新，判 INCREMENTAL，变动表入清单。 */
    @Test
    fun incrementalOnlyCarriesChangedTables() {
        val current = listOf(
            TableEntry("shelf", 200L),
            TableEntry("rule", 150L),
        )
        val base = listOf(
            TableEntry("shelf", 100L),
            TableEntry("rule", 150L),
        )
        val plan = BackupPlanner.plan(current, base)
        assertEquals(BackupKind.INCREMENTAL, plan.kind)
        assertFalse(plan.baseMissing)
        assertFalse(plan.emptyInput)
        assertEquals(listOf("shelf"), plan.changedTables)
    }

    /** 正常：基准在、全部未变动，判 FULL 且待打包清单为空。 */
    @Test
    fun noChangeIsFullWithEmptyChanged() {
        val current = listOf(TableEntry("shelf", 100L))
        val base = listOf(TableEntry("shelf", 100L))
        val plan = BackupPlanner.plan(current, base)
        assertEquals(BackupKind.FULL, plan.kind)
        assertTrue(plan.changedTables.isEmpty())
    }

    /** 边界：基准快照缺失，降级全量标 baseMissing，清单带走全部当前表。 */
    @Test
    fun missingBaseFallsBackToFull() {
        val current = listOf(TableEntry("shelf", 100L), TableEntry("rule", 50L))
        val plan = BackupPlanner.plan(current, base = null)
        assertEquals(BackupKind.FULL, plan.kind)
        assertTrue(plan.baseMissing)
        assertEquals(listOf("shelf", "rule"), plan.changedTables)
    }

    /** 边界：当前清单为空，标 emptyInput 且待打包清单为空。 */
    @Test
    fun emptyInputReturnsEmptyPlan() {
        val plan = BackupPlanner.plan(emptyList(), base = null)
        assertTrue(plan.emptyInput)
        assertTrue(plan.changedTables.isEmpty())
        assertFalse(plan.baseMissing)
    }

    /** 正常：基准中没有的新表，即使时间戳较早也判增量带走。 */
    @Test
    fun tableAbsentInBaseIsIncremental() {
        val current = listOf(TableEntry("new-table", 10L))
        val base = listOf(TableEntry("shelf", 100L))
        val plan = BackupPlanner.plan(current, base)
        assertEquals(BackupKind.INCREMENTAL, plan.kind)
        assertEquals(listOf("new-table"), plan.changedTables)
    }

    /** 边界：时间戳相等视为未变动，不进增量清单。 */
    @Test
    fun equalTimestampIsUnchanged() {
        val current = listOf(TableEntry("rule", 150L))
        val base = listOf(TableEntry("rule", 150L))
        val plan = BackupPlanner.plan(current, base)
        assertTrue(plan.changedTables.isEmpty())
        assertEquals(BackupKind.FULL, plan.kind)
    }

    /** 正常：期望与实际逐条一致，校验完整。 */
    @Test
    fun matchingTablesAreComplete() {
        val expected = listOf(VerifiedTable("shelf", "aaa111"))
        val actual = listOf(VerifiedTable("shelf", "aaa111"))
        val result = BackupVerifier.verify(expected, actual)
        assertFalse(result.incomplete)
        assertTrue(result.missingTables.isEmpty())
        assertTrue(result.mismatchTables.isEmpty())
    }

    /** 非法：实际缺表，标 incomplete 并列出缺表名。 */
    @Test
    fun missingTableIsListed() {
        val expected = listOf(
            VerifiedTable("shelf", "aaa111"),
            VerifiedTable("rule", "bbb222"),
        )
        val actual = listOf(VerifiedTable("shelf", "aaa111"))
        val result = BackupVerifier.verify(expected, actual)
        assertTrue(result.incomplete)
        assertEquals(listOf("rule"), result.missingTables)
        assertTrue(result.mismatchTables.isEmpty())
    }

    /** 非法：表都在但校验和不符，标 incomplete 并进 mismatch 明细。 */
    @Test
    fun checksumMismatchIsListed() {
        val expected = listOf(VerifiedTable("shelf", "aaa111"))
        val actual = listOf(VerifiedTable("shelf", "zzz999"))
        val result = BackupVerifier.verify(expected, actual)
        assertTrue(result.incomplete)
        assertTrue(result.missingTables.isEmpty())
        assertEquals(listOf("shelf"), result.mismatchTables)
    }

    /** 边界：实际多出的表不破坏完整性，不进任何异常明细。 */
    @Test
    fun extraActualTableIsNotIncomplete() {
        val expected = listOf(VerifiedTable("shelf", "aaa111"))
        val actual = listOf(
            VerifiedTable("shelf", "aaa111"),
            VerifiedTable("extra", "ccc333"),
        )
        val result = BackupVerifier.verify(expected, actual)
        assertFalse(result.incomplete)
    }

    /** 对账：校验和算法标签为 FNV1A-32，同内容复算一致，空内容有确定 8 位值。 */
    @Test
    fun checksumIsDeterministicAndLabeled() {
        assertEquals("FNV1A-32", BackupVerifier.CHECKSUM_ALGORITHM)
        assertEquals(BackupVerifier.checksum("书架"), BackupVerifier.checksum("书架"))
        val empty = BackupVerifier.checksum("")
        assertEquals(empty, BackupVerifier.checksum(""))
        assertEquals(8, empty.length)
    }

    /** 对账：计划类型、baseMissing/emptyInput 与平均耗时体积逐项入账。 */
    @Test
    fun statsCountPlansAndAverageRun() {
        val recorder = BakStatsRecorder()
        val full = BackupPlanner.plan(listOf(TableEntry("shelf", 1L)), base = null)
        val inc = BackupPlanner.plan(
            listOf(TableEntry("shelf", 2L)),
            listOf(TableEntry("shelf", 1L)),
        )
        recorder.recordPlan(full, durationMillis = 100L, bytes = 500L)
        recorder.recordPlan(inc, durationMillis = 200L, bytes = 1500L)
        recorder.recordVerify(BackupVerifier.verify(emptyList(), emptyList()))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.backupCount)
        assertEquals(1L, stats.fullCount)
        assertEquals(1L, stats.incrementalCount)
        assertEquals(1L, stats.baseMissingCount)
        assertEquals(0L, stats.emptyInputCount)
        assertEquals(150.0, stats.avgDurationMillis, 1e-9)
        assertEquals(1000.0, stats.avgBytes, 1e-9)
    }

    /** 兜底：无记录时平均耗时与体积返 0，计数全归零。 */
    @Test
    fun emptyRecorderBaselineIsZero() {
        val stats = BakStatsRecorder().snapshot()
        assertEquals(0.0, stats.avgDurationMillis, 1e-9)
        assertEquals(0.0, stats.avgBytes, 1e-9)
        assertEquals(BakStats.Empty, stats)
    }
}
