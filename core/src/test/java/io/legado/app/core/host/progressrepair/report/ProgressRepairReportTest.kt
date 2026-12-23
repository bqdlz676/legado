package io.legado.app.core.host.progressrepair.report

import io.legado.app.core.host.progressrepair.detect.AnomalyHit
import io.legado.app.core.host.progressrepair.detect.AnomalyKind
import io.legado.app.core.host.progressrepair.detect.ProgressSnapshot
import io.legado.app.core.host.progressrepair.repair.RepairOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * report 子包单测：汇总空批不除零、说明非空、修复率口径、报告清单快照不可回写。
 * 测试框架仅 org.junit。
 */
class ProgressRepairReportTest {

    private fun hit(kind: AnomalyKind) = AnomalyHit(
        kind = kind,
        bookId = "b1",
        oldChapter = 5,
        newChapter = 3,
        oldOffset = 30,
        newOffset = 10,
        oldTotalChapters = 100,
        newTotalChapters = 80,
        elapsedMs = -1L,
        detail = "测试证据",
    )

    private fun result(chapter: Int) = ProgressSnapshot("b1", chapter, 10, 20_000L, 100)

    @Test
    fun `empty summary has zero counts and zero rate without division`() {
        val summary = RepairSummary.from(emptyList())
        assertEquals(0, summary.totalBooks)
        assertEquals(0, summary.anomalyBooks)
        assertEquals(0, summary.repairedBooks)
        assertEquals(0, summary.keptBooks)
        assertEquals(0f, summary.repairRate, 1e-6f)
        assertEquals(RepairSummary.EMPTY, summary)
    }

    @Test
    fun `summary aggregates repaired kept and anomaly counts`() {
        val reports = listOf(
            RepairReport.of("b1", listOf(hit(AnomalyKind.CHAPTER_BACKWARD)), RepairOption.ADOPT_NEW, result(6), "理由", "说明"),
            RepairReport.of("b2", listOf(hit(AnomalyKind.STALLED)), RepairOption.KEEP_OLD, null, "理由", "说明"),
            RepairReport.of("b3", listOf(hit(AnomalyKind.CHAPTER_SHRINK)), RepairOption.MIDDLE, result(4), "理由", "说明"),
        )
        val summary = RepairSummary.from(reports)
        assertEquals(3, summary.totalBooks)
        assertEquals(3, summary.anomalyBooks)
        assertEquals(2, summary.repairedBooks)
        assertEquals(1, summary.keptBooks)
        assertEquals(2f / 3f, summary.repairRate, 1e-6f)
    }

    @Test
    fun `empty stats have zero rates without division`() {
        assertEquals(0, RepairStats.EMPTY.totalCount)
        assertEquals(0f, RepairStats.EMPTY.repairRate, 1e-6f)
        assertEquals(0f, RepairStats.EMPTY.rollbackRate, 1e-6f)
    }

    @Test
    fun `stats compute repair and rollback rates`() {
        val stats = RepairStats(totalCount = 10, repairedCount = 6, rollbackCount = 4)
        assertEquals(0.6f, stats.repairRate, 1e-6f)
        assertEquals(0.4f, stats.rollbackRate, 1e-6f)
    }

    @Test
    fun `note is non blank for every kind and option combination`() {
        AnomalyKind.values().forEach { kind ->
            RepairOption.values().forEach { option ->
                assertTrue(RepairNote.explain(kind, option).isNotBlank())
            }
        }
    }

    @Test
    fun `note tail matches chosen option`() {
        assertTrue(RepairNote.explain(AnomalyKind.CHAPTER_BACKWARD, RepairOption.KEEP_OLD).contains("不回退"))
        assertTrue(RepairNote.explain(AnomalyKind.STALLED, RepairOption.ADOPT_NEW).contains("刷新进度"))
        assertTrue(RepairNote.explain(AnomalyKind.CHAPTER_SHRINK, RepairOption.MIDDLE).contains("折中"))
    }

    @Test
    fun `fallback note is non blank`() {
        assertTrue(RepairNote.fallback().isNotBlank())
    }

    @Test
    fun `report anomaly list is snapshotted against external mutation`() {
        val source = mutableListOf(hit(AnomalyKind.INDEX_OUT_OF_RANGE))
        val report = RepairReport.of("b1", source, RepairOption.KEEP_OLD, null, "理由", "说明")
        source.clear()
        assertEquals(1, report.anomalyCount)
        assertTrue(report.hasAnomaly)
        assertEquals(AnomalyKind.INDEX_OUT_OF_RANGE, report.anomalies.single().kind)
    }

    @Test
    fun `report carries book id option reason and note`() {
        val report = RepairReport.of(
            "b9",
            listOf(hit(AnomalyKind.STALLED)),
            RepairOption.ADOPT_NEW,
            result(7),
            "旧件停滞，采用新时刻",
            RepairNote.explain(AnomalyKind.STALLED, RepairOption.ADOPT_NEW),
        )
        assertEquals("b9", report.bookId)
        assertEquals(RepairOption.ADOPT_NEW, report.option)
        assertTrue(report.reason.isNotBlank())
        assertTrue(report.note.isNotBlank())
    }
}
