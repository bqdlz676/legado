package io.legado.app.core.host.orchisweight

/**
 * 兰纹·权重模型：样本加权、排序与贡献分解的数据形状与封闭状态集合。
 *
 * 口径：面积必须非负非 NaN，重复次数必须非负；两套权重口径可切换。
 * 本文件只声明形状，加权与排序在 Host 内完成。
 */

/** 待加权样本：area 为纹样覆盖面积（平方毫米），repeatCount 为重复次数。 */
data class WeightSample(
    val area: Double,
    val repeatCount: Int,
)

/** 权重口径：按面积 / 按重复次数。 */
enum class WeightScheme {
    BY_AREA,
    BY_REPEAT,
}

/** 单条排序结果：rank 从 1 起，share 为占总权重的比例（0..1）。 */
data class WeightEntry(
    val rank: Int,
    val weight: Double,
    val share: Double,
)

/** 权重结果快照：entries 为全量排序，topK 为前 K 条截断。 */
data class WeightModel(
    val scheme: WeightScheme,
    val totalWeight: Double,
    val entries: List<WeightEntry>,
    val topK: List<WeightEntry>,
    val nowMs: Long,
)

/** 四态封闭集合：就绪 / 降级（全零权重或 K 被截断）/ 空态 / 失败。 */
sealed class WeightState {

    /** 加权排序成立，TopK 与贡献分解均已给出。 */
    data class Ready(val model: WeightModel) : WeightState()

    /** 结果可用，但全零权重或请求的 K 超过样本数，需提示。 */
    data class Degraded(val model: WeightModel, val reason: String) : WeightState()

    /** 输入缺项（样本列表为空），附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : WeightState()

    /** 输入非法（面积 NaN / 负数、重复次数负数、K 非法），拒收并定位下标。 */
    data class Failed(val reason: String, val index: Int, val nowMs: Long) : WeightState()
}
