package io.legado.app.core.sourcescore.rank

/**
 * 书源筛选与稳定排序器（纯 JVM 纯函数）。
 *
 * 〔职责边界〕本件只做达标筛选与排序；分项归一归 metric 子包，加权合成归 weigh 子包。
 * 三包同概念件按 FQN 隔离，本件不引用 metric / weigh 符号。
 *
 * 〔剔除口径，按判定先后〕
 * 1. 源名 trim 后为空 → [RankReason.EMPTY_NAME]；
 * 2. 总分非有限（NaN / 无穷）→ [RankReason.INVALID_SCORE]；
 * 3. 总分 < threshold → [RankReason.BELOW_THRESHOLD]（等于阈值达标，边界含在入选侧）。
 *
 * 〔排序口径〕入选按总分降序；同分按源名字典序升序；源名仍相同则保留入参先后
 * （Kotlin 集合排序稳定）。确定性：同入参两次调用结果逐字段一致，不依赖入参顺序以外的随机因素。
 *
 * 〔纯函数承诺〕不修改入参 [entries]；不读时钟 / 日志 / 随机。
 */
object SourceRanker {

    /**
     * 筛选并排名。
     *
     * @param entries 待排名条目；本函数只读不写
     * @param threshold 达标阈值；非有限值按 0.0 处理（脏阈值不放行任何剔除）
     * @return 入选榜单与剔除留痕
     */
    fun rank(entries: List<SourceEntry>, threshold: Double): RankReport {
        val limit = if (threshold.isFinite()) threshold else 0.0
        val accepted = mutableListOf<SourceEntry>()
        val dropped = mutableListOf<DroppedEntry>()

        for (entry in entries) {
            val name = entry.sourceName.trim()
            when {
                name.isEmpty() -> dropped += DroppedEntry(entry.sourceName, entry.total, RankReason.EMPTY_NAME)
                !entry.total.isFinite() -> dropped += DroppedEntry(name, entry.total, RankReason.INVALID_SCORE)
                entry.total < limit -> dropped += DroppedEntry(name, entry.total, RankReason.BELOW_THRESHOLD)
                else -> accepted += entry.copy(sourceName = name)
            }
        }

        // 主档总分降序；并列按源名升序兜底；同名并列保留入参先后（稳定排序）。
        accepted.sortWith(
            compareByDescending<SourceEntry> { it.total }.thenBy { it.sourceName },
        )
        return RankReport(accepted = accepted, dropped = dropped, threshold = limit)
    }
}
