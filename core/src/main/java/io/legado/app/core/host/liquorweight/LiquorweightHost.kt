package io.legado.app.core.host.liquorweight

import io.legado.app.core.text.order.LabelOrder

/**
 * 双权重排序主机：校验逐条茶品 → 按方案加权 → 排序取 TopK，保留两维贡献分解与档位。
 *
 * 判定口径：
 * 1. 逐条校验，非法条目进 rejected 清单，不拖垮整批；整批全拒或空输入落 EMPTY_LIST。
 * 2. 总分 = 汤色权重×汤色分 + 耐泡权重×耐泡分；分解量与总分同源，避免展示口径对不上。
 * 3. 排序先按总分降序；平局按名称升序，再按耐泡分降序——平局规则写死，保证同分项排序稳定可复算。
 * 4. 纯函数推演，不读时钟、不做 IO。
 */
class LiquorweightHost {

    /** 最近一次排序结论；外部只读，重算整体替换。 */
    var state: WeightResult = WeightResult.initial()
        private set

    /**
     * 入口：对一批茶品按指定方案排序。
     * @param k 取前 K 条；k ≤ 0 时 topK 为空，全量 ranked 仍返回；k 大于入榜数时取全部。
     */
    fun rank(entries: List<TeaEntry>, scheme: WeightScheme, k: Int): WeightResult {
        val accepted = mutableListOf<TeaEntry>()
        val rejected = mutableListOf<RejectedEntry>()

        for (entry in entries) {
            val reason = validate(entry)
            if (reason == WeightReason.OK) {
                accepted.add(entry)
            } else {
                rejected.add(RejectedEntry(entry.id, entry.name, reason))
            }
        }

        val weighted = accepted.map { entry ->
            val colorPart = scheme.weightColor * entry.colorScore
            val brewPart = scheme.weightBrew * entry.brewScore
            val score = colorPart + brewPart
            val colorShare = if (score > 0.0) colorPart / score else 0.0
            val brewShare = if (score > 0.0) brewPart / score else 0.0
            WeightedEntry(
                rank = 0,
                entry = entry,
                score = score,
                colorPart = colorPart,
                brewPart = brewPart,
                colorShare = colorShare,
                brewShare = brewShare,
                band = bandOf(score),
            )
        }.sortedWith(compareByDescending<WeightedEntry> { it.score }
            .thenBy(Comparator<WeightedEntry> { a, b -> LabelOrder.compare(a.entry.name, b.entry.name) })
            .thenByDescending { it.entry.brewScore })
            .mapIndexed { index, w -> w.copy(rank = index + 1) }

        val safeK = if (k < 0) 0 else k
        val topK = weighted.take(safeK)
        val reason = when {
            weighted.isEmpty() -> WeightReason.EMPTY_LIST
            else -> WeightReason.OK
        }

        val result = WeightResult(
            scheme = scheme,
            ranked = weighted,
            rejected = rejected,
            topK = topK,
            reason = reason,
            valid = weighted.isNotEmpty(),
        )
        state = result
        return result
    }

    /**
     * 逐条校验：NaN 优先（NaN 与界比较恒 false，先比界会漏判），再查 0–100 区间。
     * 两维任一非法即整条拒绝，拒绝码取最先命中的维度类别。
     */
    private fun validate(entry: TeaEntry): WeightReason {
        if (entry.colorScore.isNaN() || entry.brewScore.isNaN()) return WeightReason.SCORE_NAN
        if (entry.colorScore < ScoreBounds.SCORE_MIN || entry.colorScore > ScoreBounds.SCORE_MAX) {
            return WeightReason.SCORE_INVALID
        }
        if (entry.brewScore < ScoreBounds.SCORE_MIN || entry.brewScore > ScoreBounds.SCORE_MAX) {
            return WeightReason.SCORE_INVALID
        }
        return WeightReason.OK
    }

    /** 总分档位：按 0–100 分段，分界值写在 ScoreBounds 便于统一调整。 */
    fun bandOf(score: Double): ScoreBand = when {
        score >= ScoreBounds.BAND_EXCELLENT -> ScoreBand.EXCELLENT
        score >= ScoreBounds.BAND_GOOD -> ScoreBand.GOOD
        score >= ScoreBounds.BAND_FAIR -> ScoreBand.FAIR
        else -> ScoreBand.WEAK
    }

    /** 头名与次名分差；不足两条时返回 0.0，不返 null、不抛下标异常。 */
    fun topGap(result: WeightResult): Double {
        if (result.ranked.size < 2) return 0.0
        return result.ranked[0].score - result.ranked[1].score
    }

    /** 头名条目；无入榜返回 null，由调用方判空分支处理空批。 */
    fun winner(result: WeightResult): WeightedEntry? = result.ranked.firstOrNull()

    /** 占优维度：汤色占比大于耐泡占比归汤色主导，反之耐泡主导，持平记均衡。 */
    fun leadingDimension(entry: WeightedEntry): String = when {
        entry.colorShare > entry.brewShare -> "汤色"
        entry.brewShare > entry.colorShare -> "耐泡"
        else -> "均衡"
    }

    /** 方案说明人读串：前端切换权重时展示当前口径，避免用户误以为两套方案同权重。 */
    fun schemeLabel(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "均衡（汤色五成/耐泡五成）"
        WeightScheme.COLOR_FIRST -> "汤色优先（汤色七成/耐泡三成）"
    }

    /** 被拒条目数：与 rejected.size 同源，单独暴露便于统计层直取。 */
    fun rejectedCount(result: WeightResult): Int = result.rejected.size

    /** 条目人读点评：两维原始分与主导维度一次拼成串，供列表副文案展示。 */
    fun scoreComment(entry: WeightedEntry): String =
        "汤色${entry.entry.colorScore.toInt()} 耐泡${entry.entry.brewScore.toInt()}，主导${leadingDimension(entry)}"

    /** 筛出达到指定档位及以上的条目；档位顺序优>良>中>弱，按序号比较。 */
    fun entriesAtLeast(result: WeightResult, band: ScoreBand): List<WeightedEntry> {
        val floor = band.ordinal
        return result.ranked.filter { it.band.ordinal <= floor }
    }

    /** 单方案汇总：条目数与平均总分；无入榜时均值 0.0，不抛除零异常。 */
    fun summaryOf(result: WeightResult): SchemeSummary {
        val avg = if (result.ranked.isEmpty()) 0.0 else {
            result.ranked.sumOf { it.score } / result.ranked.size
        }
        return SchemeSummary(result.scheme, result.ranked.size, avg)
    }
}
