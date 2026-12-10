package io.legado.app.core.host.charcoalwweight

import kotlin.math.min

/**
 * 双权重排序宿主：出炭率与耗柴归一后按方案权重合成综合分，输出名次与贡献分解。
 * 除零全部钳制；非法批次剔除留痕，不抛异常。
 */
class WeightHost {

    /** 柴炭比哨兵：出炭为零时耗柴效率记为极差，用大哨兵代替无穷大，避免 Inf 进入排序。 */
    private val ratioSentinel = 1e9

    /**
     * 主入口：对一批窑次按指定方案排序。
     * @param batches 窑次记录
     * @param scheme 权重方案
     * @param topK 取前 K 条；K 小于等于 0 视为不取前列，大于总数则取全量
     */
    fun rank(batches: List<KilnBatch>, scheme: WeightScheme, topK: Int): WeightResult {
        if (batches.isEmpty()) {
            return WeightResult(
                scheme = scheme,
                entries = emptyList(),
                topK = emptyList(),
                total = 0,
                status = WeightCode.ERR_EMPTY,
                message = "无窑次记录可排",
            )
        }

        val valid = mutableListOf<KilnBatch>()
        var invalid = 0
        for (batch in batches) {
            if (isValid(batch)) {
                valid.add(batch)
            } else {
                invalid += 1
            }
        }

        if (valid.isEmpty()) {
            return WeightResult(
                scheme = scheme,
                entries = emptyList(),
                topK = emptyList(),
                total = 0,
                status = WeightCode.ERR_EMPTY,
                message = "全部批次非法，无有效窑次",
            )
        }

        // 先算每条的原始指标，再在全量内归一，保证不同窑次之间可比。
        val raw = valid.map { batch -> rawMetrics(batch) }
        val maxRate = raw.maxOf { it.rate }
        val finiteRatios = raw.filter { it.ratio < ratioSentinel }.map { it.ratio }
        val minRatio = finiteRatios.minOrNull() ?: 0.0

        val entries = raw.map { metric ->
            val rateScore = if (maxRate > 0.0) metric.rate / maxRate else 0.0
            val woodScore = if (minRatio > 0.0 && metric.ratio < ratioSentinel) {
                minRatio / metric.ratio
            } else {
                0.0
            }
            compose(metric, rateScore, woodScore, scheme)
        }

        // 排序：综合分降序；同分按编号升序，保证并列时名次确定可复现。
        val sorted = entries.sortedWith(
            compareByDescending<RankEntry> { it.score }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        val k = clampTopK(topK, ranked.size)
        val top = ranked.take(k)

        val status = if (invalid > 0) WeightCode.ERR_BATCH else WeightCode.OK
        val message = if (invalid > 0) {
            "已剔除 $invalid 条非法批次，参与排序 ${ranked.size} 条"
        } else {
            "排序完成，方案 ${scheme.label}"
        }

        return WeightResult(
            scheme = scheme,
            entries = ranked,
            topK = top,
            total = ranked.size,
            status = status,
            message = message,
        )
    }

    /** 批次合法性：编号非空、两项非负且为有限值；负数、NaN、±∞ 与缺测不参与排序。 */
    private fun isValid(batch: KilnBatch): Boolean {
        if (batch.id.isBlank()) return false
        if (!batch.charcoalKg.isFinite() || !batch.woodKg.isFinite()) return false
        return batch.charcoalKg >= 0.0 && batch.woodKg >= 0.0
    }

    /** 原始指标：出炭率 = 炭 / 柴；柴炭比 = 柴 / 炭。分母非正按兜底值处理。 */
    private fun rawMetrics(batch: KilnBatch): RawMetric {
        val rate = if (batch.woodKg > 0.0) batch.charcoalKg / batch.woodKg else 0.0
        val ratio = if (batch.charcoalKg > 0.0) batch.woodKg / batch.charcoalKg else ratioSentinel
        return RawMetric(batch.id, batch.charcoalKg, batch.woodKg, rate, ratio)
    }

    /**
     * 合成综合分与贡献占比。
     * 出炭段占比 = 出炭加权分 / 综合分；耗柴段占比与之互补。
     * 综合分为零（两条指标都归一为 0）时两段各记 0.5，避免除零且占比仍成对。
     */
    private fun compose(
        metric: RawMetric,
        rateScore: Double,
        woodScore: Double,
        scheme: WeightScheme,
    ): RankEntry {
        val charcoalWeighted = scheme.wCharcoal * rateScore
        val woodWeighted = scheme.wWood * woodScore
        val score = charcoalWeighted + woodWeighted
        val charcoalShare = if (score > 0.0) charcoalWeighted / score else 0.5
        val woodShare = 1.0 - charcoalShare
        return RankEntry(
            id = metric.id,
            rank = 0,
            score = score,
            charcoalShare = charcoalShare,
            woodShare = woodShare,
            rate = metric.rate,
            ratio = metric.ratio,
            rateScore = rateScore,
            woodScore = woodScore,
        )
    }

    /** TopK 钳制：负数与零取 0，超出总数取总数。 */
    private fun clampTopK(topK: Int, total: Int): Int {
        if (topK <= 0) return 0
        return min(topK, total)
    }

    /** 直取前列：只返回前 K 条条目，便于上层卡片直读；空批次返回空表。 */
    fun topOnly(batches: List<KilnBatch>, scheme: WeightScheme, topK: Int): List<RankEntry> {
        return rank(batches, scheme, topK).topK
    }

    /** 方案权重和复检：两段权重之和应为 1，配置漂移时返回 false。 */
    fun schemeSound(scheme: WeightScheme): Boolean {
        return scheme.wCharcoal >= 0.0 && scheme.wWood >= 0.0 &&
            kotlin.math.abs(scheme.wCharcoal + scheme.wWood - 1.0) <= 1e-9
    }

    /** 非法批次数：供上层剔除留痕，不改变排序口径。 */
    fun invalidCount(batches: List<KilnBatch>): Int {
        return batches.count { !isValid(it) }
    }

    /** 单条出炭率直算：非有限（NaN / ±Inf）或分母非正返回 0，供注记快速查值。 */
    fun rateOf(batch: KilnBatch): Double {
        if (!batch.charcoalKg.isFinite() || !batch.woodKg.isFinite()) return 0.0
        if (batch.woodKg > 0.0) return batch.charcoalKg / batch.woodKg
        return 0.0
    }

    /** 内部原始指标载体，不对外暴露。 */
    private data class RawMetric(
        val id: String,
        val charcoalKg: Double,
        val woodKg: Double,
        val rate: Double,
        val ratio: Double,
    )
}
