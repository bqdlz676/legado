package io.legado.app.core.host.midnightweight

import kotlin.math.max

/**
 * 加权亮度排序 Host：按段时长与光强双权重合成得分，输出 TopK 与贡献分解。
 * 两套权重方案可切换；纯数学计算，无平台依赖。
 */
class SolarWeightHost {

    /**
     * 方案系数表：时长优先偏段长，光强优先偏单位光强。
     * 系数只在此处登记，新增方案补一行即可，排序算法不改。
     */
    fun meta(scheme: WeightScheme): WeightSchemeMeta = when (scheme) {
        WeightScheme.DURATION_FIRST -> WeightSchemeMeta(scheme, 1.0, 0.5, "时长优先")
        WeightScheme.LIGHT_FIRST -> WeightSchemeMeta(scheme, 0.5, 1.0, "光强优先")
    }

    /**
     * 加权排序主入口。
     * 得分 = 段长 ×（时长系数 × 归一化段长 + 光强系数 × 光强）；
     * K 非法（<1）视为取全量，K 超量取全量，保证返回列表非空约定明确。
     */
    fun rank(windows: List<SegmentWindow>, scheme: WeightScheme, topK: Int): WeightRanking {
        if (windows.isEmpty()) {
            return WeightRanking(scheme, 0.0, emptyList(), emptyList(), emptyList())
        }
        val coef = meta(scheme)
        val maxDuration = max(1, windows.maxOf { safeDuration(it) })
        val contributions = windows.map { w ->
            val duration = safeDuration(w)
            val intensity = safeIntensity(w.lightIntensity)
            val normDuration = duration.toDouble() / maxDuration
            // 双权重合成：时长项与光强项分别乘系数后相加，再乘段长得到加权亮度。
            val score = duration.toDouble() *
                (coef.durationCoef * normDuration + coef.intensityCoef * intensity)
            SegmentContribution(w.segment, duration, intensity, scheme, score, 0.0)
        }
        val total = contributions.sumOf { it.rawScore }
        val withShare = contributions.map { c ->
            val share = if (total > 0.0) c.rawScore / total * 100.0 else 0.0
            c.copy(sharePercent = share)
        }
        // 排序：得分降序；等值按段枚举序，保证结果确定可复现。
        val ordered = withShare.sortedWith(
            compareByDescending<SegmentContribution> { it.rawScore }.thenBy { it.segment.ordinal }
        )
        val entries = ordered.mapIndexed { index, c -> WeightRankEntry(c, index + 1) }
        val k = when {
            topK < 1 -> ordered.size
            topK > ordered.size -> ordered.size
            else -> topK
        }
        return WeightRanking(scheme, total, ordered.take(k), ordered, entries)
    }

    /** 段长兜底：起止逆序时记 0，避免负时长进入得分。 */
    private fun safeDuration(w: SegmentWindow): Int {
        val d = w.endMinute - w.startMinute
        return if (d < 0) 0 else d
    }

    /** 光强兜底：NaN 记 0，负值记 0，超过 1 钳到 1，保持归一化口径。 */
    private fun safeIntensity(v: Double): Double {
        if (v.isNaN()) return 0.0
        if (v < 0.0) return 0.0
        return if (v > 1.0) 1.0 else v
    }
}
