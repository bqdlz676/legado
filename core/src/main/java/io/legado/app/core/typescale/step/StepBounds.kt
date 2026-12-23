package io.legado.app.core.typescale.step

/**
 * 越界回执（不可变）：候选字号落在序列首末档之外时，回到最近的首 / 末档并留痕方向。
 *
 * @property rung 回退后的档位字号；序列非法时为 0。
 * @property index 回退档位下标；非法时为 -1。
 * @property below 候选是否低于最小档（已被抬回首档）。
 * @property above 候选是否高于最大档（已被压回末档）。
 * @property inRange 候选是否本来就在档位覆盖区间内（未发生越界回退）。
 */
data class BoundsResult(
    val rung: Float,
    val index: Int,
    val below: Boolean,
    val above: Boolean,
    val inRange: Boolean,
) {
    companion object {
        val INVALID = BoundsResult(0f, -1, below = false, above = false, inRange = false)
    }
}

/**
 * 越界回到最近档：小于首档回首档，大于末档回末档。
 *
 * 〔规则〕
 *  - 越界只吸附到边界档，不允许产出序列外的字号；这是阅读页字号谱系的硬边界。
 *  - 非法序列（空 / 非递增）一律返回 [BoundsResult.INVALID]，不抛异常。
 *  - 与 [StepAlign] 分工：对齐解决"贴哪一档"，本层解决"出界往哪收"。
 */
object StepBounds {

    fun clamp(scale: StepScale, target: Float): BoundsResult {
        if (!scale.isValid || target.isNaN()) return BoundsResult.INVALID
        return when {
            target < scale.first ->
                BoundsResult(scale.first, 0, below = true, above = false, inRange = false)
            target > scale.last ->
                BoundsResult(scale.last, scale.size - 1, below = false, above = true, inRange = false)
            else -> {
                // 区间内：交对齐层定位具体档，本回执只标未越界
                val hit = StepAlign.align(scale, target)
                BoundsResult(hit.rung, hit.index, below = false, above = false, inRange = true)
            }
        }
    }
}
