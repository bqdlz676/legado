package io.legado.app.core.host.chimeframeform

/**
 * 架形批量汇总结果（Stats 层）。
 * 为什么单独成层：Host 出单条快照，Stats 只做聚合，
 * 汇总口径集中在一处，避免各调用方各算一遍均值导致口径漂移。
 */
data class ChimeframeFormStats(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val avgSpacingMm: Double,
    val minStiffness: Double,
    val maxStiffness: Double,
    val avgUtilization: Double,
    val errorsByCode: Map<Int, Int>
) {
    /** 空批次占位：全零与空表，字段不出现可空值。 */
    companion object {
        val EMPTY: ChimeframeFormStats = ChimeframeFormStats(
            total = 0,
            validCount = 0,
            errorCount = 0,
            avgSpacingMm = 0.0,
            minStiffness = 0.0,
            maxStiffness = 0.0,
            avgUtilization = 0.0,
            errorsByCode = emptyMap()
        )
    }
}

/**
 * 汇总计算器：输入一批快照，输出一份聚合结果。
 * 聚合只取有效快照参与均值与极值；错误快照只按错误码计数。
 */
class ChimeframeFormStatsSummarizer {

    fun summarize(models: List<ChimeframeFormModel>): ChimeframeFormStats {
        if (models.isEmpty()) {
            return ChimeframeFormStats.EMPTY
        }
        val valid = models.filter { it.isValid }
        val errors = models.filter { !it.isValid }
        val errorsByCode = errors.groupingBy { it.errorCode }.eachCount()

        if (valid.isEmpty()) {
            return ChimeframeFormStats(
                total = models.size,
                validCount = 0,
                errorCount = errors.size,
                avgSpacingMm = 0.0,
                minStiffness = 0.0,
                maxStiffness = 0.0,
                avgUtilization = 0.0,
                errorsByCode = errorsByCode
            )
        }

        val avgSpacing = valid.map { it.perBellSpacingMm }.average()
        val avgUtil = valid.map { it.hangerFaceUtilization }.average()
        val stiffnesses = valid.map { it.frameStiffness }
        return ChimeframeFormStats(
            total = models.size,
            validCount = valid.size,
            errorCount = errors.size,
            avgSpacingMm = avgSpacing,
            minStiffness = stiffnesses.minOrNull() ?: 0.0,
            maxStiffness = stiffnesses.maxOrNull() ?: 0.0,
            avgUtilization = avgUtil,
            errorsByCode = errorsByCode
        )
    }

    /**
     * 错误占比：错误条数 / 总条数；空批次返回 0，不除零。
     * 为什么单独暴露：展示层常按占比标红，口径固定在此处。
     */
    fun errorRatio(stats: ChimeframeFormStats): Double {
        if (stats.total == 0) {
            return 0.0
        }
        return stats.errorCount.toDouble() / stats.total
    }

    /** 有效批次的利用率松紧评语：低于 0.4 偏疏，高于 0.85 偏密，中间为适悬。 */
    fun utilizationComment(stats: ChimeframeFormStats): String = when {
        stats.validCount == 0 -> "无有效快照"
        stats.avgUtilization < 0.4 -> "悬挂面偏疏，尚有留悬余地"
        stats.avgUtilization > 0.85 -> "悬挂面偏密，需防枚枚相摩"
        else -> "悬挂面适中"
    }

    /** 刚度极差：最大刚度减最小刚度；无有效快照返回 0。 */
    fun stiffnessRange(stats: ChimeframeFormStats): Double {
        if (stats.validCount == 0) {
            return 0.0
        }
        return stats.maxStiffness - stats.minStiffness
    }

    /** 批次是否均衡：刚度极差不超过 0.4 视为架体之间刚度接近。 */
    fun isBalanced(stats: ChimeframeFormStats): Boolean {
        if (stats.validCount == 0) {
            return false
        }
        return stiffnessRange(stats) <= 0.4
    }

    /** 出现过的错误码集合；空批次返回空集，便于注记层列出问题类型。 */
    fun errorCodeSet(stats: ChimeframeFormStats): Set<Int> = stats.errorsByCode.keys

    /** 错误批次中占比最高的错误码；无错误返回 0。 */
    fun dominantErrorCode(stats: ChimeframeFormStats): Int {
        if (stats.errorsByCode.isEmpty()) {
            return 0
        }
        return stats.errorsByCode.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .first().key
    }
}
