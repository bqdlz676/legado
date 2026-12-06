package io.legado.app.core.cache.budget.evict

/**
 * 缓存淘汰决策规划器（纯函数内核，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：「占用超水位时该丢哪几条、按什么顺序丢到水位线」是由策略档 + 访问序 +
 * 命中率推出的规则判定；本件只出淘汰清单与留痕计数，不持有缓存实例、不读时钟、不真正
 * 释放对象。件内不 import `android.*`、`androidx.*`、`java.io.*`、`java.time.*`、
 * `kotlinx.coroutines.*`，不记日志、不取随机数。
 *
 * 〔淘汰口径〕
 * - 两档策略：[EvictPolicy.LRU] 按最近访问序号升序；[EvictPolicy.HIT_RATE] 按命中率
 * 升序。同刻（序号相等）或命中率相同时，一律按 key 字典序升序兜底，保证同输入两次
 * 淘汰顺序逐序一致（确定性，不依赖哈希表迭代序）。
 * - 批量淘汰到水位：占用 ≤ 目标水位字节时停止；目标水位 = 预算上限 × 水位比例。
 * - 留痕计数：被淘汰条数、腾位字节、淘汰后占用逐项回传；条目附淘汰原因。
 * - 候选全部淘汰完仍超水位：照常返回全清清单，不另造异常分支。
 */
object EvictionPlanner {

    /**
     * 决策一轮淘汰；入参列表在件内复制后排序，调用方原集合不被改写。
     *
     * 校验顺序：预算负值 → 水位比例越界 / NaN → 候选字节负值 → 空白键 → 访问序号负值
     * → 命中 / 未命中计数负值；前一条命中即返回 [EvictOutcome.Rejected]。
     */
    fun decide(
        candidates: List<EvictCandidate>,
        budgetBytes: Long,
        watermarkRatio: Double,
        policy: EvictPolicy,
    ): EvictOutcome {
        // ① 预算为负：水位目标无从比较。
        if (budgetBytes < 0L) {
            return EvictOutcome.Rejected("预算上限为负：$budgetBytes")
        }
        // ② 水位比例必须落在 [0,1]；NaN 也是非法信号，不能参与比较。
        if (watermarkRatio.isNaN() || watermarkRatio < 0.0 || watermarkRatio > 1.0) {
            return EvictOutcome.Rejected("水位比例越界：$watermarkRatio")
        }
        // ③ 候选字节为负：占用与腾位口径都无意义。
        val badBytes = candidates.firstOrNull { it.bytes < 0L }
        if (badBytes != null) {
            return EvictOutcome.Rejected("候选 ${badBytes.key} 字节为负：${badBytes.bytes}")
        }
        // ④ 空白键：字典序兜底与回源展示都失去锚点。
        val blankKey = candidates.firstOrNull { it.key.isBlank() }
        if (blankKey != null) {
            return EvictOutcome.Rejected("存在空白候选键")
        }
        // ⑤ 访问序号为负：相对次序无从定义。
        val badSeq = candidates.firstOrNull { it.lastAccessSeq < 0L }
        if (badSeq != null) {
            return EvictOutcome.Rejected("候选 ${badSeq.key} 访问序号为负：${badSeq.lastAccessSeq}")
        }
        // ⑥ 命中 / 未命中计数为负：命中率口径失真。
        val badCount = candidates.firstOrNull { it.hits < 0L || it.misses < 0L }
        if (badCount != null) {
            return EvictOutcome.Rejected("候选 ${badCount.key} 命中计数为负")
        }

        val occupied = candidates.sumOf { it.bytes }
        // 目标水位字节：预算 × 水位比例；占用未越线时不触发淘汰。
        val targetAfter = (budgetBytes * watermarkRatio).toLong()
        if (occupied <= targetAfter) {
            return EvictOutcome.Released(
                evicted = emptyList(),
                occupiedBytesAfter = occupied,
                evictedCount = 0,
                freedBytes = 0L,
            )
        }

        // 排序键按策略切换；并列兜底统一为 key 字典序升序，保证确定性。
        val ordered = when (policy) {
            EvictPolicy.LRU -> candidates.sortedWith(
                compareBy<EvictCandidate> { it.lastAccessSeq }.thenBy { it.key },
            )
            EvictPolicy.HIT_RATE -> candidates.sortedWith(
                compareBy<EvictCandidate> { it.hitRate }.thenBy { it.key },
            )
        }

        val reason = if (policy == EvictPolicy.HIT_RATE) {
            EvictOutcome.DropReason.LOW_HIT
        } else {
            EvictOutcome.DropReason.OVER_BUDGET
        }

        val evicted = mutableListOf<EvictOutcome.DroppedEntry>()
        var remaining = occupied
        for (candidate in ordered) {
            if (remaining <= targetAfter) break
            evicted += EvictOutcome.DroppedEntry(
                key = candidate.key,
                bytes = candidate.bytes,
                reason = reason,
            )
            remaining -= candidate.bytes
        }

        val freed = evicted.sumOf { it.bytes }
        return EvictOutcome.Released(
            evicted = evicted.toList(),
            occupiedBytesAfter = occupied - freed,
            evictedCount = evicted.size,
            freedBytes = freed,
        )
    }
}
