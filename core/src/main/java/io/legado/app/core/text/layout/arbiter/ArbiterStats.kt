package io.legado.app.core.text.layout.arbiter

/**
 * 仲裁统计：仲裁次数、让步次数、震荡次数、强制收口次数、平均步数。
 *
 * 〔口径〕平均步数 = 总步数 / 仲裁次数；空样本记 0，不拿空除。
 * 统计只读结果快照，不回写仲裁裁决。
 */
data class ArbiterStats(
    val arbitrationCount: Int,
    val concessionCount: Int,
    val oscillatingCount: Int,
    val forcedCount: Int,
    val averageSteps: Float,
) {

    companion object {

        /** 汇总一组仲裁结果；空列表给全零统计，不抛空指针。 */
        fun summarize(results: List<ArbitrationResult>): ArbiterStats {
            if (results.isEmpty()) {
                return ArbiterStats(0, 0, 0, 0, 0f)
            }
            var concessions = 0
            var oscillating = 0
            var forced = 0
            var totalSteps = 0
            for (result in results) {
                concessions += result.conceded.size
                totalSteps += result.steps
                when (result.status) {
                    ArbitrationStatus.OSCILLATING -> oscillating += 1
                    ArbitrationStatus.FORCED -> forced += 1
                    ArbitrationStatus.CONVERGED -> Unit
                }
            }
            return ArbiterStats(
                arbitrationCount = results.size,
                concessionCount = concessions,
                oscillatingCount = oscillating,
                forcedCount = forced,
                averageSteps = totalSteps.toFloat() / results.size,
            )
        }
    }
}

