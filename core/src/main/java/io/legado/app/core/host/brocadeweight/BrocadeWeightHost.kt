package io.legado.app.core.host.brocadeweight

/**
 * Host：双权重排序。
 * 权重档位与比例写死在 [weightsOf]；排序先按总分降序，平分时按 id 升序，保证同输入两次结果一致。
 */
class BrocadeWeightHost {

    /** 入口：对条目排序取 TopK；非法条目剔除并计入 invalidCount，不抛异常。 */
    fun rank(items: List<BrocadeItem>, k: Int, mode: WeightMode): RankResult {
        val (wSilk, wDye) = weightsOf(mode)
        val valid = mutableListOf<BrocadeItem>()
        var invalid = 0
        for (item in items) {
            if (isValid(item)) {
                valid.add(item)
            } else {
                invalid += 1
            }
        }

        val scored = valid.map { item ->
            val silkPart = wSilk * item.silkUsage
            val dyePart = wDye * item.dyeCost
            Scored(item.id, silkPart, dyePart, silkPart + dyePart)
        }
        val sorted = scored.sortedWith(compareByDescending<Scored> { it.total }.thenBy { it.id })

        val take = if (k < 0) 0 else k
        val top = sorted.take(take)
        val entries = top.mapIndexed { index, scored ->
            RankedEntry(
                rank = index + 1,
                id = scored.id,
                silkPart = scored.silkPart,
                dyePart = scored.dyePart,
                total = scored.total
            )
        }
        return RankResult(entries = entries, invalidCount = invalid, mode = mode)
    }

    /** 合法性：id 非空，用丝量与成本均为有限非负；NaN、±Inf 与负值都判非法。 */
    private fun isValid(item: BrocadeItem): Boolean {
        if (item.id.isBlank()) return false
        if (!item.silkUsage.isFinite() || !item.dyeCost.isFinite()) return false
        if (item.silkUsage < 0.0 || item.dyeCost < 0.0) return false
        return true
    }

    /** 各档位权重：两项之和恒为 1，保证总分仍在原量纲附近，不被权重放大。 */
    private fun weightsOf(mode: WeightMode): Pair<Double, Double> {
        return when (mode) {
            WeightMode.SILK_FIRST -> Pair(0.7, 0.3)
            WeightMode.DYE_FIRST -> Pair(0.3, 0.7)
            WeightMode.BALANCED -> Pair(0.5, 0.5)
        }
    }

    /** 单条贡献分解：供不排序时单独查看一项的两项构成；权重档位与排序一致。 */
    fun breakdown(item: BrocadeItem, mode: WeightMode): RankedEntry {
        val (wSilk, wDye) = weightsOf(mode)
        val silkPart = wSilk * item.silkUsage
        val dyePart = wDye * item.dyeCost
        return RankedEntry(
            rank = 0,
            id = item.id,
            silkPart = silkPart,
            dyePart = dyePart,
            total = silkPart + dyePart
        )
    }

    /** 单条总分：不排序时单独取一项的加权总分，权重档位与排序一致。 */
    fun scoreOf(item: BrocadeItem, mode: WeightMode): Double {
        val entry = breakdown(item, mode)
        return entry.total
    }

    /** 分值档位：总分相对最大可能分量归一后切三档；空条目按轻样处理。 */
    fun tierOf(entry: RankedEntry, maxTotal: Double): WeightTier {
        if (maxTotal <= 0.0) return WeightTier.LIGHT
        val ratio = (entry.total / maxTotal).coerceIn(0.0, 1.0)
        return when {
            ratio >= BrocadeWeightRule.TIER_HEAVY -> WeightTier.HEAVY
            ratio >= BrocadeWeightRule.TIER_LIGHT -> WeightTier.MID
            else -> WeightTier.LIGHT
        }
    }

    /** 排序概览：首末标识、分值跨度与剔除数；结果为空时标识给 null，跨度记 0。 */
    fun overview(result: RankResult): RankOverview {
        val entries = result.entries
        if (entries.isEmpty()) {
            return RankOverview(
                rankCount = 0,
                topId = null,
                bottomId = null,
                scoreSpan = 0.0,
                invalidCount = result.invalidCount
            )
        }
        val totals = entries.map { it.total }
        val maxTotal = totals.maxOrNull() ?: 0.0
        val minTotal = totals.minOrNull() ?: 0.0
        return RankOverview(
            rankCount = entries.size,
            topId = entries.first().id,
            bottomId = entries.last().id,
            scoreSpan = maxTotal - minTotal,
            invalidCount = result.invalidCount
        )
    }

    /** 只用丝量排序：染色成本不参与，用于看纹样本身用丝偏重的分布。 */
    fun rankBySilk(items: List<BrocadeItem>): List<RankedEntry> {
        return rank(items, items.size, WeightMode.SILK_FIRST).entries
    }

    /** 只用成本排序：用丝量不参与，用于看染色耗费偏重的分布。 */
    fun rankByDye(items: List<BrocadeItem>): List<RankedEntry> {
        return rank(items, items.size, WeightMode.DYE_FIRST).entries
    }

    /** 用丝占比：单条内用丝分项占总分比例；总分零返回 0，避免除零。 */
    fun silkShare(entry: RankedEntry): Double {
        val sum = entry.silkPart + entry.dyePart
        if (sum <= 0.0) return 0.0
        return entry.silkPart / sum
    }

    /** 档位权重快照：返回某档位的用丝、染色权重对，供界面展示当前偏向。 */
    fun weightsSnapshot(mode: WeightMode): Pair<Double, Double> {
        return weightsOf(mode)
    }

    /** 档位文案：直接取枚举展示名，避免界面再拼中文。 */
    fun describeMode(mode: WeightMode): String {
        return mode.display
    }

    /** 条目是否可用：暴露校验口径，供列表在排序前先行灰显非法条目。 */
    fun accepts(item: BrocadeItem): Boolean {
        return isValid(item)
    }

    /** 内部暂存：排序用的中间结构，不暴露到 Model 层。 */
    private data class Scored(
        val id: String,
        val silkPart: Double,
        val dyePart: Double,
        val total: Double
    )
}
