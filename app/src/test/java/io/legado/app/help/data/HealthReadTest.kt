package io.legado.app.help.data

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.health.DataHealthReport
import io.legado.app.core.data.health.DomainHealth
import io.legado.app.core.data.health.Issue
import io.legado.app.core.data.health.Summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [resolveHealthRead] 两条分支纯 JVM 单测：报告在场消费报告值；报告缺席回落 missSnapshot，
 * 不造摘要、不混入兜底路径。不引 Android / ui 类型。
 */
class HealthReadTest {

    private fun sampleReport(): DataHealthReport = DataHealthReport(
        generatedAtUtc = "2026-12-16T00:00:00Z",
        domains = listOf(
            DomainHealth(
                domain = DataDomain.DICT,
                files = 3,
                healthy = 2,
                unlisted = 0,
                drifted = 1,
                missing = 1,
                rows = 3L,
            ),
        ),
        issues = listOf(
            Issue(
                path = "dict/en_dict.tsv",
                level = Issue.LEVEL_MISSING,
                reason = "清单登记但不在场",
                samples = listOf("dict/en_dict.tsv", "dict/extra.tsv"),
            ),
            Issue(
                path = "dict/drift.bin",
                level = Issue.LEVEL_DRIFTED,
                reason = "字节数与清单不符",
                samples = listOf("dict/drift.bin"),
            ),
        ),
        summary = Summary(totalFiles = 3, healthyFiles = 2, degradedFiles = 1, missingFiles = 1),
    )

    @Test
    fun `报告在场时消费摘要与缺失路径 不混入快照兜底`() {
        val read = resolveHealthRead(
            report = sampleReport(),
            missSnapshot = listOf("fallback/runtime-miss.tsv"),
        )
        assertTrue("报告在场应标记来自报告", read.fromReport)
        assertTrue("摘要应回读报告一句话结论", read.summaryLine?.contains("件正常") == true)
        assertTrue("缺失路径取报告 Missing 桶代表路径", "dict/en_dict.tsv" in read.missingPaths)
        assertTrue("缺失路径取报告保留明细", "dict/extra.tsv" in read.missingPaths)
        assertFalse("漂移桶路径不进缺失集", "dict/drift.bin" in read.missingPaths)
        assertFalse("快照兜底路径不混入报告分支", "fallback/runtime-miss.tsv" in read.missingPaths)
    }

    @Test
    fun `报告缺席时回落 missSnapshot 不造体检摘要`() {
        val read = resolveHealthRead(
            report = null,
            missSnapshot = listOf("dict/a.tsv", "dict/b.tsv"),
        )
        assertFalse("报告缺席应标记回落快照", read.fromReport)
        assertNull("回落分支不出造摘要文案", read.summaryLine)
        assertEquals("缺失路径原样回落快照", listOf("dict/a.tsv", "dict/b.tsv"), read.missingPaths)
    }


    @Test
    fun `报告缺失明细全量保留 读取侧不二次截断`() {
        // 守卫：报告 Missing 桶带出二十五条明细时，读数侧全量保留，不按二十条再截一道；
        // 读数侧若重新 take(20) 本用例红（第二十一条丢失）。
        val samples = (1..25).map { "dict/word_$it.tsv" }
        val report = DataHealthReport(
            generatedAtUtc = "2026-12-16T00:00:00Z",
            domains = listOf(
                DomainHealth(
                    domain = DataDomain.DICT,
                    files = 25,
                    healthy = 0,
                    unlisted = 0,
                    drifted = 0,
                    missing = 25,
                    rows = 25L,
                ),
            ),
            issues = listOf(
                Issue(
                    path = samples.first(),
                    level = Issue.LEVEL_MISSING,
                    reason = "清单登记但不在场",
                    samples = samples,
                ),
            ),
            summary = Summary(totalFiles = 25, healthyFiles = 0, degradedFiles = 0, missingFiles = 25),
        )
        val read = resolveHealthRead(report, emptyList())
        assertEquals("读数侧应保留全量明细", 25, read.missingPaths.size)
        assertTrue("第二十一条明细应在缺失集内", "dict/word_21.tsv" in read.missingPaths)
    }

    @Test
    fun `报告缺失路径同因重复去重保序`() {
        val report = sampleReport()
        val read = resolveHealthRead(report, emptyList())
        assertEquals(
            "代表路径与明细重复只留一条",
            listOf("dict/en_dict.tsv", "dict/extra.tsv"),
            read.missingPaths,
        )
    }
}
