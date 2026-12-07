package io.legado.app.core.typescale.fit

/**
 * 字号适配裁决（不可变）。
 *
 * 〔口径〕
 *  - [Feasible]：反解字号落在合法域，可直接采用。
 *  - [FallbackMin]：版面过挤、反解值低于最小档，无可行解；回退到最小档并留痕，
 *    阅读页不得为塞下更多字而把字号压到谱系下限以下。
 *  - [Invalid]：输入非法（宽 / 字数 / 系数非正），无字号可出；上层应走空态兜底而非猜值。
 */
sealed class FitVerdict {

    data class Feasible(val size: Float) : FitVerdict()

    data class FallbackMin(val minSize: Float, val solved: Float, val reason: String) : FitVerdict()

    data class Invalid(val reason: String) : FitVerdict()

    companion object {
        const val REASON_NO_SOLUTION: String = "below-min-rung"
        const val REASON_BAD_INPUT: String = "non-positive-input"
    }
}

/**
 * 裁决入口：在反解值与上下限之间判断可行 / 兜底 / 非法。
 *
 * 〔规则〕
 *  - 反解值非正或非数 → [FitVerdict.Invalid]；不补默认字号。
 *  - 反解值低于 [minSize] → [FitVerdict.FallbackMin]，采用 [minRung]（谱系最小档）并记下原始反解值。
 *  - 反解值高于 [maxSize] 时压回上限记为可行；上限夹取的方向留痕由 [FitClamp] 给出。
 */
object FitVerdictDecide {

    fun decide(
        solved: Float,
        minSize: Float,
        maxSize: Float,
        minRung: Float,
    ): FitVerdict {
        if (solved.isNaN() || solved <= 0f) return FitVerdict.Invalid(FitVerdict.REASON_BAD_INPUT)
        if (minSize > 0f && solved < minSize) {
            return FitVerdict.FallbackMin(minRung, solved, FitVerdict.REASON_NO_SOLUTION)
        }
        val hi = if (maxSize > 0f) maxSize else solved
        return FitVerdict.Feasible(solved.coerceAtMost(hi))
    }
}
