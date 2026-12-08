package io.legado.app.core.host.weftweight

/**
 * 双权重排序注记：按容纬量与实践顺滑度两条线给梭次打分，输出 TopK 与逐条贡献分解。
 * 为什么单独成包：排序是选型决策层，与形制量度、工序分阶、兜底解耦，包间互不 import。
 */

/** 权重方案：均衡档两条线各半；顺滑优先档向手感顺滑倾斜，容纬量只作次权重。 */
enum class WeightScheme(val capacityWeight: Double, val smoothWeight: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    SMOOTH_FIRST(0.35, 0.65, "顺滑优先")
}

/** 排序错误码：空表、非法数值、零基准、K 非法分别成码，不抛异常。 */
enum class WeightErrorCode {
    OK,
    ERR_EMPTY,
    ERR_NAN,
    ERR_NEGATIVE,
    ERR_ZERO_SCALE,
    ERR_BAD_K
}

/** 待排序梭次：容纬量与顺滑度均为无量纲打分，宿主负责把原始量度折算到 0 以上。 */
data class WeftCandidate(
    val id: String,
    val capacity: Double,
    val smoothness: Double
)

/** 排序后的单条记录：含两段归一化得分、两段贡献占比、总分与名次。 */
data class RankedCandidate(
    val id: String,
    val capacity: Double,
    val smoothness: Double,
    val capacityScore: Double,
    val smoothnessScore: Double,
    val capacityShare: Double,
    val smoothnessShare: Double,
    val totalScore: Double,
    val rank: Int
)

/** 排序结果：所用方案与权重、归一化基准、全量排名、TopK 截取。 */
data class WeftWeightResult(
    val scheme: WeightScheme,
    val capacityWeight: Double,
    val smoothWeight: Double,
    val maxCapacity: Double,
    val maxSmoothness: Double,
    val ranking: List<RankedCandidate>,
    val topK: List<RankedCandidate>
)

/** 边界四态：Ready 出排名，Degraded 参数有保留仍出部分结果，Empty 无候选，Failed 带错误码。 */
sealed interface WeftWeightState {
    data class Ready(val result: WeftWeightResult) : WeftWeightState
    data class Degraded(val reason: String, val result: WeftWeightResult?) : WeftWeightState
    object Empty : WeftWeightState
    data class Failed(val code: WeightErrorCode, val reason: String) : WeftWeightState
}

/** 纯计算层：校验、归一化、加权、分解、截断都在此完成，不碰宿主状态。 */
object WeftWeightMath {

    /** 校验候选表：空表单列一码；逐条查有限性与非负；任一不过返回对应错误码。 */
    fun validate(candidates: List<WeftCandidate>): WeightErrorCode {
        if (candidates.isEmpty()) return WeightErrorCode.ERR_EMPTY
        for (c in candidates) {
            if (!c.capacity.isFinite() || !c.smoothness.isFinite()) return WeightErrorCode.ERR_NAN
            if (c.capacity < 0.0 || c.smoothness < 0.0) return WeightErrorCode.ERR_NEGATIVE
        }
        val maxCapacity = candidates.maxOf { it.capacity }
        val maxSmooth = candidates.maxOf { it.smoothness }
        if (maxCapacity <= 0.0 || maxSmooth <= 0.0) return WeightErrorCode.ERR_ZERO_SCALE
        return WeightErrorCode.OK
    }

    /**
     * 加权排名：先按表内最大值归一化到 0..1，再按方案权重合成总分。
     * 为什么用表内最大值归一化：两套方案共用同一把相对尺子，方案切换只改权重不改基准，
     * 避免换方案后得分尺度漂移导致排名不可比。
     */
    fun rank(candidates: List<WeftCandidate>, scheme: WeightScheme, topK: Int): WeftWeightResult {
        val maxCapacity = candidates.maxOf { it.capacity }
        val maxSmooth = candidates.maxOf { it.smoothness }
        val scored = candidates.map { c ->
            val cScore = c.capacity / maxCapacity
            val sScore = c.smoothness / maxSmooth
            val capacityPart = scheme.capacityWeight * cScore
            val smoothPart = scheme.smoothWeight * sScore
            val total = capacityPart + smoothPart
            // 贡献占比 = 该段加权贡献 ÷ 总分；总分非正时两段都记零，避免除零。
            val capacityShare = if (total > 0.0) capacityPart / total else 0.0
            val smoothShare = if (total > 0.0) smoothPart / total else 0.0
            RankedCandidate(
                id = c.id,
                capacity = c.capacity,
                smoothness = c.smoothness,
                capacityScore = cScore,
                smoothnessScore = sScore,
                capacityShare = capacityShare,
                smoothnessShare = smoothShare,
                totalScore = total,
                rank = 0
            )
        }
        // 总分降序；同分按 id 字典序兜底，保证同表重复排序结果稳定（幂等）。
        val sorted = scored.sortedWith(
            compareByDescending<RankedCandidate> { it.totalScore }.thenBy { it.id }
        )
        val numbered = sorted.mapIndexed { index, item -> item.copy(rank = index + 1) }
        val k = topK.coerceIn(0, numbered.size)
        return WeftWeightResult(
            scheme = scheme,
            capacityWeight = scheme.capacityWeight,
            smoothWeight = scheme.smoothWeight,
            maxCapacity = maxCapacity,
            maxSmoothness = maxSmooth,
            ranking = numbered,
            topK = numbered.take(k)
        )
    }

