package io.legado.app.core.host.impressionweight

import kotlin.math.min

/**
 * 双权重排序宿主：纯函数打分与排序，不读写外部状态。
 * 印张数走 min-max 归一化后乘印张权重；成品率本身已是 0–1 口径，直接乘成品率权重。
 * 非法条目剔除出排序并计入 code，不抛异常；归一化分母为零时该段贡献记零，杜绝除零。
 */
object ImpressionWeightHost {

    /** 主入口：按指定方案排序并截取前 K；K 非正时返回空 topK，全量 entries 仍可查。 */
    fun rank(plates: List<ImpressionPlate>, scheme: WeightScheme, topK: Int): ImpressionRanking {
        val valid = plates.filter { isValid(it) }
        val invalidCount = plates.size - valid.size
        if (valid.isEmpty()) {
            return ImpressionRanking(
                scheme = scheme,
                code = ImpressionWeightCode.ALL_INVALID,
                note = "无有效版片条目，排序为空",
                entries = emptyList(),
                topK = emptyList()
            )
        }

        val minImp = valid.minOf { it.impressions }
        val maxImp = valid.maxOf { it.impressions }
        val scored = valid.map { plate ->
            val normImp = normalize(plate.impressions, minImp, maxImp)
            val impressionShare = normImp * scheme.impressionWeight
            val yieldShare = plate.yield * scheme.yieldWeight
            ImpressionScore(
                id = plate.id,
                impressions = plate.impressions,
                yield = plate.yield,
                impressionShare = impressionShare,
                yieldShare = yieldShare,
                score = impressionShare + yieldShare,
                rank = 0
            )
        }

        // 排序：得分降序；同分时按 id 升序，保证并列结果确定可复现。
        val ordered = scored.sortedWith(
            compareByDescending<ImpressionScore> { it.score }.thenBy { it.id }
        ).mapIndexed { index, item -> item.copy(rank = index + 1) }

        val k = when {
            topK <= 0 -> 0
            else -> min(topK, ordered.size)
        }
        val top = ordered.subList(0, k)
        val code = if (invalidCount > 0) ImpressionWeightCode.PARTIAL_INVALID else ImpressionWeightCode.OK
        val note = when (code) {
            ImpressionWeightCode.PARTIAL_INVALID -> "部分条目非法已剔除，余 ${ordered.size} 条参与排序"
            else -> "全部 ${ordered.size} 条参与排序"
        }
        return ImpressionRanking(scheme, code, note, ordered, top)
    }

    /** 全量排序便捷入口：不截断 topK，entries 即有序全表；全量返回供上层做名次对照与方案对比，避免重复截断口径。 */
    fun rankAll(plates: List<ImpressionPlate>, scheme: WeightScheme): ImpressionRanking {
        return rank(plates, scheme, Int.MAX_VALUE)
    }

    /** 只取名次编号序列：便于上层做方案间名次对照，不重复打分。 */
    fun rankIds(plates: List<ImpressionPlate>, scheme: WeightScheme): List<String> {
        return rankAll(plates, scheme).entries.map { it.id }
    }

    /** 两方案对比：榜首一致性、榜首得分差与名次翻转条数；空表返回空口径结论。预留，尚未接线：当前主源与测试未调用本方法。 */
    fun compareSchemes(plates: List<ImpressionPlate>): SchemeVerdict {
        val balanced = rankAll(plates, WeightScheme.BALANCED)
        val yieldFirst = rankAll(plates, WeightScheme.YIELD_FIRST)
        val bTop = balanced.entries.firstOrNull()
        val yTop = yieldFirst.entries.firstOrNull()
        val balancedWinner = bTop?.id ?: ""
        val yieldWinner = yTop?.id ?: ""
        val delta = kotlin.math.abs((bTop?.score ?: 0.0) - (yTop?.score ?: 0.0))
        return SchemeVerdict(
            balancedWinner = balancedWinner,
            yieldFirstWinner = yieldWinner,
            sameWinner = balancedWinner.isNotBlank() && balancedWinner == yieldWinner,
            topScoreDelta = delta,
            rankFlipCount = countFlips(balanced.entries, yieldFirst.entries)
        )
    }

    /** 名次翻转计数：按编号对齐两套名次，位次差超过 1 计一次翻转，反映方案敏感度。 */
    private fun countFlips(
        balanced: List<ImpressionScore>,
        yieldFirst: List<ImpressionScore>
    ): Int {
        val yieldOrder = yieldFirst.mapIndexed { index, score -> score.id to index }.toMap()
        var flips = 0
        for ((index, score) in balanced.withIndex()) {
            val other = yieldOrder[score.id] ?: continue
            if (kotlin.math.abs(index - other) > 1) {
                flips += 1
            }
        }
        return flips
    }

    /** 均衡方案便捷入口：全量有序表，口径与主入口 rankAll 一致。预留，尚未接线：当前主源与测试未调用本方法。 */
    fun balancedRank(plates: List<ImpressionPlate>): ImpressionRanking {
        return rankAll(plates, WeightScheme.BALANCED)
    }

    /** 成品率优先方案便捷入口：全量有序表，便于看板直接取第二套排名。预留，尚未接线：当前主源与测试未调用本方法。 */
    fun yieldFirstRank(plates: List<ImpressionPlate>): ImpressionRanking {
        return rankAll(plates, WeightScheme.YIELD_FIRST)
    }

    /** 单方案榜首编号：空表或全非法时返回空串，不抛异常。 */
    fun winnerUnder(plates: List<ImpressionPlate>, scheme: WeightScheme): String {
        return rankAll(plates, scheme).entries.firstOrNull()?.id ?: ""
    }

    /** 方案清单：两套方案标签按枚举顺序返回，供切换控件展示，顺序不随声明漂移。 */
    fun schemeCatalog(): List<String> {
        return WeightScheme.values().map { it.label }
    }

    /** 方案数量：与方案清单配套，供统计口径核对当前接入几套权重。 */
    fun schemeCount(): Int {
        return WeightScheme.values().size
    }

    /** 条目有效性：编号非空；印张数有限非负；成品率有限且落在 0–1 闭区间。 */
    private fun isValid(plate: ImpressionPlate): Boolean {
        if (plate.id.isBlank()) return false
        if (!plate.impressions.isFinite() || plate.impressions < 0.0) return false
        if (!plate.yield.isFinite() || plate.yield < 0.0 || plate.yield > 1.0) return false
        return true
    }

    /** min-max 归一化：最大等于最小时分母为零，整段归零，避免把无差异样本算成 NaN。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max <= min) return 0.0
        return (value - min) / (max - min)
    }
}
