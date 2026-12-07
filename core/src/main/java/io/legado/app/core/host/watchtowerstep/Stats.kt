package io.legado.app.core.host.watchtowerstep

/**
 * 防御层级派生统计层。
 * 只消费 Host 的判定结果，不重新落阶；强度按阶数归一化，分母为最高阶编号。
 * 适用条件：错误结果（ok=false）也能派生，指标回到安全默认值。
 */
class WatchtowerStepStats {

    /** 层级派生指标。 */
    data class StepStats(
        /** 防御强度：当前阶数 / 最高阶数，取值 0–1。 */
        val strength: Double,
        /** 已命中的高阶要素数量。 */
        val reachedCount: Int,
        /** 是否达到最高阶多重围。 */
        val isMaxTier: Boolean,
        /** 下一阶名称；已达最高阶时为空串。 */
        val nextTierName: String,
        /** 距下一阶最短的要素缺口数；已达最高阶为 0。 */
        val nextTierGap: Int,
        /** 当前起主导作用的高阶要素名称；全未命中返回"无"。 */
        val dominantElement: String,
        /** 未命中要素及其缺口的中文描述列表。 */
        val pendingGaps: List<String>,
    )

    /** 派生层级指标。 */
    fun derive(output: StepOutput): StepStats {
        // 强度归一化：阶数除以最高阶；最高阶为 4，分母非零，天然不除零。
        val strength = output.tier.toDouble() / StepSpec.MAX_TIER.toDouble()
        val isMaxTier = output.tier >= StepSpec.MAX_TIER

        // 下一阶定位：阶数加一，阶名由 Host 的阶名表给出；最高阶之后不再续阶。
        val nextTierName = if (isMaxTier) "" else tierNameOf(output.tier + 1)
        // 距下一阶的缺口：取所有未命中要素里最小缺口；已达最高阶记 0。
        val pending = output.hits.filter { !it.reached }
        val nextTierGap = if (isMaxTier) 0 else pending.minOfOrNull { it.gap } ?: 0

        // 主导要素：命中要素中阈值口径对应的最高阶要素；这里取命中列表最后一个（阶位最高）。
        val dominantElement = output.hits.lastOrNull { it.reached }
            ?.element?.label ?: "无"

        // 未命中缺口描述：逐条写成"要素名：还差 N"，供报告直接拼接。
        val pendingGaps = pending.map { hit ->
            "${hit.element.label}：还差 ${hit.gap} 达 ${hit.threshold}"
        }

        return StepStats(
            strength = strength,
            reachedCount = output.reachedElementCount,
            isMaxTier = isMaxTier,
            nextTierName = nextTierName,
            nextTierGap = nextTierGap,
            dominantElement = dominantElement,
            pendingGaps = pendingGaps,
        )
    }

    /** 阶名查询：复用 Host 阶名表，避免在 Stats 里再抄一份映射。 */
    private fun tierNameOf(tier: Int): String = WatchtowerStepHost().tierName(tier)

    /** 强度档位文案：按强度四舍五入到低/中/高三档，便于界面粗粒度展示。 */
    fun strengthBand(stats: StepStats): String = when {
        stats.strength >= 0.75 -> "高防御"
        stats.strength >= 0.4 -> "中防御"
        stats.strength > 0.0 -> "低防御"
        else -> "无防御"
    }

    /** 要素完备度：已命中要素占四要素的比例；要素总数为常量 4。 */
    fun elementCoverage(output: StepOutput): Double =
        if (output.hits.isEmpty()) 0.0 else {
            output.reachedElementCount.toDouble() / output.hits.size.toDouble()
        }

    /** 汇总描述：一行中文概括当前层级与短板，供日志与卡片直接使用。 */
    fun summarize(output: StepOutput, stats: StepStats): String {
        val base = "阶 ${output.tier} ${output.tierName}（强度 ${"%.2f".format(stats.strength)}）"
        return if (stats.isMaxTier) {
            "$base，已达最高防御阶"
        } else {
            "$base，距${stats.nextTierName}还差 ${stats.nextTierGap}"
        }
    }

    /**
     * 升级路径：按缺口从小到大排出未达标要素。
     * 为什么按缺口排序：补防时优先补最容易达标（缺口最小）的要素，投入产出比最高。
     */
    fun upgradePath(output: StepOutput): List<ElementHit> =
        output.hits.filter { !it.reached }.sortedBy { it.gap }

    /** 各要素对当前阶位的贡献说明：命中要素写出要素名，未命中写出缺口。 */
    fun contributionLines(output: StepOutput): List<String> =
        output.hits.map { hit ->
            if (hit.reached) {
                "${hit.element.label} ${hit.actual}（达标 ${hit.threshold}）"
            } else {
                "${hit.element.label} ${hit.actual}（未达 ${hit.threshold}，缺 ${hit.gap}）"
            }
        }

    /** 阶位 progression：从阶 0 到当前阶的中文链路，便于在长文里回溯防御沿革。 */
    fun progressionLine(output: StepOutput): String {
        val names = (StepSpec.TIER_PLAIN..output.tier).map { tierNameOf(it) }
        return names.joinToString(" → ")
    }

    /** 是否存在临界要素：实际值恰好等于阈值，归属刚计入高阶。 */
    fun hasBoundaryHit(output: StepOutput): Boolean =
        output.hits.any { it.reached && it.actual == it.threshold }

    /** 边界命中要素清单：供验收逐条核对临界归属。 */
    fun boundaryHits(output: StepOutput): List<ElementHit> =
        output.hits.filter { it.reached && it.actual == it.threshold }

    /**
     * 两阶对照：阶位差决定方向。
     * 为什么只比阶位不比要素：排序口径以落阶为准，要素明细已在命中列表里，不重复加权。
     */
    fun compare(self: StepOutput, other: StepOutput): TierCompare {
        val delta = self.tier - other.tier
        val relation = when {
            delta > 0 -> "更强"
            delta < 0 -> "更弱"
            else -> "持平"
        }
        return TierCompare(
            selfTier = self.tier,
            otherTier = other.tier,
            delta = delta,
            relation = relation,
        )
    }

    /** 全部五阶名称链路：用于档位表完整展示，不随当前输入变化。 */
    fun fullTierChain(): String {
        val names = (StepSpec.TIER_PLAIN..StepSpec.MAX_TIER).map { tierNameOf(it) }
        return names.joinToString(" / ")
    }
}
