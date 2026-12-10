package io.legado.app.core.host.sealpatternweight

/**
 * 篆品双权重排序注记：按燃香时长与用粉量两套指标给篆品打分排序。
 * 时长为正向指标（越长越好），粉量为逆向指标（越省越好）；不承接篆刻雕刻口径。
 */

/** 权重方案：两套可切换，权重之和恒为 1，保证综合分落在归一量纲内。 */
enum class WeightScheme(
    val label: String,
    val wMinutes: Double,
    val wPowder: Double
) {
    // 均衡：时长与粉量各占一半，适合日常品香不偏科的场景。
    BALANCED("均衡", 0.5, 0.5),
    // 省粉优先：粉量权重压到 0.7，时长只占 0.3，适合备粉有限、追求出香枚数的场景。
    POWDER_SAVING("省粉优先", 0.3, 0.7);

    companion object {
        // 按名取方案；未知名回落均衡，避免上层枚举拼写差异导致空值。
        fun fromName(name: String): WeightScheme =
            entries.firstOrNull { it.label == name || it.name == name } ?: BALANCED
    }
}

/** 候选篆品：minutes 为预估燃香分钟数，grams 为单篆用粉克数。 */
data class WeightItem(
    val id: String,
    val name: String,
    val minutes: Double,
    val grams: Double
)

/** 排序后条目：score 为综合分，两段占比为该指标对总分的贡献分解。 */
data class WeightRanked(
    val rank: Int,
    val id: String,
    val name: String,
    val minutes: Double,
    val grams: Double,
    val score: Double,
    val minutesShare: Double,
    val powderShare: Double
)

/** 排序结果：全量 ranked 与 TopK 分开存放，上层既要榜首要明细分解时各取所需。 */
data class WeightResult(
    val scheme: WeightScheme,
    val ranked: List<WeightRanked>,
    val topK: List<WeightRanked>,
    val totalItems: Int,
    val note: String
)

/** 归一化纯函数：区间压缩到 0–1，全列表同值时回退 0.5，禁除零。 */
object WeightMath {

    // 综合分趋近零时占比分解的兜底值：分子分母同时趋零无法区分贡献，记 0.5 各担一半。
    private const val SCORE_EPS = 1e-12

    /** 正向归一：(v-min)/(max-min)；max==min 时全部记 0.5，避免除零与全零排序。 */
    fun normalizeHigh(v: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return 0.5
        return (v - min) / (max - min)
    }

    /** 逆向归一：(max-v)/(max-min)，粉量越省归一值越高；max==min 同样回退 0.5。 */
    fun normalizeLow(v: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return 0.5
        return (max - v) / (max - min)
    }

    /** 综合分：时长归一与粉量逆向归一按方案权重加权；权重和为 1，分量纲一致。 */
    fun scoreOf(minutesNorm: Double, powderNorm: Double, scheme: WeightScheme): Double =
        scheme.wMinutes * minutesNorm + scheme.wPowder * powderNorm

    /** 贡献分解：时长段占比与粉量段占比；总分近零时各记 0.5，杜绝除零。 */
    fun shareOf(
        minutesNorm: Double,
        powderNorm: Double,
        scheme: WeightScheme,
        score: Double
    ): Pair<Double, Double> {
        if (Math.abs(score) <= SCORE_EPS) return 0.5 to 0.5
        val mShare = scheme.wMinutes * minutesNorm / score
        val pShare = scheme.wPowder * powderNorm / score
        return mShare to pShare
    }

    /** 数值有效性：非有限值视为坏数据，Host 侧按最差归一处理并记备注。 */
    fun isFinite(v: Double): Boolean = v.isFinite()

    // 权重和校验：两套方案权重和应为 1，偏离超过 1e-9 视为配置错误。
    fun weightSumValid(scheme: WeightScheme): Boolean =
        Math.abs(scheme.wMinutes + scheme.wPowder - 1.0) <= 1e-9

    // 指标方向注记：时长正向越长越好，粉量逆向越省越好，供界面标注口径。
    const val MINUTES_DIRECTION = "正向：越长越好"
    const val POWDER_DIRECTION = "逆向：越省越好"

    // 名次连续性自检：名次须从 1 开始连续无缺口，空列表视为不连续。
    fun ranksContinuous(ranks: List<Int>): Boolean {
        if (ranks.isEmpty()) return false
        val sorted = ranks.sorted()
        return sorted == (1..sorted.size).toList()
    }
}

/** 评级分档：按综合分阈值把篆品分入优选 / 可用 / 备选，阈值固定便于跨批对照。 */
enum class RankBand(val label: String, val minScore: Double) {
    PREFERRED("优选", 0.66),
    USABLE("可用", 0.33),
    BACKUP("备选", 0.0);

    companion object {
        // 分数从高到低落档：达到优选线归优选，否则达到可用线归可用，其余备选。
        fun of(score: Double): RankBand = when {
            score >= PREFERRED.minScore -> PREFERRED
            score >= USABLE.minScore -> USABLE
            else -> BACKUP
        }
    }
}

/** 分档计数：档名、条数、占全量份额。 */
data class BandCount(
    val band: RankBand,
    val count: Int,
    val share: Double
)
