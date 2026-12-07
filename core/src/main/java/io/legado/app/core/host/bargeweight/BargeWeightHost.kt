package io.legado.app.core.host.bargeweight

import kotlin.math.max
import kotlin.math.min

// 船队排序宿主：吃载重与航程两条序列，按可切权重合成总分，输出 TopK 与贡献分解。
// 适用条件：同口径采集的载重（吨）与航程（里）；跨口径数据需先在采集层换算归一。
class BargeWeightHost {

    // 主入口：先挡空批与脏值，再归一化、合成、排序、截断；失败一律返回 Failure，不抛异常。
    fun rank(
        vessels: List<BargeVessel>,
        scheme: BargeWeightScheme,
        topK: Int
    ): BargeWeightResult {
        if (vessels.isEmpty()) {
            return BargeWeightResult.Failure(BargeWeightError.E_EMPTY, "船队为空，无可排序对象")
        }

        // 逐条校验：脏值在归一化之前挡下，避免 NaN 顺着 min-max 传播成全表 NaN。
        for (v in vessels) {
            if (v.cargo.isNaN() || v.voyage.isNaN()) {
                return BargeWeightResult.Failure(BargeWeightError.E_NAN, "船 ${v.id} 运力含 NaN")
            }
            if (v.cargo.isInfinite() || v.voyage.isInfinite()) {
                return BargeWeightResult.Failure(BargeWeightError.E_NAN, "船 ${v.id} 运力含无穷大")
            }
            if (v.cargo < 0.0 || v.voyage < 0.0) {
                return BargeWeightResult.Failure(BargeWeightError.E_NEGATIVE, "船 ${v.id} 运力为负")
            }
        }

        val cargoNorm = normalize(vessels.map { it.cargo })
        val voyageNorm = normalize(vessels.map { it.voyage })

        // 带原序号合成：并列时按原序号升序兜底，保证同一批数据两次排序结果完全一致。
        val indexed = vessels.mapIndexed { index, v ->
            val cn = cargoNorm[index]
            val vn = voyageNorm[index]
            val cargoContrib = scheme.wCargo * cn
            val voyageContrib = scheme.wVoyage * vn
            val score = BargeScore(
                vesselId = v.id,
                rank = 0,
                totalScore = cargoContrib + voyageContrib,
                cargoContrib = cargoContrib,
                voyageContrib = voyageContrib,
                cargoNorm = cn,
                voyageNorm = vn
            )
            index to score
        }

        val ordered = indexed.sortedWith(
            compareByDescending<Pair<Int, BargeScore>> { it.second.totalScore }
                .thenBy { it.first }
        ).map { it.second }

        // 名次从 1 起编；TopK 先钳到 [0, 船队规模]，K 不合法时退化为全量前列不报错。
        val ranked = ordered.mapIndexed { position, score ->
            score.copy(rank = position + 1)
        }
        val k = min(max(topK, 0), ranked.size)
        val topList = ranked.take(k)

        return BargeWeightResult.Success(
            BargeWeightSuccess(scheme = scheme, scores = ranked, topK = topList)
        )
    }

    // 两套方案并排跑一遍：供注记层对比载重优先与均衡方案的名次差异，不互相覆盖。
    fun compareSchemes(vessels: List<BargeVessel>): Map<BargeWeightScheme, BargeWeightResult> {
        val out = HashMap<BargeWeightScheme, BargeWeightResult>()
        for (scheme in BargeWeightScheme.values()) {
            out[scheme] = rank(vessels, scheme, vessels.size)
        }
        return out.toMap()
    }

    // min-max 归一化到 [0,1]：消除载重与航程量纲差异，权重才能直接相加。
    // 全同值时极差为零，归一化结果一律取 0，避免除零；这类船队本就无高下之分。
    private fun normalize(values: List<Double>): List<Double> {
        var min = Double.POSITIVE_INFINITY
        var max = Double.NEGATIVE_INFINITY
        for (v in values) {
            if (v < min) min = v
            if (v > max) max = v
        }
        val span = max - min
        if (span <= NORM_EPS) return values.map { 0.0 }
        return values.map { (it - min) / span }
    }

    // 取榜首船号；成功结果为空时返回 null，由调用方兜底。
    fun winner(success: BargeWeightSuccess): BargeScore? {
        return success.topK.firstOrNull() ?: success.scores.firstOrNull()
    }

    // 单船贡献占比：载重贡献占总分的比例，供堆叠条按比例上色；总分零时取 0。
    fun cargoShare(score: BargeScore): Double {
        if (score.totalScore <= NORM_EPS) return 0.0
        return score.cargoContrib / score.totalScore
    }

    // 一句话描述榜首：方案名加速度分解，供侧栏摘要直接展示。
    fun describe(score: BargeScore, scheme: BargeWeightScheme): String {
        return "船 ${score.vesselId} 居第 ${score.rank} 位（${scheme.label}），总分 %.2f".format(score.totalScore)
    }

    // 单看载重排序：与双权重结果对照，识别高分是否全靠载货量撑起。
    fun rankByCargo(vessels: List<BargeVessel>): List<BargeVessel> {
        return vessels.sortedWith(compareByDescending<BargeVessel> { it.cargo }.thenBy { it.id })
    }

    // 单看航程排序：与双权重结果对照，识别高分是否全靠远航里程撑起。
    fun rankByVoyage(vessels: List<BargeVessel>): List<BargeVessel> {
        return vessels.sortedWith(compareByDescending<BargeVessel> { it.voyage }.thenBy { it.id })
    }

    // 榜首领先幅度：第一名与第二名总分之差，幅度小说明榜首位置不稳。
    fun winnerMargin(success: BargeWeightSuccess): Double {
        if (success.scores.size < 2) return 0.0
        return success.scores[0].totalScore - success.scores[1].totalScore
    }

    // 单船载重贡献占总分比例：与 Stats 层口径一致，供船卡直接展示贡献来源。
    fun contributionRatio(score: BargeScore): Double {
        if (score.totalScore <= NORM_EPS) return 0.0
        return score.cargoContrib / score.totalScore
    }

    // 同分并列组大小：总分与榜首相同的船数，并列多说明这批运力区分度不足。
    fun tieGroupSize(success: BargeWeightSuccess): Int {
        if (success.scores.isEmpty()) return 0
        val top = success.scores.first().totalScore
        var count = 0
        for (score in success.scores) {
            if (kotlin.math.abs(score.totalScore - top) <= NORM_EPS) count += 1
        }
        return count
    }

    // 得分百分位：该船总分在全船队中的相对位置，0 为最低、1 为最高。
    fun scorePercentile(score: BargeScore, all: List<BargeScore>): Double {
        if (all.size <= 1) return 0.0
        var below = 0
        for (other in all) {
            if (other.totalScore < score.totalScore) below += 1
        }
        return below.toDouble() / (all.size - 1)
    }

    // 权重方案自检：两套权重和都应为 1，配置被改坏时回退均衡方案。
    fun schemeIsBalanced(scheme: BargeWeightScheme): Boolean {
        return kotlin.math.abs(scheme.wCargo + scheme.wVoyage - 1.0) <= NORM_EPS
    }

    companion object {
        // 归一化极差阈值：小于该值视为全同值，规避浮点噪声造成除零。
        private const val NORM_EPS = 1e-12
    }
}
