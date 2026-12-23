package io.legado.app.core.data.health.wire

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.ManifestCatalog
import io.legado.app.core.data.source.ManifestEntry
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.data.source.ResolveStatus
import io.legado.app.core.data.source.ResolvedAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HealthScanner] 逐件扫描单测（纯 JVM，org.junit）。
 *
 * 覆盖点②：单件探针异常只落该件 Error，其余件继续核对；③：取消令牌置位返 partial 并收口；
 * ⑦：耗时预算到点停止并返已扫部分；⑧：同输入两轮扫描报告逐位一致。
 */
class HealthScannerTest {

    private fun entry(path: String, bytes: Long) =
        ManifestEntry(path = path, domain = "MEASURE", rows = 1, bytes = bytes, sha256 = null, generator = null, snapshot = null)

    private fun testPlan() = ScanPlan(
        mode = ScanMode.FULL,
        domains = listOf(DataDomain.MEASURE, DataDomain.CURRENCY),
        selected = mapOf(
            DataDomain.MEASURE to listOf(entry("m1.tsv", 10), entry("m2.tsv", 40), entry("m3.tsv", 100)),
            DataDomain.CURRENCY to listOf(entry("c1.tsv", 20), entry("c2.tsv", 200)),
        ),
        reason = "测试方案",
    )

    /** 空资产源；桩 resolverCall 不读源，resolver 仅为满足 scan 接缝签名装配。 */
    private fun emptyResolver(): AssetResolver =
        AssetResolver(MapAssetSource { null }, ManifestCatalog.empty())

    private fun healthyStub(domain: DataDomain, name: String): ResolvedAsset = ResolvedAsset(
        path = name,
        domain = domain,
        status = ResolveStatus.Healthy,
        handle = null,
        manifest = null,
        contract = null,
        degradeReason = null,
    )

    @Test
    fun `单件异常 只该件 Error 其余继续核对`() {
        val calls = mutableListOf<String>()
        val stub: (DataDomain, String) -> ResolvedAsset? = { domain, name ->
            calls += name
            if (name == "m3.tsv") throw IllegalStateException("桩：解析爆炸")
            healthyStub(domain, name)
        }
        val scanner = HealthScanner(resolverCall = stub)

        val report = scanner.scan(testPlan(), MapAssetSource { null }, emptyResolver())

        assertFalse("单件异常不应整轮失败", report.partial)
        assertEquals("五件都应被走到", 5, report.results.size)
        val bad = report.results.first { it.path == "m3.tsv" }
        assertTrue("爆炸件应落 Error 档", bad.status is ProbeStatus.Error)
        assertEquals("Error 原因须回源异常类名", "IllegalStateException", bad.status.let {
            (it as ProbeStatus.Error).reason
        })
        assertEquals("其余四件应入健康桶", 4, report.results.count { it.status == ProbeStatus.Healthy })
    }

    @Test
    fun `取消令牌置位 立刻收口并标 partial`() {
        val cancel = ScanCancel()
        cancel.request()
        val scanner = HealthScanner(resolverCall = ::healthyStub, cancel = cancel)

        val report = scanner.scan(testPlan(), MapAssetSource { null }, emptyResolver())

        assertTrue("令牌置位应标 partial", report.partial)
        assertEquals("收口原因应为 cancel", HealthScanner.REASON_CANCEL, report.stoppedReason)
        assertTrue("未开跑即取消，结果应为空", report.results.isEmpty())
        assertEquals("入选总数仍回源方案", 5, report.selectedTotal)
    }

    @Test
    fun `超预算停止 已扫部分保留且标 partial`() {
        // 时钟序列：起始 0；第一件前差值 0 放行；第二件前差值 10000，越过 100ms 预算收口。
        val ticks = listOf(0L, 0L, 10_000L).iterator()
        val scanner = HealthScanner(
            resolverCall = ::healthyStub,
            budget = HealthScanBudget(100L),
            clock = { ticks.next() },
        )

        val report = scanner.scan(testPlan(), MapAssetSource { null }, emptyResolver())

        assertTrue("到点应标 partial", report.partial)
        assertEquals("收口原因应为 budget", HealthScanner.REASON_BUDGET, report.stoppedReason)
        assertEquals("第一件已扫保留", 1, report.results.size)
        assertEquals("入选总数仍回源方案", 5, report.selectedTotal)
    }

    @Test
    fun `幂等 同输入两轮扫描报告逐位一致`() {
        val scanner = HealthScanner(resolverCall = ::healthyStub)
        val source = MapAssetSource { null }
        val resolver = emptyResolver()

        val first = scanner.scan(testPlan(), source, resolver)
        val second = scanner.scan(testPlan(), source, resolver)

        assertEquals("两轮结果逐件一致", first.results, second.results)
        assertEquals("两轮入选总数一致", first.selectedTotal, second.selectedTotal)
        assertEquals("两轮 partial 一致", first.partial, second.partial)
        assertEquals("两轮收口原因一致", first.stoppedReason, second.stoppedReason)
    }
}
