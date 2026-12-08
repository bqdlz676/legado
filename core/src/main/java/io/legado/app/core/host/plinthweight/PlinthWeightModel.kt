package io.legado.app.core.host.plinthweight

/**
 * 础·承重权重模型：按跨度或荷载两套口径加权，排序并输出 TopK 与贡献分解。
 *
 * 口径：跨度与荷载都必须非负且非 NaN；两套权重口径可切换。
 * 本文件只声明形状，加权与排序在 Host 内完成。
 */

/**
 * 待加权构件。
 *
 * @property span 构件跨度（米），跨越大则挠曲与支座反力随之增大。
 * @property load 上部传来荷载（千牛），荷载大则础石承压要求高。
 */
data class WeightSample(
    val span: Double,
    val load: Double,
)

/** 权重口径：按跨度 / 按荷载。 */
enum class WeightScheme {
    BY_SPAN,
    BY_LOAD,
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

    /** 结果可用，但全零权重或请求的 K 超过构件数，需提示。 */
    data class Degraded(val model: WeightModel, val reason: String) : WeightState()

    /** 输入缺项（构件列表为空），附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : WeightState()

    /** 输入非法（跨度 / 荷载 NaN、负数、K 非法），拒收并定位下标。 */
    data class Failed(val reason: String, val index: Int, val nowMs: Long) : WeightState()
}
