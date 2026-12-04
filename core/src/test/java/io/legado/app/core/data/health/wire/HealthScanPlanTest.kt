package io.legado.app.core.data.health.wire

import io.legado.app.core.data.budget.DeviceBudget
import io.legado.app.core.data.source.ManifestCatalog
import io.legado.app.core.data.source.ManifestIndex
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.data.source.AssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HealthScanPlan] 范围编排单测（纯 JVM，org.junit，不引 Android / ui 类型）。
 *
 * 覆盖点①：分层抽样每域保底件数且强制含该域最大件；另覆盖启动语境只出首启域、
 * 预算快照不可信退回抽样。
 */
class HealthScanPlanTest {

    /** 样例清单：MEASURE 三件、CURRENCY 两件，字节口径供挑最大件。 */
    private val sampleManifest = """
        {
          "entries": [
            {"path": "entity/measure_small.tsv", "domain": "MEASURE", "rows": 1, "bytes": 10, "sha256": null, "generator": null, "snapshot": null},
            {"path": "entity/measure_mid.tsv", "domain": "MEASURE", "rows": 1, "bytes": 40, "sha256": null, "generator": null, "snapshot": null},
            {"path": "entity/measure_big.tsv", "domain": "MEASURE", "rows": 1, "bytes": 100, "sha256": null, "generator": null, "snapshot": null},
            {"path": "entity/currency_a.tsv", "domain": "CURRENCY", "rows": 1, "bytes": 20, "sha256": null, "generator": null, "snapshot": null},
            {"path": "entity/currency_b.tsv", "domain": "CURRENCY", "rows": 1, "bytes": 200, "sha256": null, "generator": null, "snapshot": null}
          ]
        }
    """.trimIndent()

    private fun source(): AssetSource = MapAssetSource { path ->
        if (path == ManifestCatalog.MANIFEST_PATH) sampleManifest.toByteArray(Charsets.UTF_8) else null
    }

    /** 低余量预算：sane=true 但可用字节为 0，后台语境退回抽样。 */
    private fun leanBudget(): DeviceBudget =
        DeviceBudget(totalMemBytes = 1024L * 1024L * 1024L, heapLimitBytes = 512L * 1024L * 1024L, reservedBytes = 512L * 1024L * 1024L)

    @Test
    fun `抽样 每域保底两件且强制含最大件`() {
        val source = source()
        val catalog = ManifestCatalog.load(source)
        val entries = ManifestIndex.entriesByDomain(source)

        val plan = HealthScanPlan.decide(
            catalog = catalog,
            device = leanBudget(),
            entries = entries,
            context = ScanContext.BACKGROUND,
            minPerDomain = 2,
        )

        assertEquals("低余量后台应落抽样档", ScanMode.SAMPLE, plan.mode)
        assertEquals("两域各抽样 2 件共 4 件", 4, plan.totalSelected)

        val measure = plan.selected.getValue(io.legado.app.core.data.DataDomain.MEASURE)
        val currency = plan.selected.getValue(io.legado.app.core.data.DataDomain.CURRENCY)
        assertTrue("MEASURE 抽样必须含最大件 measure_big", measure.any { it.path == "entity/measure_big.tsv" })
        assertTrue("CURRENCY 抽样必须含最大件 currency_b", currency.any { it.path == "entity/currency_b.tsv" })
        assertEquals("MEASURE 抽样保底 2 件", 2, measure.size)
        assertEquals("CURRENCY 抽样保底 2 件", 2, currency.size)
    }

    @Test
    fun `启动语境 只出首启主路径域`() {
        val source = source()
        val catalog = ManifestCatalog.load(source)
        val entries = ManifestIndex.entriesByDomain(source)

        val plan = HealthScanPlan.decide(
            catalog = catalog,
            device = leanBudget(),
            entries = entries,
            context = ScanContext.BOOT,
        )

        assertEquals("启动首轮应落首启域档", ScanMode.BOOT_ONLY, plan.mode)
        assertTrue("首启域方案不应含度量 / 货币派生域", plan.domains.none {
            it == io.legado.app.core.data.DataDomain.MEASURE || it == io.legado.app.core.data.DataDomain.CURRENCY
        })
    }

    @Test
    fun `预算快照不可信 退回分层抽样不铺全量`() {
        val source = source()
        val catalog = ManifestCatalog.load(source)
        val entries = ManifestIndex.entriesByDomain(source)
        // 堆上限超过总内存：sane=false，全量口径不可信。
        val badBudget = DeviceBudget(totalMemBytes = 1024L, heapLimitBytes = 4096L, reservedBytes = 0L)

        val plan = HealthScanPlan.decide(catalog, badBudget, entries, ScanContext.BACKGROUND)

        assertEquals("预算不可信应落抽样档", ScanMode.SAMPLE, plan.mode)
        assertTrue("方案须带不可信原因留痕", plan.reason.contains("不可信"))
    }
}
