package io.legado.app.core.data.volume

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PackageBudget] 报告行生成单测：`evaluate` 拆解 + `summarize` 汇总行作为 CI 出包报告的
 * 同口径入口（CI 侧 `docs/tools/package_budget_report.py` 按同一 head / tail 文案出报告行，
 * 两侧文案逐字对齐，不许各写一套）。
 *
 * 断言回源切片-21 §1.5/§1.6：内置（dex+so+assets+res）合计 ≤25MiB 放行；超限出明细；
 * 按需下载豁免资源单独成清单、不计入内置上限。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class PackageBudgetReportLineTest {

    private val mb: Long = 1024L * 1024L

    private fun entry(
        path: String,
        mbSize: Long,
        onDemand: Boolean,
        category: AssetCategory = AssetCategory.ASSETS,
    ) = AssetEntry(
        path = path,
        category = category,
        bytes = mbSize * mb,
        onDemand = onDemand,
        disposition = "",
    )

    @Test
    fun `放行汇总行含内置豁免合计与放行文案`() {
        // 红点：head 把豁免算进内置，或 tail 缺「在上限…内，放行」。
        val report = PackageBudget.evaluate(
            listOf(
                entry("assets/a.bin", 12, onDemand = false),
                entry("assets/b.pack", 40, onDemand = true),
            ),
        )
        val line = PackageBudget.summarize(report)
        assertTrue(line.startsWith("内置 ${12 * mb} 字节 / 豁免 ${40 * mb} 字节"))
        assertTrue(line.contains("在上限 ${PackageBudget.LIMIT_BYTES} 字节内，放行"))
        assertFalse(line.contains("明细"))
        assertFalse(report.overLimit)
    }

    @Test
    fun `超限汇总行含超上限字节与明细条数`() {
        // 红点：超限 tail 缺超支字节 / 明细条数，或明细清单与汇总数对不上。
        val report = PackageBudget.evaluate(
            listOf(
                entry("assets/big-pack.bin", 18, onDemand = false),
                entry("lib/x.so", 10, onDemand = false, category = AssetCategory.NATIVE_LIB),
                entry("assets/pack.tif", 50, onDemand = true),
            ),
        )
        val line = PackageBudget.summarize(report)
        assertTrue(line.contains("超上限 ${report.overBytes} 字节"))
        assertTrue(line.contains("明细 ${report.overEntries.size} 条待登记削减去向"))
        assertEquals(2, report.overEntries.size)
        assertTrue(report.overLimit)
    }

    @Test
    fun `空清单汇总行放行且合计为零`() {
        // 红点：空清单 head 合计非零，或被误判超限。
        val report = PackageBudget.evaluate(emptyList())
        val line = PackageBudget.summarize(report)
        assertTrue(line.startsWith("内置 0 字节 / 豁免 0 字节"))
        assertTrue(line.contains("放行"))
        assertEquals(0L, report.builtInBytes)
        assertEquals(0L, report.exemptBytes)
    }
}
