package io.legado.app.core.data.health.wire

import io.legado.app.core.data.DataDomain

/**
 * 逐件结果按域聚合：出各域五档计数与「最差域」判定。
 *
 * 为什么独立件：探针只留原始逐件结论，汇总口径（桶归类、最差域排序序）收口一处，
 * 体检页与建议件 [HealthAction] 共用同一组数，避免两侧各算一套出现漂移。
 */

/**
 * 单域计数快照。
 *
 * @param healthy 清单登记且字节相符。
 * @param unlisted 在场但清单未登记。
 * @param drifted 清单在登但字节数不符。
 * @param missing 文件不在场。
 * @param error 探针自身异常，尚未定性降级档。
 */
data class DomainCount(
    val domain: DataDomain,
    val healthy: Int,
    val unlisted: Int,
    val drifted: Int,
    val missing: Int,
    val error: Int,
) {
    /** 本域已核件数；partial 收口时不含未扫条目。 */
    val checked: Int get() = healthy + unlisted + drifted + missing + error
}

/**
 * 聚合与最差域判定内核（纯函数，不改入参）。
 */
object HealthDigest {

    /**
     * 逐件结果按域归桶；域顺序按结果中首次出现次序，空结果出空表。
     */
    fun perDomain(results: List<ProbeResult>): List<DomainCount> {
        val order = LinkedHashMap<DataDomain, MutableList<ProbeResult>>()
        for (result in results) {
            order.getOrPut(result.domain) { mutableListOf() }.add(result)
        }
        return order.map { (domain, list) ->
            DomainCount(
                domain = domain,
                healthy = list.count { it.status == ProbeStatus.Healthy },
                unlisted = list.count { it.status == ProbeStatus.Unlisted },
                drifted = list.count { it.status == ProbeStatus.Drifted },
                missing = list.count { it.status == ProbeStatus.Missing },
                error = list.count { it.status is ProbeStatus.Error },
            )
        }
    }

    /**
     * 取最差域；空表返回 null。
     *
     * 比较序：缺件数优先，其次漂移数，再其次探针异常数，再其次未登记数。
     * 为什么缺件排在漂移前：缺件是无句柄、整表不可用，业务面直接落空态；漂移只是在场可读、
     * 字节口径不符，降级仍可消费。修复成本与用户影响面缺件都更重，故最差域先按缺件数挑，
     * 缺件持平才看漂移；探针异常尚未定性，排在两类实降级之后；未登记只是口径留痕，最轻。
     * 计数全持平时按域 wire 文案升序兜底，保证两轮判定结果一致。
     */
    fun worstDomain(counts: List<DomainCount>): DomainCount? {
        if (counts.isEmpty()) return null
        return counts.maxWith(
            compareByDescending<DomainCount> { it.missing }
                .thenByDescending { it.drifted }
                .thenByDescending { it.error }
                .thenByDescending { it.unlisted }
                .thenBy { it.domain.wire },
        )
    }
}
