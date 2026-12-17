package io.legado.app.core.data.health

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.data.source.ManifestCatalog
import io.legado.app.core.data.source.ResolveStatus
import io.legado.app.core.data.source.ResolvedAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DataHealthProbe] 体检探针单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：空域列表、单域全 healthy、单域字节漂移、单域超时护栏、环形日志与报告互不污染、
 * 一致性硬线（三类合计等于总数）、同因明细全量不截断、同清单两轮探测幂等。
 * 每条用例标注「改坏哪条口径会让它红」。
 */
class DataHealthProbeTest {

    /** 样例清单：measure 归 MEASURE 域、currency 归 CURRENCY 域，字节口径对齐夹具文件。 */
    private val sampleManifest = """
        {
          "entries": [
            {"path": "entity/measure.tsv", "domain": "MEASURE", "rows": 3, "bytes": 33,
             "sha256": "a", "generator": "g", "snapshot": null},
            {"path": "entity/currency.tsv", "domain": "CURRENCY", "rows": 4, "bytes": 33,
             "sha256": "b", "generator": "g", "snapshot": null}
          ]
        }
    """.trimIndent()

    /** 装配内存资产源：清单本体 + 路径 → 字节映射；缺件返 null，不抛穿透。 */
    private fun sourceWith(files: Map<String, ByteArray>): AssetSource = MapAssetSource { path ->
        when (path) {
            ManifestCatalog.MANIFEST_PATH -> sampleManifest.toByteArray(Charsets.UTF_8)
            else -> files[path]
        }
    }

    /** 接 resolver 的探针：resolver 持独立清单目录与降级缓冲，探针只走解析接缝。 */
    private fun probeWith(source: AssetSource): DataHealthProbe {
        val resolver = AssetResolver(source, ManifestCatalog.load(source))
        return DataHealthProbe(resolver, source)
    }

    @Test
    fun `空域列表 报告全零且对账平衡`() {
        val probe = probeWith(sourceWith(emptyMap()))
        val report = probe.probe(emptyList())

        assertEquals("空域表不应出域结论", 0, report.domains.size)
        assertEquals("总件数应为 0", 0, report.summary.totalFiles)
        assertTrue("空域汇总应平衡", report.summary.balanced)
        assertTrue("空域问题清单应为空", report.issues.isEmpty())
    }

    @Test
    fun `单域全healthy 计数入健康桶问题清单为空`() {
        val source = sourceWith(mapOf("entity/measure.tsv" to ByteArray(33)))
        val report = probeWith(source).probe(listOf(DataDomain.MEASURE))

        val domain = report.domains.single()
        assertEquals("核对件数应为 1", 1, domain.files)
        assertEquals("healthy 应为 1", 1, domain.healthy)
        assertEquals("unlisted 应为 0", 0, domain.unlisted)
        assertEquals("drifted 应为 0", 0, domain.drifted)
        assertEquals("missing 应为 0", 0, domain.missing)
        assertEquals("清单行数应回源", 3L, domain.rows)
        assertTrue("全健康不应出问题清单", report.issues.isEmpty())
        assertTrue("汇总应平衡", report.summary.balanced)
    }

    @Test
    fun `单域字节漂移 入降级桶并记drifted问题`() {
        // 清单口径 33 字节，实测 40 字节 → Drifted；仍在场可读，问题级别落 drifted。
        val source = sourceWith(mapOf("entity/measure.tsv" to ByteArray(40)))
        val report = probeWith(source).probe(listOf(DataDomain.MEASURE))

        val domain = report.domains.single()
        assertEquals("drifted 应为 1", 1, domain.drifted)
        assertEquals("healthy 应为 0", 0, domain.healthy)
        assertFalse("漂移件不应标 healthy", report.summary.healthyFiles == 1)
        val issue = report.issues.single()
        assertEquals("问题级别应为 drifted", Issue.LEVEL_DRIFTED, issue.level)
        assertEquals("问题路径应回源清单条目", "entity/measure.tsv", issue.path)
        assertEquals("同因计数应为 1", 1, issue.count)
        assertTrue("汇总应平衡", report.summary.balanced)
    }

    @Test
    fun `单域超时 标timeout并收口该域不中断整轮`() {
        // 桩 resolver：模拟慢源调用；时钟注入使首检即越过 0 毫秒预算，护栏收口该域。
        val calls = mutableListOf<String>()
        val stub: (DataDomain, String) -> ResolvedAsset? = { _, name ->
            calls += name
            ResolvedAsset(
                path = name,
                domain = DataDomain.CALENDAR,
                status = ResolveStatus.Missing,
                handle = null,
                manifest = null,
                contract = null,
                degradeReason = "桩：缺件",
            )
        }
        val ticks = listOf(0L, 1_000L).iterator()
        val probe = DataHealthProbe(
            resolverCall = stub,
            source = MapAssetSource { null },
            domainBudgetMillis = 0L,
            clock = { ticks.next() },
        )
        val report = probe.probe(listOf(DataDomain.CALENDAR))

        assertTrue("应出 timeout 问题", report.issues.any { it.level == Issue.LEVEL_TIMEOUT })
        assertEquals("超时域不应核对到条目", 0, report.domains.single().files)
        assertTrue("超时不中断整轮：报告仍成文", report.summary.balanced)
    }

