package io.legado.app.core.a2.data2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * data2 对照实现纯 JVM 单测：域清单校验、增量/全量判定、坏行隔离、画像分桶。
 *
 * 断言回源生产件口径：缺件/漂移/损坏分型；多出件不判坏；空键与负版本隔离；
 * 行版本高于基版本为增量，都不高于为全量，混杂单列。
 */
class Data2Test {

    private fun record(key: String, checksum: String, version: Long) =
        DataRecord(key, checksum, version)

    /** 正常：清单与实况全对齐，ok 成立无问题。 */
    @Test
    fun inventoryAllMatch() {
        val expected = listOf(InventoryEntry("a", "aaa", 1))
        val actual = mapOf("a" to record("a", "aaa", 1))
        val report = InventoryValidator.validate(expected, actual)
        assertTrue(report.ok)
        assertTrue(report.issues.isEmpty())
    }

    /** 分型：实况缺件判 Missing。 */
    @Test
    fun missingRecord() {
        val expected = listOf(InventoryEntry("a", "aaa", 1))
        val report = InventoryValidator.validate(expected, emptyMap())
        assertEquals(listOf("a"), report.missing)
        assertFalse(report.ok)
    }

    /** 分型：实况多出件单列，不判坏。 */
    @Test
    fun extraRecordClamped() {
        val expected = listOf(InventoryEntry("a", "aaa", 1))
        val actual = mapOf("a" to record("a", "aaa", 1), "z" to record("z", "zzz", 1))
        val report = InventoryValidator.validate(expected, actual)
        assertEquals(listOf("z"), report.extra)
        assertTrue(report.ok)
    }

    /** 分型：版本号漂移判 VersionDrift。 */
    @Test
    fun versionDrift() {
        val expected = listOf(InventoryEntry("a", "aaa", 1))
        val actual = mapOf("a" to record("a", "aaa", 2))
        val report = InventoryValidator.validate(expected, actual)
        assertEquals(listOf("a"), report.drift)
        val issue = report.issues.first() as InventoryIssue.VersionDrift
        assertEquals(1L, issue.expected)
        assertEquals(2L, issue.actual)
    }

    /** 分型：校验和不符判 ChecksumMismatch。 */
    @Test
    fun checksumMismatch() {
        val expected = listOf(InventoryEntry("a", "aaa", 1))
        val actual = mapOf("a" to record("a", "bbb", 1))
        val report = InventoryValidator.validate(expected, actual)
        assertEquals(listOf("a"), report.mismatched)
    }

    /** 边界：空清单对空实况，无问题。 */
    @Test
    fun emptyInventoryEmptyActualClean() {
        val report = InventoryValidator.validate(emptyList(), emptyMap())
        assertTrue(report.ok)
        assertTrue(report.issues.isEmpty())
    }

    /** 规划：行版本都高于基版本判增量。 */
    @Test
    fun plannerIncremental() {
        val rows = listOf(RawRow("a", 5, "x"), RawRow("b", 6, "y"))
        val plan = ChangePlanner.plan(rows, baseVersion = 1L, targetVersion = 6L)
        assertEquals(ChangeKind.INCREMENTAL, plan.kind)
        assertTrue(plan.quarantined.isEmpty())
    }

    /** 规划：行版本都不高于基版本判全量。 */
    @Test
    fun plannerFull() {
        val rows = listOf(RawRow("a", 1, "x"), RawRow("b", 1, "y"))
        val plan = ChangePlanner.plan(rows, baseVersion = 3L, targetVersion = 3L)
        assertEquals(ChangeKind.FULL, plan.kind)
    }

    /** 规划：一部分高于基版本、一部分不高于，判混杂。 */
    @Test
    fun plannerMixed() {
        val rows = listOf(RawRow("a", 5, "x"), RawRow("b", 1, "y"))
        val plan = ChangePlanner.plan(rows, baseVersion = 3L, targetVersion = 5L)
        assertEquals(ChangeKind.MIXED, plan.kind)
    }

    /** 非法：空键行进隔离表，不进正式变更集。 */
    @Test
    fun blankKeyQuarantined() {
        val plan = ChangePlanner.plan(listOf(RawRow("  ", 1, "x")), baseVersion = 0L, targetVersion = 1L)
        assertEquals(1, plan.quarantined.size)
        assertTrue(plan.okRows.isEmpty())
    }

    /** 非法：负版本行进隔离表。 */
    @Test
    fun negativeVersionQuarantined() {
        val plan = ChangePlanner.plan(listOf(RawRow("a", -1L, "x")), baseVersion = 0L, targetVersion = 1L)
        assertEquals(1, plan.quarantined.size)
    }

    /** 边界：空行集默认判全量，不误判增量。 */
    @Test
    fun emptyRowsPlanFull() {
        val plan = ChangePlanner.plan(emptyList(), baseVersion = 0L, targetVersion = 1L)
        assertEquals(ChangeKind.FULL, plan.kind)
    }

    /** 画像：对账回执计入缺/坏/多出各桶。 */
    @Test
    fun statsReportBuckets() {
        val expected = listOf(InventoryEntry("a", "aaa", 1), InventoryEntry("b", "bbb", 1))
        val actual = mapOf("a" to record("a", "bbb", 1))
        val report = InventoryValidator.validate(expected, actual)
        val recorder = DataStats.Recorder()
        recorder.recordReport(report)
        val snap = recorder.snapshot()
        assertEquals(2, snap.invalid)
        assertEquals(0, snap.clamped)
    }

    /** 画像：变更规划计入可用行与隔离行，增量/全量分桶。 */
    @Test
    fun statsPlanBuckets() {
        val rows = listOf(RawRow("a", 5, "x"), RawRow("b", -1L, "y"))
        val plan = ChangePlanner.plan(rows, baseVersion = 1L, targetVersion = 5L)
        val recorder = DataStats.Recorder()
        recorder.recordPlan(plan)
        val snap = recorder.snapshot()
        assertEquals(1, snap.rowsOk)
        assertEquals(1, snap.quarantined)
        assertEquals(1, snap.incremental)
    }

    /** 边界：空记录器快照归零。 */
    @Test
    fun statsEmptyBaseline() {
        assertEquals(DataStats.Snapshot.Empty, DataStats.Recorder().snapshot())
    }
}
