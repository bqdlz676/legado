package io.legado.app.core.a2.bleed2

/**
 * 一层晕染。
 *
 * @param alpha 混合系数；越界钳到 0..1
 * @param weight 该层贡献的归一化标量色值
 */
data class BleedLayer(val alpha: Double, val weight: Double)

/**
 * 多层合成结果。
 *
 * @param blended 逐层 over 合成后的标量结果
 * @param layersApplied 实际参与合成的层数
 * @param transparent 全透明被跳过的层数
 * @param clamped alpha 越界被钳制的层数
 */
data class StackResult(
    val blended: Double,
    val layersApplied: Int,
    val transparent: Int,
    val clamped: Int,
)

/**
 * 多层晕染按 alpha 逐层合成。
 *
 * 为什么透明层直接跳过而不是叠 0：全透明层对结果无贡献，计入 applied 会把
 * 「实际压上去的层数」冲淡；跳过并单列 transparent 计数，上层对账时能分清
 * 是层薄还是层多。
 */
object Stack {

    /** 按给定顺序逐层 over 合成；alpha 越界钳制留痕，非有限兜底为全透明。 */
    fun compose(layers: List<BleedLayer>): StackResult {
        var out = 0.0
        var applied = 0
        var transparent = 0
        var clamped = 0
        for (layer in layers) {
            val raw = layer.alpha
            val outOfRange = !raw.isFinite() || raw < 0.0 || raw > 1.0
            if (outOfRange) clamped++
            val alpha = if (!raw.isFinite()) 0.0 else raw.coerceIn(0.0, 1.0)
            if (alpha <= 0.0) {
                transparent++
                continue
            }
            out = alpha * layer.weight + (1.0 - alpha) * out
            applied++
        }
        return StackResult(
            blended = out,
            layersApplied = applied,
            transparent = transparent,
            clamped = clamped,
        )
    }
}
