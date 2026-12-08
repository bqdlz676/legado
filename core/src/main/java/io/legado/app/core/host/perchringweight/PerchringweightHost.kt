package io.legado.app.core.host.perchringweight

import kotlin.math.isNaN

/**
 * 双权重排序宿主。
 * 打分前先做 min-max 归一化：体积越大归一值越高；耗条越少归一值越高。
 * 两套权重方案可切；归一化在同一批候选内进行，跨批次不可直接比得分。
 */
class PerchringweightHost {

    /** 耗条量：条数乘单条长，即这批笼用掉的竖条总长度（毫米）。 */
    fun consumeOf(item: PerchringweightItem): Double = item.barTotal * item.barLength

    /** 单件是否可参评：体积与耗条都不能是 NaN 或负值。 */
    internal fun isValid(item: PerchringweightItem): Boolean {
        if (item.volume.isNaN() || item.barLength.isNaN()) return false
        if (item.volume < 0.0 || item.barLength < 0.0) return false
        if (item.barTotal < 0) return false
        return true
    }

    /**
     * 主入口：候选笼品 + 权重方案 + TopK → 排序结果。
     * 非法件剔除到 invalidCount；K 大于有效件数时取全部，K 非正时返回空榜。
     */
    fun rank(
        items: List<PerchringweightItem>,
        scheme: PerchringweightScheme,
        k: Int
    ): PerchringweightTopKResult {
        val valid = items.filter { isValid(it) }
        val invalidCount = items.size - valid.size
        if (valid.isEmpty() || k <= 0) {
            return PerchringweightTopKResult(scheme, k, emptyList(), valid.size, invalidCount)
        }

        val volumes = valid.map { it.volume }
        val consumes = valid.map { consumeOf(it) }
        val minV = volumes.minOrNull() ?: 0.0
        val maxV = volumes.maxOrNull() ?: 0.0
        val minC = consumes.minOrNull() ?: 0.0
        val maxC = consumes.maxOrNull() ?: 0.0

        val scored = valid.map { item ->
            val vNorm = normalizeHighBetter(item.volume, minV, maxV)
            val cNorm = normalizeLowBetter(consumeOf(item), minC, maxC)
            val score = scheme.wVolume * vNorm + scheme.wConsume * cNorm
            val shares = shareOf(score, scheme.wVolume * vNorm, scheme.wConsume * cNorm)
            PerchringweightRanked(
                item = item,
                score = score,
                volumeNorm = vNorm,
                consumeNorm = cNorm,
                volumeShare = shares.first,
                consumeShare = shares.second,
                rank = 0
            )
        }

        val ordered = scored.sortedByDescending { it.score }
        val limited = ordered.take(k.coerceAtMost(ordered.size))
        val ranked = limited.mapIndexed { index, r -> r.copy(rank = index + 1) }
        return PerchringweightTopKResult(scheme, k, ranked, valid.size, invalidCount)
    }

    /** 重载：按方案标识进入，未知标识回退均衡。 */
    fun rank(items: List<PerchringweightItem>, schemeKey: String, k: Int): PerchringweightTopKResult =
        rank(items, PerchringweightScheme.of(schemeKey), k)

    /** 高优指标归一化：区间相等时全员记 1，避免除零也避免把平手压成 0。 */
    internal fun normalizeHighBetter(value: Double, min: Double, max: Double): Double =
        if (max == min) 1.0 else (value - min) / (max - min)

    /** 低优指标归一化：耗条越少越好，故用 max 减 value；区间相等记 1。 */
    internal fun normalizeLowBetter(value: Double, min: Double, max: Double): Double =
        if (max == min) 1.0 else (max - value) / (max - min)

    /**
     * 贡献分解：两段加权值各占得分比例。
     * 得分接近 0 时两段都记 0，不做除零；比例之和在正常情况下为 1。
     */
    internal fun shareOf(score: Double, volumePart: Double, consumePart: Double): Pair<Double, Double> {
        if (score <= 0.0) return 0.0 to 0.0
        return volumePart / score to consumePart / score
    }

    /** 取榜首；空榜返回 null 由上层兜底。 */
    fun pickWinner(result: PerchringweightTopKResult): PerchringweightRanked? =
        result.ranked.firstOrNull()

