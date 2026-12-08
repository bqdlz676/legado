package io.legado.app.core.host.tunepitchweight

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 双权重排序宿主：音准精度与工时两套量纲归一化后，按方案权重合成 Composite，
 * 输出 TopK 与逐条贡献分解。纯函数，不持有批次状态。
 */
class TunepitchWeightHost {

    /**
     * 排序主入口。
     * @param items 待排序笛品
     * @param scheme 权重方案，默认均衡
     * @param topK 保留前 K 条；越界自动夹到 1..批次长度，空批返回空
     */
    fun rank(
        items: List<TunepitchWeightItem>,
        scheme: TunepitchWeightScheme = TunepitchWeightScheme.BALANCED,
        topK: Int = items.size
    ): TunepitchWeightRankResult {
        if (items.isEmpty()) {
            return TunepitchWeightRankResult(scheme = scheme, topK = 0, cleanedCount = 0, items = emptyList())
        }

        // 先清洗工时与音准：NaN / 负值按兜底口径处理，清洗条数单独记账供台账回看。
        var cleanedCount = 0
        val cleanMinutes = items.map { item ->
            val sanitized = sanitizeMinutes(item.minutes)
            if (!item.minutes.isFinite() || item.minutes < 0.0) cleanedCount += 1
            sanitized
        }
        val minMinutes = cleanMinutes.minOrNull() ?: 0.0
        val maxMinutes = cleanMinutes.maxOrNull() ?: 0.0
        val minuteRange = maxMinutes - minMinutes

        val ranked = items.mapIndexed { index, item ->
            val rawPitch = item.pitchScore
            val pitchNorm = sanitizePitch(rawPitch) / 100.0
            if (!rawPitch.isFinite() || rawPitch < 0.0 || rawPitch > 100.0) cleanedCount += 1
            // 工时归一化：越低越好，先压到 0–1 再取反成得分。
            // 全批工时时 range 为 0，归一化取中性 0.5，避免除零且不偏袒任一条。
            val hourNorm = if (minuteRange == 0.0) 0.5 else (cleanMinutes[index] - minMinutes) / minuteRange
            val hourScore = 1.0 - hourNorm

            val pitchContrib = scheme.pitchWeight * pitchNorm
            val hourContrib = scheme.hourWeight * hourScore
            val composite = pitchContrib + hourContrib

            // 贡献占比：Composite 为 0 时两段均分 0.5，防止零分母把占比写成 NaN。
            val pitchShare: Double
            val hourShare: Double
            if (composite == 0.0) {
                pitchShare = 0.5
                hourShare = 0.5
            } else {
                pitchShare = pitchContrib / composite
                hourShare = hourContrib / composite
            }

            TunepitchWeightRanked(
                id = item.id,
                rank = 0,
                composite = composite,
                pitchNorm = pitchNorm,
                hourScore = hourScore,
                pitchContribution = pitchContrib,
                hourContribution = hourContrib,
                pitchShare = pitchShare,
                hourShare = hourShare,
                schemeLabel = scheme.label
            )
        }

        // 排序：Composite 降序；同分按 id 升序，保证同批重复排序结果稳定可复现。
        val sorted = ranked.sortedWith(compareByDescending<TunepitchWeightRanked> { it.composite }.thenBy { it.id })
        val safeK = min(max(topK, 1), sorted.size)
        val top = sorted.take(safeK).mapIndexed { i, row -> row.copy(rank = i + 1) }

        return TunepitchWeightRankResult(scheme = scheme, topK = top.size, cleanedCount = cleanedCount, items = top)
    }

    /** 两套方案并行对照：返回各方案 TopK id 列表、交集条数与名次摆动幅度。 */
    fun compareSchemes(
        items: List<TunepitchWeightItem>,
        topK: Int
    ): Map<String, Any> {
        val balanced = rank(items, TunepitchWeightScheme.BALANCED, topK)
        val priority = rank(items, TunepitchWeightScheme.PRIORITY_PITCH, topK)
        val balancedIds = balanced.items.map { it.id }
        val priorityIds = priority.items.map { it.id }
        val overlap = balancedIds.intersect(priorityIds).size

        // 名次摆动：同一 id 在两方案 TopK 内的名次差绝对值，反映方案敏感件。
        val swing = mutableMapOf<String, Int>()
        balanced.items.forEach { row ->
            val other = priority.items.firstOrNull { it.id == row.id }
            if (other != null) swing[row.id] = abs(row.rank - other.rank)
        }
        return mapOf(
            "balanced" to balancedIds,
            "priorityPitch" to priorityIds,
            "overlap" to overlap,
            "rankSwing" to swing
        )
    }

    /** 同 id 去重：重复条目保留音准分更高的一条，防止同名件占两个名次槽。 */
    fun dedupeById(items: List<TunepitchWeightItem>): List<TunepitchWeightItem> {
        val best = linkedMapOf<String, TunepitchWeightItem>()
        for (item in items) {
            val prev = best[item.id]
            if (prev == null || sanitizePitch(item.pitchScore) > sanitizePitch(prev.pitchScore)) {
                best[item.id] = item
            }
        }
        return best.values.toList()
    }

    /** 方案权重自检：两套方案权重之和必须为 1，否则 Composite 量纲会漂移。 */
    fun schemeInvariant(scheme: TunepitchWeightScheme): Boolean {
        return scheme.pitchWeight + scheme.hourWeight == 1.0
    }

    /** 榜首优势：第一名与第二名 Composite 之差；不足两件返回 0。 */
    fun leaderMargin(ranked: List<TunepitchWeightRanked>): Double {
        if (ranked.size < 2) return 0.0
        return ranked[0].composite - ranked[1].composite
    }

    /** 贡献分解自检：两段占比都落在 0–1 且合计为 1，供结果落表前兜底校验。 */
    fun contributionSanity(row: TunepitchWeightRanked): Boolean {
        val sharesOk = row.pitchShare in 0.0..1.0 && row.hourShare in 0.0..1.0
        val sumOk = kotlin.math.abs(row.pitchShare + row.hourShare - 1.0) <= 1e-9
        return sharesOk && sumOk
    }

    /** TopK 口径描述：把截断后的名次范围翻成一句注记，供台账留痕。 */
    fun topKDescription(result: TunepitchWeightRankResult): String {
        return "方案 ${result.scheme.label}，保留前 ${result.topK} 条，清洗异常参数 ${result.cleanedCount} 条"
    }

    /** Composite 区间自检：合成分必须落在 0–1，越界说明归一化或权重有误。 */
    fun compositeInRange(row: TunepitchWeightRanked): Boolean {
        return row.composite in 0.0..1.0
    }

    /** 按 id 取名次：找不到返回 -1，供两方案对照时定位同名件。 */
    fun rankOf(id: String, ranked: List<TunepitchWeightRanked>): Int {
        return ranked.firstOrNull { it.id == id }?.rank ?: -1
    }

    /** 空批提示：空输入时返回固定注记，避免界面出现空指针文案。 */
    fun emptyNote(): String = "待排序笛品为空"

    /** 音准清洗：非有限值按 0，越界分数夹回 0–100。 */
    private fun sanitizePitch(score: Double): Double {
        if (!score.isFinite()) return 0.0
        return min(max(score, 0.0), 100.0)
    }

    /** 工时清洗：非有限值与负值按 0，工时不允许为负。 */
    private fun sanitizeMinutes(minutes: Double): Double {
        if (!minutes.isFinite()) return 0.0
        return max(minutes, 0.0)
    }
}
