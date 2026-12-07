package io.legado.app.core.host.gristflowweight

/**
 * 双权重排序模型：按日磨面量与耗水量双权重给磨坊排序。
 * 口径：磨面量越高越优，耗水量越高越劣；输出 TopK 与逐条贡献分解；两套方案可切。
 * 非法数值在入口清洗为 0，不抛异常，全链路不返回 null。
 */

/** 取值参考界：磨面量与耗水量的常规模型上下限；越界只清洗不删条目，供注记层提示。 */
internal object WeightBound {
    const val FLOUR_MIN = 0.0
    const val FLOUR_MAX = 500.0
    const val WATER_MIN = 0.0
    const val WATER_MAX = 100.0
}

/** 权重方案：均衡各占一半；产量优先抬磨面权重、压耗水权重。 */
enum class Scheme(val flourWeight: Double, val waterWeight: Double, val label: String) {
    Balanced(0.5, 0.5, "均衡"),
    OutputFirst(0.75, 0.25, "产量优先")
}

/** 单指标区间：名称、最小、最大；供注记层画归一化刻度，不改排序公式。 */
data class MetricRange(val label: String, val min: Double, val max: Double)

/** 排序输入：磨坊标识、日磨面量 kg/日、耗水量 m³/日；单位由调用方对齐。 */
data class MillEntry(
    val id: String,
    val flourKg: Double,
    val waterM3: Double
)

/**
 * 单条排序结果：名次从 1 起；分数为加权合成值；
 * 磨面段占比与耗水段占比是贡献分解，两段之和应接近 1。
 */
data class RankedItem(
    val rank: Int,
    val id: String,
    val flourKg: Double,
    val waterM3: Double,
    val score: Double,
    val flourShare: Double,
    val waterShare: Double
)

/** 结果密封类：Ranked 携带榜单与方案；Empty 表示没有可排条目。 */
sealed class WeightResult {
    data class Ranked(val items: List<RankedItem>, val scheme: Scheme, val topK: Int) : WeightResult()
    data class Empty(val note: String) : WeightResult()
}

/** 宿主对外状态：Ready 已出榜；Degraded 条目被清洗过但仍可排；Empty 无输入；Failed 判废。 */
sealed class WeightState {
    object Idle : WeightState()
    data class Ready(val items: List<RankedItem>, val scheme: Scheme) : WeightState()
    data class Degraded(val items: List<RankedItem>, val scheme: Scheme, val cleaned: Int) : WeightState()
    data class Empty(val note: String) : WeightState()
    data class Failed(val reason: String) : WeightState()
}

/** 宿主动作：Ranking 触发排序；Inspect 回看；Reset 回空态。 */
sealed class WeightAction {
    data class Ranking(val entries: List<MillEntry>, val scheme: Scheme, val topK: Int) : WeightAction()
    object Inspect : WeightAction()
    object Reset : WeightAction()
}
