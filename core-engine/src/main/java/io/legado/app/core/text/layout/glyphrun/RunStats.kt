package io.legado.app.core.text.layout.glyphrun

/**
 * 指令流统计：指令数、各 kind 计数与占比（实数）、平均取整偏差、校验问题数。
 *
 * 〔口径〕
 *  - 占比 = 该 kind 指令数 / 指令总数；空流记 0，不除零。
 *  - 平均取整偏差 = 取整偏差累计 / 指令数；偏差是有符号量，先不取绝对值，
 *    同号累计才看得出整行被推向哪一侧。
 *  - 问题数直接取校验结果清单长度；本层不复核问题定性，只做快照汇总。
 */
data class RunStats(
    val runCount: Int,
    val countsByKind: Map<GlyphKind, Int>,
    val ratioByKind: Map<GlyphKind, Float>,
    val averageRoundingDeviation: Float,
    val issueCount: Int,
) {

    companion object {

        /**
         * 由指令流、取整偏差累计、校验结果汇总；纯快照，不改入参。
         */
        fun of(
            runs: GlyphRunList,
            roundingDeviation: Float,
            validation: ValidationResult,
        ): RunStats {
            val counts = runs.countByKind()
            val total = runs.size
            val ratios = counts.mapValues { (_, count) ->
                if (total == 0) 0f else count.toFloat() / total
            }
            val average = if (total == 0) 0f else roundingDeviation / total
            return RunStats(
                runCount = total,
                countsByKind = counts,
                ratioByKind = ratios,
                averageRoundingDeviation = average,
                issueCount = validation.issues.size,
            )
        }
    }
}
