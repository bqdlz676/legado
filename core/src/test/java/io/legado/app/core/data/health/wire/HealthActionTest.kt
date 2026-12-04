package io.legado.app.core.data.health.wire

import io.legado.app.core.data.DataDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HealthAction] 报告翻建议单测（纯 JVM，org.junit）。
 *
 * 覆盖点⑥：缺件 → Redownload（packId 本层留 null，由接线层回源包库回填）；漂移 → Reextract；
 * 未登记 → Ignore；探针异常 → ReportOnly；全健康返空表。
 */
class HealthActionTest {

    private fun result(path: String, status: ProbeStatus) = ProbeResult(
        domain = DataDomain.MEASURE,
        path = path,
        status = status,
        expectedBytes = 10L,
        actualBytes = 10L,
        shaRegistered = false,
        detail = null,
    )

    private fun reportOf(vararg results: ProbeResult) = HealthReport(
        partial = false,
        stoppedReason = null,
        results = results.toList(),
        selectedTotal = results.size,
    )

    @Test
    fun `建议映射 缺件重下 漂移重抽 正常不出条目`() {
        val report = reportOf(
            result("entity/missing.tsv", ProbeStatus.Missing),
            result("entity/drifted.tsv", ProbeStatus.Drifted),
            result("entity/healthy.tsv", ProbeStatus.Healthy),
        )

        val actions = HealthActionPlanner.plan(report)
        assertEquals("缺件 + 漂移共两条建议", 2, actions.size)

        val redownload = actions.firstOrNull { it is HealthAction.Redownload } as HealthAction.Redownload
        assertEquals("缺件建议路径回源", "entity/missing.tsv", redownload.path)
        assertNull("本层不持包归属，packId 留待接线层回填", redownload.packId)
        assertTrue("重下依据须说明无句柄", redownload.reason.contains("不在场"))

        val reextract = actions.firstOrNull { it is HealthAction.Reextract } as HealthAction.Reextract
        assertEquals("漂移建议路径回源", "entity/drifted.tsv", reextract.path)
        assertTrue("重抽依据须带字节口径", reextract.reason.contains("字节"))
    }

    @Test
    fun `未登记忽略 异常只上报`() {
        val report = reportOf(
            result("entity/unlisted.tsv", ProbeStatus.Unlisted),
            result("entity/error.tsv", ProbeStatus.Error("解析器爆炸")),
        )

        val actions = HealthActionPlanner.plan(report)
        assertEquals("两条留痕建议", 2, actions.size)
        assertTrue("未登记落 Ignore", actions.any { it is HealthAction.Ignore })
        assertTrue("探针异常落 ReportOnly", actions.any { it is HealthAction.ReportOnly })
    }

    @Test
    fun `全健康 建议清单为空`() {
        val report = reportOf(
            result("entity/h1.tsv", ProbeStatus.Healthy),
            result("entity/h2.tsv", ProbeStatus.Healthy),
        )
        assertTrue("全健康不应出修复建议", HealthActionPlanner.plan(report).isEmpty())
    }
}
