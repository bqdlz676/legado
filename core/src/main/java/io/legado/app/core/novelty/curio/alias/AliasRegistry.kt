package io.legado.app.core.novelty.curio.alias

import io.legado.app.core.novelty.curio.name.NameDecision
import io.legado.app.core.novelty.curio.name.NameNormalizer

/**
 * 别称登记流水：逐条接收原始别称，规范化后入簇，出归并决策。
 *
 * 为什么是类而非全局单例：登记流水需要按调用方隔离的可变状态；本件内部状态不外露，
 * 快照与查询只读派生。名称清洗委托 [NameNormalizer]，聚类 / 选主名委托 [AliasGrouper]，
 * 本件只管入库编排、容量闸与重复别称去重。纯 JVM：不读时钟，时刻由 `nowMs` 入参；
 * 不碰 IO、不持线程、不写全局。
 */
class AliasRegistry(
    /** 可登记别称条数上限；超限整版拒收，防大库内存失控。 */
    private val maxEntries: Int = MAX_ENTRIES,
) {

    /** 主键 → 簇；保持首入次序，快照顺序可预期。 */
    private val clusters = LinkedHashMap<String, Cluster>()

    /** 已登记条目次序计数器；只对通过规范化的条目递增。 */
    private var order: Int = 0

    /**
     * 登记一条别称。
     *
     * 闸序：容量上限 → 规范化 → 同族并入 / 重复去重 / 首入独存。任一闸命中即返封闭决策，
     * 不抛异常、不留空白态。
     *
     * @param raw 原始别称串。
     * @param nowMs 登记时刻毫秒戳；调用方传入，本件不读系统钟。
     */
    fun add(raw: String, nowMs: Long): AliasDecision {
        if (order >= maxEntries) {
            return AliasDecision.Rejected(raw, "别称登记数 $order 达上限 $maxEntries，拒收新条目")
        }

        val normalized = NameNormalizer.normalize(raw)
        val accepted = (normalized as? NameDecision.Accepted)
            ?: return AliasDecision.Rejected(raw, rejectReason(normalized))

        val entry = AliasEntry(
            alias = raw,
            canonicalKey = accepted.record.canonical,
            sourceOrder = order,
            notedAt = nowMs,
        )
        order++

        val existing = clusters[entry.canonicalKey]
        if (existing != null) {
            // 重复别称：规范化后与簇内成员同字形，成员不重复追加，原样返既有簇。
            if (existing.members.any { it.alias == entry.alias }) {
                return AliasDecision.Merged(existing)
            }
            val merged = AliasGrouper.mergeInto(existing, entry)
            clusters[entry.canonicalKey] = merged
            return AliasDecision.Merged(merged)
        }

        val singleton = Cluster(primary = entry.alias, members = listOf(entry))
        clusters[entry.canonicalKey] = singleton
        return AliasDecision.KeptAlone(
            entry = entry,
            trace = listOf("首入主键 ${entry.canonicalKey}，暂无同物异名可归并，保原样"),
        )
    }

    /**
     * 按原始别称反查所属簇；规范化不通过或库内无此键返 `null`。
     *
     * 纯查询：不改库内任何状态。
     */
    fun findByRaw(raw: String): Cluster? {
        val normalized = NameNormalizer.normalize(raw)
        val key = (normalized as? NameDecision.Accepted)?.record?.canonical ?: return null
        return clusters[key]
    }

    /** 快照全部簇；只读派生表，不改库内次序。 */
    fun snapshot(): List<Cluster> = clusters.values.toList()

    /** 已通过规范化的登记条目数。 */
    fun size(): Int = order

    /** 把名称包拒收分支翻成原因串；决策类型穷尽，新增分支时编译器可兜底提示。 */
    private fun rejectReason(decision: NameDecision): String = when (decision) {
        is NameDecision.Empty -> "空名：${decision.reason}"
        is NameDecision.TooShort -> "过短：${decision.reason}"
        is NameDecision.TooLong -> "过长：${decision.reason}"
        is NameDecision.IllegalSymbol -> "非法符号：${decision.reason}"
        is NameDecision.Accepted -> "内部错误：通过件不应走到拒收分支"
    }

    companion object {
        /** 登记条数默认上限；与名称包长度上限同理，集中常量便于调参。 */
        const val MAX_ENTRIES: Int = 5000
    }
}