    @Test
    fun `环形日志与体检报告互不污染`() {
        // measure 漂移 + currency 缺件：resolver 各记一条降级；探针报告另立口径，不清缓冲。
        val source = sourceWith(mapOf("entity/measure.tsv" to ByteArray(40)))
        val resolver = AssetResolver(source, ManifestCatalog.load(source))
        val probe = DataHealthProbe(resolver, source)

        val first = probe.probe(listOf(DataDomain.MEASURE, DataDomain.CURRENCY))
        val logAfterFirst = resolver.degradationSnapshot()
        assertEquals("首轮 resolver 应记 2 条降级", 2, logAfterFirst.size)
        assertEquals("首轮问题清单应为 2 条", 2, first.issues.size)

        // 第二轮探测：探针不清理环形缓冲，resolver 记录按其自身口径再累加。
        val second = probe.probe(listOf(DataDomain.MEASURE, DataDomain.CURRENCY))
        val logAfterSecond = resolver.degradationSnapshot()
        assertEquals("二轮后缓冲应累加为 4 条", 4, logAfterSecond.size)
        assertEquals("二轮问题清单口径仍为 2 条", 2, second.issues.size)
        // 问题原因回源 resolver degradeReason：报告条目原因应能在 resolver 降级记录中溯源。
        val issueReasons = second.issues.map { it.reason }.toSet()
        val logReasons = logAfterSecond.map { it.reason }.toSet()
        assertTrue("报告问题原因应回源 resolver 降级记录", issueReasons.all { it in logReasons })
    }

    @Test
    fun `一致性硬线 正常加降级加缺失等于总件数`() {
        // 一域 healthy、一域 missing：覆盖健康桶与缺失桶，降级桶由漂移用例覆盖。
        val source = sourceWith(mapOf("entity/measure.tsv" to ByteArray(33)))
        val report = probeWith(source).probe(listOf(DataDomain.MEASURE, DataDomain.CURRENCY))

        val s = report.summary
        assertEquals(2, s.totalFiles)
        assertEquals(1, s.healthyFiles)
        assertEquals(0, s.degradedFiles)
        assertEquals(1, s.missingFiles)
        assertTrue("三类合计必须等于总数", s.balanced)
    }


    @Test
    fun `同因缺件明细保留全量 不再按二十条截断`() {
        // 25 条同因缺件：聚合后明细必须全量保留，count 与 samples 长度一致；
        // 改回 take(20) 截断时本用例红（第二十一条丢失 / 长度缩到二十）。
        val entries = (1..25).joinToString(",") { i ->
            "{\"path\": \"dict/word_$i.tsv\", \"domain\": \"DICT\", \"rows\": 1, \"bytes\": 10," +
            "               \"sha256\": \"x\", \"generator\": \"g\", \"snapshot\": null}"
        }
        val manifest = "{\"entries\": [$entries]}"
        val source = MapAssetSource { path ->
            if (path == ManifestCatalog.MANIFEST_PATH) manifest.toByteArray(Charsets.UTF_8) else null
        }
        val stub: (DataDomain, String) -> ResolvedAsset? = { _, name ->
            ResolvedAsset(
                path = name,
                domain = DataDomain.DICT,
                status = ResolveStatus.Missing,
                handle = null,
                manifest = null,
                contract = null,
                degradeReason = "清单登记但不在场",
            )
        }
        val probe = DataHealthProbe(resolverCall = stub, source = source)
        val report = probe.probe(listOf(DataDomain.DICT))

        val issue = report.issues.single { it.level == Issue.LEVEL_MISSING }
        assertTrue("同因缺件至少二十五个成员", issue.count >= 25)
        assertEquals("明细长度应与同因计数一致", issue.count, issue.samples.size)
        assertTrue("明细超过二十条仍全量保留", issue.samples.size > 20)
        assertTrue("第二十一条明细应在保留清单内", "dict/word_21.tsv" in issue.samples)
        assertEquals("明细升序去重", issue.samples, issue.samples.distinct().sorted())
    }

    @Test
    fun `幂等 同清单两轮探测除生成时刻外逐位一致`() {
        val source = sourceWith(mapOf("entity/measure.tsv" to ByteArray(33)))
        val probe = probeWith(source)

        val first = probe.probe(listOf(DataDomain.MEASURE, DataDomain.CURRENCY))
        val second = probe.probe(listOf(DataDomain.MEASURE, DataDomain.CURRENCY))

        assertEquals("域结论两轮应一致", first.domains, second.domains)
        assertEquals("问题清单两轮应一致", first.issues, second.issues)
        assertEquals("汇总两轮应一致", first.summary, second.summary)
        // 生成时刻是唯一允许不同的字段；本断言不比较该字段。
        assertTrue("两份报告均应平衡", first.summary.balanced && second.summary.balanced)
    }
}