    /** 失败原因文案：写进 Failed 态，便于回看是哪一类输入让排序无法进行。 */
    fun describeFailure(code: WeightErrorCode): String = when (code) {
        WeightErrorCode.OK -> "参数合法"
        WeightErrorCode.ERR_EMPTY -> "候选表为空，无可排序梭次"
        WeightErrorCode.ERR_NAN -> "候选含 NaN 或无穷值"
        WeightErrorCode.ERR_NEGATIVE -> "容纬量或顺滑度为负，打分只接受非负"
        WeightErrorCode.ERR_ZERO_SCALE -> "表内最大打分不大于零，归一化无基准"
        WeightErrorCode.ERR_BAD_K -> "TopK 截取数非法"
    }

    /** 单条贡献分解文案：两段占比加总分，供选型记录逐条引用。 */
    fun explain(item: RankedCandidate): List<String> = listOf(
        String.format("容纬段占比 %.2f", item.capacityShare),
        String.format("顺滑段占比 %.2f", item.smoothnessShare),
        String.format("总分 %.4f", item.totalScore)
    )

    /** 方案权重透传：返回容纬权重与顺滑权重，便于界面展示当前口径。 */
    fun weights(scheme: WeightScheme): Pair<Double, Double> =
        scheme.capacityWeight to scheme.smoothWeight

    /** 全部可选方案：供方案切换表逐项列出。 */
    fun schemeList(): List<WeightScheme> = WeightScheme.values().toList()

    /** 方案标签清单：与枚举顺序一致，便于界面单选渲染。 */
    fun schemeLabels(): List<String> = schemeList().map { it.label }

    /** 两条记录总分差：正数表示前者领先，供名次接近时判断差距大小。 */
    fun scoreGap(a: RankedCandidate, b: RankedCandidate): Double = a.totalScore - b.totalScore

    /** 方案描述：权重口径写成一句可读文案，写进选型注记时引用。 */
    fun describeScheme(scheme: WeightScheme): String =
        String.format(
            "${scheme.label}：容纬权重 %.2f，顺滑权重 %.2f",
            scheme.capacityWeight,
            scheme.smoothWeight
        )

    /** 结果概览：方案口径加榜首名单，供工艺记录汇总引用。 */
    fun explainResult(result: WeftWeightResult): List<String> {
        val lines = mutableListOf(describeScheme(result.scheme))
        for (item in result.topK) {
            lines.add(String.format("第 ${item.rank} 名 ${item.id}，总分 %.4f", item.totalScore))
        }
        return lines
    }

    /** 候选表规模：排序前展示待选数量，空表由宿主走 Empty 态。 */
    fun candidateCount(candidates: List<WeftCandidate>): Int = candidates.size

    /** 榜首记录：TopK 为空时返回 null，由宿主按空口径兜底。 */
    fun firstOf(result: WeftWeightResult): RankedCandidate? = result.topK.firstOrNull()

    /** 按 id 查排名记录：找不到返回 null，调用方自行判空分支。 */
    fun findById(result: WeftWeightResult, id: String): RankedCandidate? =
        result.ranking.firstOrNull { it.id == id }

    /** 名次 id 清单：按排名顺序输出，供界面名次列直接渲染。 */
    fun rankIds(result: WeftWeightResult): List<String> = result.ranking.map { it.id }

    /** 平均总分：表内所有记录总分的均值，空表返回零，避免除零。 */
    fun averageScore(result: WeftWeightResult): Double {
        if (result.ranking.isEmpty()) return 0.0
        val sum = result.ranking.sumOf { it.totalScore }
        return sum / result.ranking.size
    }
}
