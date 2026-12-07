package io.legado.app.core.typescale.step

import kotlin.math.abs

/**
 * 对齐回执（不可变）：把任意候选字号吸附到序列中的某一档。
 *
 * @property index 命中档下标；序列非法时为 -1。
 * @property rung 命中档字号；非法时为 0。
 * @property exact 候选字号与某一档是否完全相等（容差内）。
 * @property tieToLower 与相邻两档等距、按规则取了低档时为 true。
 */
data class AlignResult(
    val index: Int,
    val rung: Float,
    val exact: Boolean,
    val tieToLower: Boolean,
) {
    /** 序列不可用的统一回执；便于调用方零分支判空。 */
    companion object {
        val INVALID = AlignResult(-1, 0f, exact = false, tieToLower = false)
    }
}

/**
 * 档位取整对齐：候选字号 → 最近档。
 *
 * 〔规则〕
 *  - 最近距离命中；与相邻两档等距时取低档（向下吸附），避免翻档时在两档间来回跳。
 *  - 本层只做"对齐到已有档"，不把越界候选压回首末档；压回归 [StepBounds]。
 *  - 浮点容差：候选与档位之差在 [StepScale.DEDUPE_EPS] 内记为 [AlignResult.exact]。
 */
object StepAlign {

    fun align(scale: StepScale, target: Float): AlignResult {
        if (!scale.isValid || target.isNaN() || target <= 0f) return AlignResult.INVALID
        val idx = scale.nearestIndex(target)
        if (idx < 0) return AlignResult.INVALID

        // 并列判定：左右邻档与目标距离相等时取低（下标较小者），nearestIndex 已默认保低，这里留痕
        var tie = false
        if (idx > 0 && idx < scale.size - 1) {
            val leftGap = abs(scale.at(idx - 1) - target)
            val rightGap = abs(scale.at(idx + 1) - target)
            tie = abs(leftGap - rightGap) <= StepScale.DEDUPE_EPS
        }
        val rung = scale.at(idx)
        val exact = abs(rung - target) <= StepScale.DEDUPE_EPS
        return AlignResult(idx, rung, exact, tie)
    }
}
