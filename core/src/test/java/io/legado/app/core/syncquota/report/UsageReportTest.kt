package io.legado.app.core.syncquota.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 用量报告层单测（纯 JVM，只用 org.junit）。
 * 覆盖：快照规整、峰值只升不降、分组环比、增长 / 持平 / 下降标记、除零保护、缺类型兜底。
 */
class UsageReportTest {

    // —— 快照 ——

    @Test
    fun `empty snapshot counts zero`() {
        val snapshot = UsageSnapshot.empty(1000L)
        assertEquals(0, snapshot.countOf("absent"))
        assertEquals(0, snapshot.total)
        assertEquals(1000L, snapshot.sampledAtMs)
    }

    @Test
    fun `of drops zero and negative entries`() {
        val snapshot = UsageSnapshot.of(mapOf("a" to 3, "b" to 0, "c" to -2), 1L)
        assertEquals(3, snapshot.countOf("a"))
        assertEquals(0, snapshot.countOf("b"))
        assertEquals(0, snapshot.countOf("c"))
        assertEquals(3, snapshot.total)
    }

    // —— 峰值 ——

    @Test
    fun `peak keeps historical maximum only`() {
        val peak = UsagePeak.empty()
            .record(UsageSnapshot.of(mapOf("a" to 5), 1L))
            .record(UsageSnapshot.of(mapOf("a" to 3, "b" to 8), 2L))

        assertEquals(5, peak.peakOf("a"))
        assertEquals(8, peak.peakOf("b"))
        assertEquals(0, peak.peakOf("c"))
        assertEquals(13, peak.totalPeak())
    }

    // —— 环比 ——

    @Test
    fun `compare rows carry growth flat flags and ratio`() {
        val previous = UsageSnapshot.of(mapOf("a" to 10, "b" to 4), 1L)
        val current = UsageSnapshot.of(mapOf("a" to 15, "b" to 4, "c" to 2), 2L)
        val report = UsageReport.compare(previous, current)

        val rowA = report.rowOf("a")!!
        assertTrue(rowA.grew)
        assertEquals(5, rowA.delta)
        assertEquals(1.5, rowA.ratio, 1e-9)

        val rowB = report.rowOf("b")!!
        assertTrue(rowB.flat)
        assertEquals(0, rowB.delta)

        assertEquals(2, report.grewCount)
    }

    @Test
    fun `ratio guards division by zero`() {
        val fromZero = UsageReportRow("c", previous = 0, current = 5)
        assertTrue(fromZero.ratio.isInfinite())
        assertTrue(fromZero.grew)

        val bothZero = UsageReportRow("d", previous = 0, current = 0)
        assertEquals(0.0, bothZero.ratio, 1e-9)
        assertTrue(bothZero.flat)
    }

    @Test
    fun `declined row carries negative delta and ratio`() {
        val row = UsageReportRow("a", previous = 8, current = 5)
        assertTrue(row.declined)
        assertEquals(-3, row.delta)
        assertEquals(0.625, row.ratio, 1e-9)
    }

    @Test
    fun `missing row returns null`() {
        val report = UsageReport.compare(
            UsageSnapshot.of(mapOf("a" to 1), 1L),
            UsageSnapshot.of(mapOf("a" to 2), 2L),
        )
        assertNull(report.rowOf("zzz"))
    }

    @Test
    fun `rows are sorted by kind`() {
        val report = UsageReport.compare(
            UsageSnapshot.of(mapOf("b" to 1), 1L),
            UsageSnapshot.of(mapOf("a" to 2, "c" to 3), 2L),
        )
        assertEquals(listOf("a", "b", "c"), report.rows.map { it.kind })
    }
}
