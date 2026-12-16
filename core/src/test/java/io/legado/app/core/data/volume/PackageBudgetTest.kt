package io.legado.app.core.data.volume

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PackageBudget] 内置包体积拆解与 ≤160MiB 判定纯函数单测（纯 JVM）。
 *
 * 断言回源切片-21 §1.5/§1.6：内置（dex+so+assets+res）合计 ≤160MiB 放行；超限出明细；
 * 按需下载豁免资源单独成清单、不计入内置上限；负字节钳 0；同输入两次拆解一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class PackageBudgetTest {

    private val mb: Long = 1024L * 1024L

    private fun entry(
        path: String,
        mbSize: Long,
        onDemand: Boolean = false,
        category: AssetCategory = AssetCategory.OTHER,
        disposition: String = "",
    ) = AssetEntry(
        path = path,
        category = category,
        bytes = mbSize * mb,
        onDemand = onDemand,
        disposition = disposition,
    )

    @Test
    fun `内置合计在上限内判放行`() {
        // 红点：口径把豁免或其它段重复计入，未超限误判超限。
        val report = PackageBudget.evaluate(
            listOf(
                entry("dex/classes.dex", 12, category = AssetCategory.DEX),
                entry("lib/arm64.so", 8, category = AssetCategory.NATIVE_LIB),
                entry("assets/guide.json", 3, category = AssetCategory.ASSETS),
            ),
        )
        assertFalse(report.overLimit)
        assertEquals(VolumeVerdict.PASS, report.verdict)
        assertEquals(0L, report.overBytes)
        assertTrue(report.overEntries.isEmpty())
        assertTrue(PackageBudget.summarize(report).contains("放行"))
    }

    @Test
    fun `按需下载豁免资源不计入内置上限且单独成清单`() {
        // 红点：豁免大资源被算进内置，离线首启依赖未下载资源，或豁免清单不可枚举。
        val report = PackageBudget.evaluate(
            listOf(
                entry("dex/classes.dex", 10, category = AssetCategory.DEX),
                entry("assets/elevation.tif", 60, onDemand = true),
                entry("assets/satellite.jpg", 40, onDemand = true),
            ),
        )
        assertFalse(report.overLimit)
        assertEquals(10 * mb, report.builtInBytes)
        assertEquals(100 * mb, report.exemptBytes)
        assertEquals(2, report.exemptEntries.size)
        assertEquals(0L, report.overBytes)
    }

    @Test
    fun `内置超限判打回并出按字节降序的明细清单`() {
        // 红点：超限仍放行；或明细缺路径 / 字节；排序不稳定导致两次清单错位。
        val report = PackageBudget.evaluate(
            listOf(
                entry("assets/big-pack.bin", 150, disposition = "砍至按需下载"),
                entry("lib/arm64.so", 20, category = AssetCategory.NATIVE_LIB),
                entry("assets/satellite.jpg", 50, onDemand = true),
            ),
        )
        assertTrue(report.overLimit)
        assertEquals(VolumeVerdict.OVER_LIMIT, report.verdict)
        val builtTotal = 170 * mb
        assertEquals(builtTotal, report.builtInBytes)
        assertEquals(builtTotal - PackageBudget.LIMIT_BYTES, report.overBytes)
        assertEquals(2, report.overEntries.size)
        // 明细按字节降序：150MB 条目在前。
        assertEquals("assets/big-pack.bin", report.overEntries[0].path)
        assertEquals(150 * mb, report.overEntries[0].bytes)
        assertTrue(report.overEntries[0].disposition.isNotEmpty())
        assertTrue(PackageBudget.summarize(report).contains("明细"))
    }

    @Test
    fun `内置上限单源钉死 160 MiB`() {
        // 红点：LIMIT_BYTES 被改回 25 MiB、或拆出第二份字节常量；2026-12-16 用户拍板放宽到 160 MiB。
        assertEquals(160L * 1024L * 1024L, PackageBudget.LIMIT_BYTES)
        assertEquals(167_772_160L, PackageBudget.LIMIT_BYTES)
    }

    @Test
    fun `负字节钳零且空清单放行`() {
        // 红点：负字节穿底把合计算负，或空清单误判超限。
        val broken = PackageBudget.evaluate(
            listOf(AssetEntry("x", AssetCategory.OTHER, bytes = -500L)),
        )
        assertEquals(0L, broken.builtInBytes)
        assertFalse(broken.overLimit)

        val empty = PackageBudget.evaluate(emptyList())
        assertEquals(0L, empty.builtInBytes)
        assertEquals(0L, empty.exemptBytes)
        assertFalse(empty.overLimit)
    }

    @Test
    fun `同输入两次拆解合计与顺序一致`() {
        // 红点：排序缺兜底键或就地改入参，调换输入顺序后明细顺序 / 合计错位。
        val input = listOf(
            entry("assets/a.bin", 9),
            entry("lib/x.so", 7, category = AssetCategory.NATIVE_LIB),
            entry("assets/b.bin", 12, onDemand = true),
            entry("res/icon.webp", 4, category = AssetCategory.RES),
        )
        val first = PackageBudget.evaluate(input)
        val second = PackageBudget.evaluate(input.reversed())

        assertEquals(first.builtInBytes, second.builtInBytes)
        assertEquals(first.exemptBytes, second.exemptBytes)
        assertEquals(first.builtInEntries.map { it.path }, second.builtInEntries.map { it.path })
        assertEquals(first.exemptEntries.map { it.path }, second.exemptEntries.map { it.path })
    }
}
