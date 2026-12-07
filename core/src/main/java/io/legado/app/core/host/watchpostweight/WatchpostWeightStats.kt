package io.legado.app.core.host.watchpostweight

/**
 * 线路排序批量统计。
 * 适用条件：输入为 rank 产出的得分表；空表返回零值汇总，不抛异常。
 * 职责：均值、榜首、贡献分解均值，Host 只负责打分排序。
 */
object WatchpostWeightStats {

    /** 汇总单方案得分表：均值与贡献分解均值仅按有效条目计算。 */
    fun summarize(scored: List<ScoredRoute>): WeightSummary {
        val valid = scored.filter { it.valid }
        val best = valid.firstOrNull()?.id ?: ""
        return WeightSummary(
            scheme = valid.firstOrNull()?.scheme ?: "",
            total = scored.size,
            validCount = valid.size,
            avgScore = average(valid) { it.totalScore },
            bestId = best,
            avgDistPart = average(valid) { it.distPart },
            avgDelayPart = average(valid) { it.delayPart }
        )
    }

    /** 有效条目平均得分；空表返回 0.0。 */
    fun avgScore(scored: List<ScoredRoute>): Double {
        val valid = scored.filter { it.valid }
        return average(valid) { it.totalScore }
    }

    /** 榜首线路标识；空表返回空串。 */
    fun bestId(scored: List<ScoredRoute>): String {
        return scored.firstOrNull { it.valid }?.id ?: ""
    }

    /** 非法线路条数：标识缺失或数值越界的条目。 */
    fun invalidCount(scored: List<ScoredRoute>): Int {
        return scored.count { !it.valid }
    }

    /** 距离贡献分解均值；空表返回 0.0。 */
    fun avgDistPart(scored: List<ScoredRoute>): Double {
        return average(scored.filter { it.valid }) { it.distPart }
    }

    /** 时延贡献分解均值；空表返回 0.0。 */
    fun avgDelayPart(scored: List<ScoredRoute>): Double {
        return average(scored.filter { it.valid }) { it.delayPart }
    }

    /**
     * 两套方案同批对比：键为方案名，值为该方案汇总。
     * 为什么在 Stats 层做：方案对比是统计视角，Host 保持单方案打分纯粹。
     */
    fun compareSchemes(routes: List<WeightRoute>): Map<String, WeightSummary> {
        val result = LinkedHashMap<String, WeightSummary>()
        for (scheme in WatchpostWeightHost.schemes()) {
            val scored = WatchpostWeightHost.rank(routes, scheme)
            result[scheme.label] = summarize(scored)
        }
        return result
    }

    /** 通用均值抽取：空表兜底 0.0，避免各指标重复写除零判断。 */
    private fun average(valid: List<ScoredRoute>, pick: (ScoredRoute) -> Double): Double {
        if (valid.isEmpty()) return 0.0
        return valid.sumOf(pick) / valid.size
    }

    /** 得分极差：最高有效得分减最低有效得分；空表返回 0.0。 */
    fun scoreSpread(scored: List<ScoredRoute>): Double {
        val valid = scored.filter { it.valid }
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.totalScore } - valid.minOf { it.totalScore }
    }

    /** 主导贡献项：距离均值与时延均值孰高，返回"距离"或"时延"；空表返回"无"。 */
    fun dominantPart(scored: List<ScoredRoute>): String {
        val valid = scored.filter { it.valid }
        if (valid.isEmpty()) return "无"
        val dist = valid.sumOf { it.distPart }
        val delay = valid.sumOf { it.delayPart }
        return if (dist >= delay) "距离" else "时延"
    }

    /** 非法条目占比；空表返回 0.0。 */
    fun invalidRate(scored: List<ScoredRoute>): Double {
        if (scored.isEmpty()) return 0.0
        return invalidCount(scored).toDouble() / scored.size
    }

    /** 得分档位计数：键为档位标签，值为有效条目数。 */
    fun bandCounts(scored: List<ScoredRoute>): Map<String, Int> {
        val bucket = LinkedHashMap<String, Int>()
        for (r in scored.filter { it.valid }) {
            val band = WatchpostWeightHost.bandOf(r.totalScore).label
            bucket[band] = (bucket[band] ?: 0) + 1
        }
        return bucket
    }

    /**
     * 两套方案均分对照：返回均分更高的方案名。
     * 为什么比均分而非榜首：榜首受单条极端线路影响，均分更能代表整批适配度。
     */
    fun schemeWithHigherAvg(routes: List<WeightRoute>): String {
        val comparison = compareSchemes(routes)
        return comparison.maxByOrNull { it.value.avgScore }?.key ?: ""
    }

    /** 榜单标识清单：按名次顺序；空表返回空表。 */
    fun topIds(scored: List<ScoredRoute>): List<String> =
        scored.filter { it.valid }.map { it.id }

    /** 有效线路标识去重清单，保持原名次顺序。 */
    fun validIds(scored: List<ScoredRoute>): List<String> = topIds(scored).distinct()

    /** 有效条目条数；空表返回 0。 */
    fun validCount(scored: List<ScoredRoute>): Int = scored.count { it.valid }

    /** 有效条目占比；空表返回 0.0。 */
    fun validRate(scored: List<ScoredRoute>): Double {
        if (scored.isEmpty()) return 0.0
        return scored.count { it.valid }.toDouble() / scored.size
    }

    /** 距离贡献均值与时延贡献均值之差；正值为距离主导，负值为时延主导。 */
    fun partGap(scored: List<ScoredRoute>): Double =
        avgDistPart(scored) - avgDelayPart(scored)

    /**
     * 简评表：榜首记"首选"，前三分之一记"可用"，其余记"靠后"。
     * 档位按名次比例切分，避免固定条数在大批次下失真。
     */
    fun reviews(scored: List<ScoredRoute>): List<RouteReview> {
        val valid = scored.filter { it.valid }
        val total = valid.size
        return valid.map { r ->
            val comment = when {
                r.rank == 1 -> "首选"
                total > 0 && r.rank <= (total + 2) / 3 -> "可用"
                else -> "靠后"
            }
            RouteReview(r.id, r.rank, total, comment)
        }
    }
}
