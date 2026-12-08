package io.legado.app.core.host.scrimshawweight

/**
 * 双权重排序汇总 Stats。
 * 只消费 Host 结果，空结果返回零值快照，不抛异常。
 */
class ScrimshawWeightStats {

    /**
     * 汇总一批名次结果。
     * 贡献合计只在有效名次上累加：失败结果列表为空，混入会把合计压成假零。
     */
    fun summarize(result: ScrimshawWeightResult): ScrimshawWeightSummary {
        if (!result.isValid) {
            return ScrimshawWeightSummary(0, 0, 0.0, "", 0.0, 0.0, 0, 0)
        }
        val ranks = result.ranks
        val avgScore = if (ranks.isEmpty()) 0.0 else ranks.map { it.score }.average()
        val topId = ranks.firstOrNull()?.id ?: ""
        val areaShareTotal = ranks.sumOf { it.areaShare }
        val hourShareTotal = ranks.sumOf { it.hourShare }
        val areaDriven = ranks.count { it.driver == "面积" }
        val hourDriven = ranks.size - areaDriven
        return ScrimshawWeightSummary(
            total = ranks.size,
            validCount = ranks.size,
            avgScore = avgScore,
            topId = topId,
            areaShareTotal = areaShareTotal,
            hourShareTotal = hourShareTotal,
            areaDrivenCount = areaDriven,
            hourDrivenCount = hourDriven
        )
    }

    /** 两种方案榜首对照：输入同一批件在两套方案下的结果，看优先级是否翻转。 */
    fun compareTop(
        balanced: ScrimshawWeightResult,
        finePriority: ScrimshawWeightResult
    ): Map<String, String> {
        return mapOf<String, String>(
            "balancedTop" to (balanced.ranks.firstOrNull()?.id ?: ""),
            "fineTop" to (finePriority.ranks.firstOrNull()?.id ?: ""),
            "flipped" to (balanced.ranks.firstOrNull()?.id != finePriority.ranks.firstOrNull()?.id).toString()
        )
    }

    /** 面积段贡献最高的件下标（名次列表内）；空列表回 -1。 */
    fun mostAreaDrivenIndex(result: ScrimshawWeightResult): Int {
        var best = -1
        var bestShare = -1.0
        result.ranks.forEachIndexed { index, r ->
            if (r.areaShare > bestShare) {
                bestShare = r.areaShare
                best = index
            }
        }
        return best
    }

    /** 工时段贡献最高的件下标；空列表回 -1。 */
    fun mostHourDrivenIndex(result: ScrimshawWeightResult): Int {
        var best = -1
        var bestShare = -1.0
        result.ranks.forEachIndexed { index, r ->
            if (r.hourShare > bestShare) {
                bestShare = r.hourShare
                best = index
            }
        }
        return best
    }

    /** 面积驱动件清单：刻面大小是主要评分来源的雕件，适合优先排大面活。 */
    fun areaDrivenRanks(result: ScrimshawWeightResult): List<ScrimshawRank> {
        return result.ranks.filter { it.driver == "面积" }
    }

    /** 工时驱动件清单：费工细活集中在这里，排活时预留工时。 */
    fun hourDrivenRanks(result: ScrimshawWeightResult): List<ScrimshawRank> {
        return result.ranks.filter { it.driver == "工时" }
    }

    /** TopK 名单回链：只取 id，供排活清单直接展示。 */
    fun topIds(result: ScrimshawWeightResult): List<String> {
        return result.topK.map { it.id }
    }

    /** TopK 综合分合计：看头部几件吃掉多少优先级权重；空结果回零。 */
    fun topKScoreSum(result: ScrimshawWeightResult): Double {
        return result.topK.sumOf { it.score }
    }

    /** 两套方案下每件名次差：正数表示精细优先方案中名次后移，零表示位次未动。 */
    fun rankMovement(
        balanced: ScrimshawWeightResult,
        finePriority: ScrimshawWeightResult
    ): Map<String, Int> {
        val fineIndex = finePriority.ranks.withIndex().associate { it.value.id to it.index }
        val movement = HashMap<String, Int>()
        balanced.ranks.forEachIndexed { index, rank ->
            val other = fineIndex[rank.id] ?: index
            movement[rank.id] = other - index
        }
        return movement
    }

    /** 平均两段贡献占比：整批更偏面积评分还是偏工时评分；空结果回零。 */
    fun averageShares(result: ScrimshawWeightResult): Pair<Double, Double> {
        if (result.ranks.isEmpty()) {
            return 0.0 to 0.0
        }
        val avgArea = result.ranks.map { it.areaShare }.average()
        val avgHour = result.ranks.map { it.hourShare }.average()
        return avgArea to avgHour
    }

    /** 平均分差额：精细优先方案相对均衡方案的均分变化，正值说明细活被抬分。 */
    fun avgScoreDelta(finePriority: ScrimshawWeightResult, balanced: ScrimshawWeightResult): Double {
        val a = summarize(finePriority).avgScore
        val b = summarize(balanced).avgScore
        return a - b
    }
}
