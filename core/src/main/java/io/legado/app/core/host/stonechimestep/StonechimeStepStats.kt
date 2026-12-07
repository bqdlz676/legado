package io.legado.app.core.host.stonechimestep

/**
 * 落阶批量分布结果（Stats 层）。
 * 五阶计数按下标 0..4 固定排列，错误条目单独计数，不混入阶名分布。
 */
data class StonechimeStepStats(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val countByOrder: List<Int>,
    val ratioByOrder: List<Double>,
    val errorsByCode: Map<Int, Int>
) {
    companion object {
        /** 空批次占位：五阶计数与比例全零，错误表为空。 */
        val EMPTY: StonechimeStepStats = StonechimeStepStats(
            total = 0,
            validCount = 0,
            errorCount = 0,
            countByOrder = List(StonechimeStep.values().size) { 0 },
            ratioByOrder = List(StonechimeStep.values().size) { 0.0 },
            errorsByCode = emptyMap()
        )
    }
}

/** 落阶分布汇总计算器。 */
class StonechimeStepStatsSummarizer {

    fun summarize(models: List<StonechimeStepModel>): StonechimeStepStats {
        if (models.isEmpty()) {
            return StonechimeStepStats.EMPTY
        }
        val stepSize = StonechimeStep.values().size
        val valid = models.filter { it.isValid }
        val errors = models.filter { !it.isValid }
        val counts = IntArray(stepSize)
        valid.forEach { counts[it.stepOrder] = counts[it.stepOrder] + 1 }
        val countList = counts.toList()
        // 比例以有效条数为分母；无有效条目时比例全零，不除零。
        val ratioList = if (valid.isEmpty()) {
            List(stepSize) { 0.0 }
        } else {
            countList.map { it.toDouble() / valid.size }
        }
        return StonechimeStepStats(
            total = models.size,
            validCount = valid.size,
            errorCount = errors.size,
            countByOrder = countList,
            ratioByOrder = ratioList,
            errorsByCode = errors.groupingBy { it.errorCode }.eachCount()
        )
    }

    /** 最满一阶的序号；空批次返回 -1，不抛异常。 */
    fun dominantOrder(stats: StonechimeStepStats): Int {
        if (stats.validCount == 0) {
            return -1
        }
        return stats.countByOrder.indexOf(stats.countByOrder.maxOrNull() ?: 0)
    }

    /** 五阶是否都有落位：用于判断音列是否成完五声；空批次返回 false。 */
    fun isPentatonicComplete(stats: StonechimeStepStats): Boolean {
        if (stats.validCount == 0) {
            return false
        }
        return stats.countByOrder.all { it > 0 }
    }

    /** 落位最少的阶号；空批次返回 -1，不抛异常。 */
    fun leastOrder(stats: StonechimeStepStats): Int {
        if (stats.validCount == 0) {
            return -1
        }
        return stats.countByOrder.indexOf(stats.countByOrder.minOrNull() ?: 0)
    }

    /** 各阶落位评语：满阶与空缺阶分别标注，供注记层列出音列偏枯之处。 */
    fun orderComment(stats: StonechimeStepStats): String {
        if (stats.validCount == 0) {
            return "无有效落阶"
        }
        val filled = stats.countByOrder.count { it > 0 }
        return "五声中 $filled 阶有落位"
    }

    /** 按阶号取阶名；越界返回空串，与 Host 口径一致。 */
    fun titleOf(order: Int): String = StonechimeStep.byOrder(order)?.title ?: ""
}
