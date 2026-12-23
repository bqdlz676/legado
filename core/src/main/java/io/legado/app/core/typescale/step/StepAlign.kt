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

        val rung = scale.at(idx)
        val chosenGap = abs(rung - target)
        val exact = chosenGap <= StepScale.DEDUPE_EPS
        // 并列判定：命中档与某一相邻邻档到目标等距即记 tie（nearestIndex 已默认保低）；
        // 精确命中不算并列。
        var tie = false
        if (!exact) {
            if (idx > 0 && abs(scale.at(idx - 1) - target) - chosenGap <= StepScale.DEDUPE_EPS) {
                tie = true
            }
            if (idx < scale.size - 1 && abs(scale.at(idx + 1) - target) - chosenGap <= StepScale.DEDUPE_EPS) {
                tie = true
            }
        }
        return AlignResult(idx, rung, exact, tie)
    }
}