    /** 一批有效候选的指标区间；空批四个边界都记 0。 */
    fun metricRange(items: List<PerchringweightItem>): PerchringweightMetricRange {
        val valid = items.filter { isValid(it) }
        if (valid.isEmpty()) {
            return PerchringweightMetricRange(0.0, 0.0, 0.0, 0.0)
        }
        val volumes = valid.map { it.volume }
        val consumes = valid.map { consumeOf(it) }
        return PerchringweightMetricRange(
            minVolume = volumes.minOrNull() ?: 0.0,
            maxVolume = volumes.maxOrNull() ?: 0.0,
            minConsume = consumes.minOrNull() ?: 0.0,
            maxConsume = consumes.maxOrNull() ?: 0.0
        )
    }

    /** 单件用料报告：体积非正时单位体积耗条记 0，不除零。 */
    fun itemReport(item: PerchringweightItem): PerchringweightItemReport {
        val consume = consumeOf(item)
        val ratio = if (item.volume > 0.0) consume / item.volume else 0.0
        return PerchringweightItemReport(item, consume, item.volume, ratio)
    }

    /** 单按体积降序：作为双权重榜的对照基准，看体积 alone 怎么排。 */
    fun rankByVolumeOnly(items: List<PerchringweightItem>): List<PerchringweightItem> =
        items.filter { isValid(it) }.sortedByDescending { it.volume }

    /** 单按耗条升序：越省越靠前，作为省条方案的对照基准。 */
    fun rankByConsumeOnly(items: List<PerchringweightItem>): List<PerchringweightItem> =
        items.filter { isValid(it) }.sortedBy { consumeOf(it) }

    /** 榜单编号列表：只取笼品 id，供台账落盘。 */
    fun topKIds(result: PerchringweightTopKResult): List<String> =
        result.ranked.map { it.item.id }

    /**
     * 平手组：与榜首得分差在容差内的所有件。
     * 用于发现并列第一，避免榜单把平手拆出先后。
     */
    fun tieGroup(result: PerchringweightTopKResult): List<PerchringweightRanked> {
        val top = result.ranked.firstOrNull() ?: return emptyList()
        return result.ranked.filter { kotlin.math.abs(it.score - top.score) <= SCORE_TIE_EPSILON }
    }

    /** 单件排名注记：得分、两段归一值与贡献占比。 */
    fun describeRanked(ranked: PerchringweightRanked): String =
        "#${ranked.rank} ${ranked.item.name} 得分 ${"%.3f".format(ranked.score)} " +
        "(体积占比 ${"%.2f".format(ranked.volumeShare)}，耗条占比 ${"%.2f".format(ranked.consumeShare)})"

    /** 方案权重文案：写明两段权重，落榜时随榜单一并存档。 */
    fun schemeWeightText(scheme: PerchringweightScheme): String =
        "${scheme.label}：体积 ${scheme.wVolume}，耗条 ${scheme.wConsume}"

    /** 体积最大的有效件；空批返回 null。 */
    fun volumeLeader(items: List<PerchringweightItem>): PerchringweightItem? =
        items.filter { isValid(it) }.maxByOrNull { it.volume }

    /** 耗条最省的有效件；空批返回 null。 */
    fun consumeSaver(items: List<PerchringweightItem>): PerchringweightItem? =
        items.filter { isValid(it) }.minByOrNull { consumeOf(it) }

    /** 两件得分是否持平：差在容差内视为同档。 */
    fun isTied(a: PerchringweightRanked, b: PerchringweightRanked): Boolean =
        kotlin.math.abs(a.score - b.score) <= SCORE_TIE_EPSILON

    /** 整榜压成多行文案，逐件列名次与贡献分解。 */
    fun describeTopK(result: PerchringweightTopKResult): String =
        result.ranked.joinToString("\n") { describeRanked(it) }

    /** 按编号在榜中找回单件；不在榜返回 null。 */
    fun findById(result: PerchringweightTopKResult, id: String): PerchringweightRanked? =
        result.ranked.firstOrNull { it.item.id == id }

    /** 榜单是否含指定编号；供上层判断某笼品是否进了 TopK。 */
    fun containsId(result: PerchringweightTopKResult, id: String): Boolean =
        result.ranked.any { it.item.id == id }

    /** 榜单是否为空；空榜由上层展示兜底态。 */
    fun isEmpty(result: PerchringweightTopKResult): Boolean = result.ranked.isEmpty()

    /** 榜单实际入榜件数；K 大于有效件数时等于有效件数。 */
    fun rankedCount(result: PerchringweightTopKResult): Int = result.ranked.size
}
