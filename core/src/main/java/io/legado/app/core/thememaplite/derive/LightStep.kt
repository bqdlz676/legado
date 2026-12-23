package io.legado.app.core.thememaplite.derive

/** 明度步进方向：向白抬浅 / 向黑压深；方向决定步长符号。 */
enum class StepDirection { LIGHTEN, DARKEN }

/**
 * 一枚明度阶：层级序号、方向、归一化明度 L∈[0,1]、派生 ARGB。
 *
 * [level] 从 0 起序，与入参阶梯次序一致；[argb] 为该阶实色，alpha 保留基色原值。
 * 不可变纯数据：同阶两次取色逐字段相等，不携带渲染状态。
 */
data class LightStep(
    val level: Int,
    val direction: StepDirection,
    val lightness: Double,
    val argb: Int,
)
