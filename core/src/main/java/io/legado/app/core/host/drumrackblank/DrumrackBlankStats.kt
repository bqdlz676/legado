package io.legado.app.core.host.drumrackblank

/**
 * 兜底批次汇总结果（Stats 层）。
 * 按场景码计数，另给兜底条数与兜底比例；空批次全零，不除零。
 */
data class DrumrackBlankStats(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val fallbackRatio: Double,
    val countByScenario: Map<Int, Int>
) {
    companion object {
        val EMPTY: DrumrackBlankStats = DrumrackBlankStats(
            total = 0,
            fallbackCount = 0,
            normalCount = 0,
            fallbackRatio = 0.0,
            countByScenario = emptyMap()
        )
    }
}

/** 兜底序列汇总计算器。 */
class DrumrackBlankStatsSummarizer {

    /** 汇总一批兜底结果；空批次直接回全零 EMPTY，不走到除零与空集合极值分支。 */
    fun summarize(models: List<DrumrackBlankModel>): DrumrackBlankStats {
        if (models.isEmpty()) {
            return DrumrackBlankStats.EMPTY
        }
        val fallback = models.filter { it.isFallback }
        val normal = models.filter { !it.isFallback }
        val byScenario = models.groupingBy { it.scenarioCode }.eachCount()
        val ratio = if (models.isEmpty()) 0.0 else fallback.size.toDouble() / models.size
        return DrumrackBlankStats(
            total = models.size,
            fallbackCount = fallback.size,
            normalCount = normal.size,
            fallbackRatio = ratio,
            countByScenario = byScenario
        )
    }

    /** 某一场景的条数；未出现记 0，调取方不必再判空映射。 */
    fun countOf(stats: DrumrackBlankStats, scenario: DrumrackBlankScenario): Int =
        stats.countByScenario[scenario.code] ?: 0

    /** 是否存在任一兜底场景：供调度层判断批次质量，无需展开明细表。 */
    fun hasAnyFallback(stats: DrumrackBlankStats): Boolean = stats.fallbackCount > 0

    /**
     * 最严重场景：按兜底条数取最多者；并列时按场景码升序，结果确定。
     * 空批次返回 NORMAL 码，不抛异常。
     */
    fun dominantScenario(stats: DrumrackBlankStats): DrumrackBlankScenario {
        if (stats.total == 0) {
            return DrumrackBlankScenario.NORMAL
        }
        val code = stats.countByScenario.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .first().key
        return DrumrackBlankScenario.byCode(code)
    }

    /** 出现过的场景标签清单：按码升序排列，注记层汇总列出时顺序固定、可复验。 */
    fun scenarioLabels(stats: DrumrackBlankStats): List<String> =
        stats.countByScenario.keys.sorted().map { DrumrackBlankScenario.byCode(it).label }

    /** 批次兜底评语：全正常、有兜底、全兜底三档；档口固定，注记文案不在现场临时拼装。 */
    fun fallbackComment(stats: DrumrackBlankStats): String = when {
        stats.total == 0 -> "无批次记录"
        stats.fallbackCount == 0 -> "全部入参有效"
        stats.fallbackCount == stats.total -> "全部走兜底"
        else -> "存在 ${stats.fallbackCount} 条兜底"
    }

    /**
     * 严重度最高的场景：在出现过的场景中按严重度序号取最大者。
     * 并列时按场景码升序，结果确定；空批次返回 NORMAL。
     */
    fun mostSevereScenario(stats: DrumrackBlankStats): DrumrackBlankScenario {
        if (stats.total == 0) {
            return DrumrackBlankScenario.NORMAL
        }
        return stats.countByScenario.keys
            .map { DrumrackBlankScenario.byCode(it) }
            .sortedWith(
                compareByDescending<DrumrackBlankScenario> { DrumrackBlankSeverity.of(it) }
                    .thenBy { it.code }
            )
            .first()
    }
}
