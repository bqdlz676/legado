package io.legado.app.core.host.fiberwashweight

/**
 * 双权重排序模型：按单张定量与叩解度双权重给纸样打分排序，输出 TopK 与逐条贡献分解，纯 JVM 纯整数。
 *
 * 为什么先归一化再加权：定量（克重）与叩解度量纲不同，直接加权会被数值大的一项带偏；
 * 两项各自除以本组最大值折到千分率，再按方案权重合并，两套权重只改系数不改口径。
 */

/** 权重方案：BALANCED 定量叩解各半；GRAMMAGE_FIRST 定量优先。 */
enum class WeightScheme {
    BALANCED,
    GRAMMAGE_FIRST,
}

/**
 * 方案系数视图：一段一条，供壳层展示当前权重配比，不参与打分计算。
 *
 * @property scheme 方案枚举。
 * @property wQ 定量段系数。
 * @property wB 叩解段系数。
 * @property label 方案名（均衡 / 定量优先）。
 */
data class SchemeWeights(
    val scheme: WeightScheme,
    val wQ: Int,
    val wB: Int,
    val label: String,
)

/** 方案系数静态表：与 Host 的 weightsOf 同口径，改系数必须两处一起改。 */
object WeightSchemeTable {

    /** 两套方案序列，均衡在前、定量优先在后。 */
    val list: List<SchemeWeights> = listOf(
        SchemeWeights(WeightScheme.BALANCED, 5, 5, "均衡"),
        SchemeWeights(WeightScheme.GRAMMAGE_FIRST, 7, 3, "定量优先"),
    )

    /** 按方案取系数；枚举封闭，不会落到空分支。 */
    fun of(scheme: WeightScheme): SchemeWeights = list.first { it.scheme == scheme }
}

/** 排序归因：READY 正常出榜；EMPTY_LIST 样表为空；INVALID 入参非法。 */
enum class WeightReason {
    READY,
    EMPTY_LIST,
    INVALID,
}

/**
 * 纸样输入：定量（克/平方米）与叩解度均为非负整数，样号供排序兜底与展示。
 *
 * @property sampleId 样号；空串视为非法入参。
 * @property grammage 单张定量。
 * @property beating 叩解度。
 */
data class FiberSample(
    val sampleId: String,
    val grammage: Int,
    val beating: Int,
)

/**
 * 榜单条目：总分与两段贡献分解同口径千分率。
 *
 * @property sampleId 样号。
 * @property score 总分 = 定量段贡献 + 叩解段贡献。
 * @property grammageShare 定量段贡献千分率。
 * @property beatingShare 叩解段贡献千分率。
 * @property rank 名次（从 1 起）。
 */
data class RankEntry(
    val sampleId: String,
    val score: Int,
    val grammageShare: Int,
    val beatingShare: Int,
    val rank: Int,
)

/**
 * 排序结论（禁 null 兜底；空榜条目表为空列表而非 null）。
 *
 * @property reason 归因。
 * @property messageKey 文案键。
 * @property resolved 是否正常出榜。
 * @property scheme 本次采用的权重方案。
 * @property schemeLabel 方案名（均衡 / 定量优先）。
 * @property totalCount 入榜样数。
 * @property topK 实际截取条数。
 * @property entries 榜单条目（按总分降序、样号升序兜底）。
 * @property maxGrammage 本组定量最大值（归一化基准）。
 * @property maxBeating 本组叩解度最大值（归一化基准）。
 * @property weightQ 本次定量段系数。
 * @property weightB 本次叩解段系数。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val resolved: Boolean,
    val scheme: WeightScheme,
    val schemeLabel: String,
    val totalCount: Int,
    val topK: Int,
    val entries: List<RankEntry>,
    val maxGrammage: Int,
    val maxBeating: Int,
    val weightQ: Int,
    val weightB: Int,
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [FiberwashweightHost]。 */
sealed interface WeightEvent {

    /** 按样表、截取条数与方案出榜；空表落 Empty，负值/空样号/条数非法落 Failed。 */
    data class Rank(
        val samples: List<FiberSample>,
        val topK: Int,
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空榜单结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：与归因一一对应，便于观测打点。 */
enum class WeightMark {
    READY,
    EMPTY_LIST,
    INVALID,
}

/** 宿主显式三态：Ready 出榜；Empty 空表；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
