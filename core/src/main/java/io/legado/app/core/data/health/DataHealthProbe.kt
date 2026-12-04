package io.legado.app.core.data.health

import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.ManifestEntry
import io.legado.app.core.data.source.ManifestIndex
import io.legado.app.core.data.source.ResolveStatus
import io.legado.app.core.data.source.ResolvedAsset
import java.time.Instant
import java.util.LinkedHashMap
import java.util.LinkedHashSet

/**
 * 数据体检探针：逐域走 resolver 核对清单与在场状态，流式统计并汇总降级原因。
 *
 * 流式口径：只取字节数与清单登记行数，绝不把 400 万行业务表读进内存；解析句柄不展开正文。
 * 超时护栏：单域预算 [DEFAULT_DOMAIN_BUDGET_MILLIS]，到点收口该域并标 timeout，
 * 继续下一域，不中断整轮探测。时钟由注入 lambda 给，测试可固定值，生产不取系统随机。
 *
 * 一致性口径：Healthy 入健康桶，Unlisted / Drifted 入降级桶，Missing 入缺失桶；
 * 三类合计必须等于核对件数（见 [Summary.balanced]）。
 */
class DataHealthProbe(
    /** 解析接缝：生产接 [AssetResolver.resolve]，测试可注入慢桩 / 假结论。 */
    private val resolverCall: (DataDomain, String) -> ResolvedAsset?,
    /** 资产源：仅供清单适配器摊平条目；字节核对仍归 resolver，不在本件重复读源。 */
    private val source: AssetSource,
    /** 单域探测预算（毫秒）；到点收口该域剩余条目，避免慢源拖住整轮。 */
    private val domainBudgetMillis: Long = DEFAULT_DOMAIN_BUDGET_MILLIS,
    /** 单调时钟（毫秒）：超时判定用；注入可测，生产默认系统单调纳秒换算。 */
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {

    /**
     * 生产装配口径：包一层 resolver 作为解析接缝；测试可直接走主构造注桩。
     */
    constructor(
        resolver: AssetResolver,
        source: AssetSource,
        domainBudgetMillis: Long = DEFAULT_DOMAIN_BUDGET_MILLIS,
        clock: () -> Long = { System.nanoTime() / 1_000_000L },
    ) : this(
        resolverCall = { domain, name -> resolver.resolve(domain, name) },
        source = source,
        domainBudgetMillis = domainBudgetMillis,
        clock = clock,
    )

    /**
     * 逐域探测全库资产健康度。
     *
     * 分支次序：空域表直接出空汇总 → 逐域列候选 → 预算超时检查 → 逐件 resolve 分级 →
     * 归并问题清单。同一份清单连跑两次，除 [DataHealthReport.generatedAtUtc] 外结论逐位一致。
     */
    fun probe(domains: List<DataDomain>): DataHealthReport {
        val manifestByDomain = ManifestIndex.entriesByDomain(source)
        val domainOut = mutableListOf<DomainHealth>()
        val rawIssues = mutableListOf<Issue>()
        var total = 0
        var healthy = 0
        var degraded = 0
        var missing = 0

        for (domain in domains) {
            val candidates = candidatesFor(domain, manifestByDomain)
            val startedAt = clock()
            var files = 0
            var dHealthy = 0
            var dUnlisted = 0
            var dDrifted = 0
            var dMissing = 0
            var timedOut = false

            for (path in candidates) {
                // 预算护栏：到点不再开新解析，剩余条目留待下一轮体检，本域先收口。
                if (clock() - startedAt >= domainBudgetMillis) {
                    timedOut = true
                    break
                }
                val asset = resolverCall(domain, path) ?: continue
                files++
                when (asset.status) {
                    ResolveStatus.Healthy -> dHealthy++
                    ResolveStatus.Unlisted -> dUnlisted++
                    ResolveStatus.Drifted -> dDrifted++
                    ResolveStatus.Missing -> dMissing++
                }
                if (!asset.healthy) {
                    rawIssues += Issue(
                        path = path,
                        level = levelOf(asset.status),
                        reason = asset.degradeReason ?: "降级态",
                    )
                }
            }

            val rows = manifestByDomain[domain].orEmpty().sumOf { it.rows.toLong() }
            domainOut += DomainHealth(
                domain = domain,
                files = files,
                healthy = dHealthy,
                unlisted = dUnlisted,
                drifted = dDrifted,
                missing = dMissing,
                rows = rows,
            )
            if (timedOut) {
                rawIssues += Issue(
                    path = domain.wire,
                    level = Issue.LEVEL_TIMEOUT,
                    reason = "域探测超出 ${domainBudgetMillis} 毫秒预算，剩余条目未核对",
                )
            }

            total += files
            healthy += dHealthy
            degraded += dUnlisted + dDrifted
            missing += dMissing
        }

        val summary = Summary(
            totalFiles = total,
            healthyFiles = healthy,
            degradedFiles = degraded,
            missingFiles = missing,
        )
        return DataHealthReport(
            generatedAtUtc = Instant.now().toString(),
            domains = domainOut,
            issues = aggregate(rawIssues),
            summary = summary,
        )
    }

    /**
     * 列本域候选路径：清单条目（按清单顺序）在前，契约登记的具体资产名补后；
     * 通配契约（`*` / `<era>`）不是真实路径，不能直接 resolve，跳过由清单展开承接。
     */
    private fun candidatesFor(
        domain: DataDomain,
        manifestByDomain: Map<DataDomain, List<ManifestEntry>>,
    ): List<String> {
        val paths = LinkedHashSet<String>()
        manifestByDomain[domain].orEmpty().forEach { paths += it.path }
        DataAssetRegistry.contracts
            .filter { it.domain == domain }
            .map { it.assetName }
            .filter { !it.contains('*') && !it.contains('<') }
            .forEach { paths += it }
        return paths.toList()
    }

    /** 分级 → 问题级别文案；Healthy 不入问题清单，该分支实际不可达，仅封尽 exhaustive。 */
    private fun levelOf(status: ResolveStatus): String = when (status) {
        ResolveStatus.Missing -> Issue.LEVEL_MISSING
        ResolveStatus.Drifted -> Issue.LEVEL_DRIFTED
        ResolveStatus.Unlisted -> Issue.LEVEL_UNLISTED
        ResolveStatus.Healthy -> "healthy"
    }

    /**
     * 同因合并：按级别 + 原因归组，组内路径升序去重，明细截断到 [MAX_SAMPLES_PER_ISSUE]，
     * 总数另记 [Issue.count]；清单按级别 → 首路径稳定排序，保证两轮探测顺序一致。
     */
    private fun aggregate(raw: List<Issue>): List<Issue> {
        val groups = LinkedHashMap<String, MutableList<String>>()
        val levelByKey = mutableMapOf<String, String>()
        val reasonByKey = mutableMapOf<String, String>()
        for (issue in raw) {
            val key = issue.level + "|" + issue.reason
            groups.getOrPut(key) { mutableListOf() }.add(issue.path)
            levelByKey[key] = issue.level
            reasonByKey[key] = issue.reason
        }
        return groups.entries
            .map { (key, paths) ->
                val distinct = paths.distinct().sorted()
                Issue(
                    path = distinct.firstOrNull() ?: "",
                    level = levelByKey[key] ?: Issue.LEVEL_MISSING,
                    reason = reasonByKey[key] ?: "",
                    count = distinct.size,
                    samples = distinct.take(MAX_SAMPLES_PER_ISSUE),
                )
            }
            .sortedWith(compareBy({ it.level }, { it.path }))
    }

    companion object {
        /** 单域探测预算：2 秒；实测大表只取字节数，正常毫秒级返回，预算只兜底慢源。 */
        const val DEFAULT_DOMAIN_BUDGET_MILLIS: Long = 2_000L

        /** 单条问题保留的明细路径上限；超出只在 count 记总数，回源由接线层再拉全量。 */
        const val MAX_SAMPLES_PER_ISSUE: Int = 20
    }
}
