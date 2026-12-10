package io.legado.app.core.host.raincapeweight

/**
 * 双权重笠品排序（raincapeweight）数据模型。
 * 排序依据两条线：遮蔽面积越大越好，制作工时越短越好；
 * 两套权重方案可切：均衡（面积/工时各半）与面积优先（面积七、工时三）。
 * 每条结果同时给出总分与两条线的贡献分解，便于回溯排序由哪一项拉动。
 */

/** 权重方案：areaWeight 配面积得分，timeWeight 配工时得分；两者之和恒为 1。 */
enum class WeightScheme(val areaWeight: Double, val timeWeight: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    AREA_FIRST(0.7, 0.3, "面积优先");

    companion object {
        /** 按名取方案；未知名退回均衡，保证调用方永远拿到确定方案。 */
        fun byName(name: String?): WeightScheme {
            return values().firstOrNull { it.name == name } ?: BALANCED
        }
    }
}

/** 待排序笠品：id 标识，area 为遮蔽面积（cm²），hours 为制作工时（h）。 */
data class WeightItem(
    val id: String,
    val area: Double,
    val hours: Double
)

/** 单条得分：含原始值、归一化分项、两条线贡献占比与总分。 */
data class WeightScore(
    val id: String,
    val areaRaw: Double,
    val hoursRaw: Double,
    val areaScore: Double,
    val timeScore: Double,
    val areaShare: Double,
    val timeShare: Double,
    val total: Double
)

/** 排序产物：所用方案、TopK 名单与全量得分表，顺序均按总分降序。 */
data class WeightRanking(
    val schemeLabel: String,
    val schemeName: String,
    val topK: List<WeightScore>,
    val all: List<WeightScore>,
    val invalidCount: Int
)

/** 面积门槛筛选产物：门槛值、留下条数与淘汰条数，供先筛后排的流程留痕。 */
data class WeightFilterResult(
    val minArea: Double,
    val kept: Int,
    val dropped: Int
)

/** 两方案对照产物：名次发生变动的笠品数、榜首是否一致，供判断排序对权重的敏感度。 */
data class SchemeComparison(
    val balancedTop: String,
    val areaFirstTop: String,
    val rankFlips: Int,
    val topStable: Boolean
)

/** 归一化与权重计算的纯函数集合，Host 与 Stats 共用同一口径。 */
object WeightMath {

    /**
     * 面积归一化：min-max 压到 [0,1]。
     * 若全样本面积相同（极差为 0），取中性 0.5：不奖不罚，避免除零，也避免同值被压成 0。
     */
    fun normalizeArea(value: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) {
            return 0.5
        }
        return (value - min) / (max - min)
    }

    /**
     * 工时归一化后反向：工时越短越好，故 timeScore = 1 - 归一化工时。
     * 极差为 0 时同样取中性 0.5，口径与面积一致。
     */
    fun normalizeTime(hours: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) {
            return 0.5
        }
        val norm = (hours - min) / (max - min)
        return 1.0 - norm
    }

    /** 加权总分：面积线与工时线按方案权重合成。 */
    fun total(areaScore: Double, timeScore: Double, scheme: WeightScheme): Double {
        return scheme.areaWeight * areaScore + scheme.timeWeight * timeScore
    }

    /**
     * 贡献分解：面积段占比 = 面积加权项 / 总分，工时段占比 = 工时加权项 / 总分。
     * 总分接近 0 时（两条线都垫底）占比各取 0.5，避免除零；两项占比之和恒为 1。
     */
    fun shares(areaScore: Double, timeScore: Double, scheme: WeightScheme): Pair<Double, Double> {
        val areaPart = scheme.areaWeight * areaScore
        val timePart = scheme.timeWeight * timeScore
        val sum = areaPart + timePart
        if (sum <= 0.0) {
            return 0.5 to 0.5
        }
        return (areaPart / sum) to (timePart / sum)
    }
}
