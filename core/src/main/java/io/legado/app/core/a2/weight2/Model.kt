package io.legado.app.core.a2.weight2

/**
 * weight2 辅助件：归一模式、单权重回执、三态标记。
 *
 * 本包自声明三态，不跨包引用；与既有 complete2/ScoreWeights、rank2/BoostChannel 等权重结构并存作对照。
 */

/** 归一模式：和归一 / 最大归一 / 软最大。 */
enum class Weight2Mode2 { SUM, MAX, SOFTMAX }

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 权重非负、和与最大均可收口，SUM / MAX 归一正常。
 * - [ASSUMED] 推定态：入参为空序列，无权重集可归一，回执空。
 * - [CLAMPED] 钳制态：软最大在取指数前做最大值平移收口（数值钳制，防 exp 上溢）。
 * - [INVALID] 非法态：任一权重为负；或全部权重为零（和与最大皆 0，归一不可除）。
 */
enum class Weight2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单条权重回执。
 *
 * @param label 权重标签（缺省按位回退 w0、w1……）
 * @param raw 原始权重
 * @param normalized 归一后权重；非法回执内恒为 0.0
 */
data class Weight2Entry2(val label: String, val raw: Double, val normalized: Double)

/**
 * 归一结果回执。
 *
 * @param entries 归一后条目（顺序与入参一致）
 * @param mode 归一模式
 * @param mark 整份三态标记
 * @param rawSum 原始权重之和
 * @param rawMax 原始权重最大值
 */
data class Weight2Result2(
    val entries: List<Weight2Entry2>,
    val mode: Weight2Mode2,
    val mark: Weight2Mark2,
    val rawSum: Double,
    val rawMax: Double,
)
