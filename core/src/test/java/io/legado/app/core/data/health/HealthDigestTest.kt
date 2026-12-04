package io.legado.app.core.data.health

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.MapAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [HealthDigest] 一句话摘要单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：空汇总回落文案、混合件分段人话、全正常只出正常段、入口未体检返 null；
 * 锁死口径：任何摘要文案不得含百分号。
 */
class HealthDigestTest {

    /** 造一份测试报告：域计数与汇总对齐，问题清单按需挂超时项。 */
    private fun report(
        total: Int,
        healthy: Int,
        degraded: Int,
        missing: Int,
        drifted: Int = 0,
        unlisted: Int = 0,
        timeouts: Int = 0,
    ): DataHealthReport {
        val domains = listOf(
            DomainHealth(
                domain = DataDomain.MEASURE,
                files = total,
                healthy = healthy,
                unlisted = unlisted,
                drifted = drifted,
                missing = missing,
                rows = 0L,
            ),
        )
        val issues = mutableListOf<Issue>()
        repeat(timeouts) {
            issues += Issue(DataDomain.CALENDAR.wire, Issue.LEVEL_TIMEOUT, "域探测超时")
        }
        return DataHealthReport(
            generatedAtUtc = "2026-12-03T00:00:00Z",
            domains = domains,
            issues = issues,
            summary = Summary(total, healthy, degraded, missing),
        )
    }

    @Test
    fun `空汇总 回落未探测文案且不含百分号`() {
        val text = HealthDigest.oneLineSummary(report(0, 0, 0, 0))
        assertEquals("空汇总应回落固定文案", "未探测到数据资产。", text)
        assertFalse("摘要文案不得含百分号", text.contains("%"))
    }

    @Test
    fun `混合件 分段人话且不含百分号`() {
        val text = HealthDigest.oneLineSummary(
            report(total = 4, healthy = 1, degraded = 2, missing = 1, drifted = 2),
        )
        // 分段次序：总数正常 → 字节漂移 → 缺文件；未登记 / 超时为 0 不出段。
        assertTrue("应含总数与正常数", text.contains("4 件中 1 件正常"))
        assertTrue("应含字节漂移段", text.contains("2 件字节漂移"))
        assertTrue("应含缺文件段", text.contains("1 件缺文件"))
        assertFalse("摘要文案不得含百分号", text.contains("%"))
    }

    @Test
    fun `全正常 只出正常段`() {
        val text = HealthDigest.oneLineSummary(report(3, 3, 0, 0))
        assertEquals("全正常应只出正常段", "3 件中 3 件正常。", text)
        assertFalse("摘要文案不得含百分号", text.contains("%"))
    }

    @Test
    fun `入口未体检 摘要返null 刷新后出文案`() {
        val probe = DataHealthProbe({ _, _ -> null }, MapAssetSource { null })
        val entry = HealthEntry.create(probe)

        assertNull("未体检不应出摘要", entry.oneLineSummary())
        assertNull("未体检不应有报告", entry.lastReport())

        val refreshed = entry.refresh()
        assertNotNull("刷新后应落存报告", entry.lastReport())
        assertNotNull("刷新后应出摘要", entry.oneLineSummary())
        assertFalse("摘要文案不得含百分号", entry.oneLineSummary()!!.contains("%"))
        assertEquals("刷新返回报告应与最近报告同源", refreshed, entry.lastReport())
    }
}
