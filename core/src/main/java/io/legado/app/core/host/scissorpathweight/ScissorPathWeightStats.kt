package io.legado.app.core.host.scissorpathweight

/**
 * 排序汇总统计：对一张排序看板做均分、段占比均值与榜首留档。
 * 纯函数聚合，不持有可变状态；空看板返全零汇总，不做除零。
 */

/** 汇总出参：条目总数、平均总分、榜首标识、两段平均占比与方案名。 */
data class WeightSummary(
    // 参与排序的条目总数；空看板为 0。
    val total: Int,
    // 全量条目的平均总分；无条目返 0。
    val avgScore: Double,
    // 榜首条目 id；空看板为空串。
    val topId: String,
    // 花样段平均占比；无条目返 0。
    val avgDensityShare: Double,
    // 纸张段平均占比；与花样段互补。
    val avgPaperShare: Double,
    // 打分所用方案中文名，留档便于复核口径。
    val schemeZh: String
)

/** 排序汇总宿主：重复汇总同一看板结果一致，无随机与缓存。 */
class ScissorPathWeightStats {

    /** 安全比值：分母非正返 0，避免空集合除零；用于均分与占比类统计。 */
    fun safeRatio(part: Double, whole: Int): Double {
        // whole 为 0 时没有可比基准，直接归零而不抛算术异常。
        if (whole <= 0) return 0.0
        return part / whole.toDouble()
    }

    /** 汇总一张排序看板：均分、段占比均值与榜首一次算出。 */
    fun summarize(board: WeightBoard): WeightSummary {
        // 空看板直接返全零；适用条件：上游尚未喂入花样的空态。
        if (board.ranked.isEmpty()) {
            return WeightSummary(0, 0.0, "", 0.0, 0.0, board.scheme.zh)
        }
        // 平均总分：全量总分之和除以条目数；分母非空由上面分支保证。
        val avgScore = board.ranked.map { it.score }.sum() / board.ranked.size
        // 花样段平均占比：逐条花样占比再取均值，反映整批纹样贡献偏重。
        val avgDensityShare = safeRatio(
            board.ranked.map { it.contribution.densityShare }.sum(),
            board.ranked.size
        )
        // 纸张段平均占比：与花样段互补，口径一致。
        val avgPaperShare = safeRatio(
            board.ranked.map { it.contribution.paperShare }.sum(),
            board.ranked.size
        )
        // 榜首取排序列表首条；ranked 已按降序排定，首条即 Top1。
        val topId = board.ranked.firstOrNull()?.id ?: ""
        // 汇总对象一次组装；字段与 WeightSummary 注释一一对应。
        return WeightSummary(
            total = board.ranked.size,
            avgScore = avgScore,
            topId = topId,
            avgDensityShare = avgDensityShare,
            avgPaperShare = avgPaperShare,
            schemeZh = board.scheme.zh
        )
    }

    /** 榜首总分：返回 Top1 的总分；空看板返 0。 */
    fun topScore(board: WeightBoard): Double {
        // 首条即榜首；空表返哨兵零，避免 firstOrNull 解包风险。
        return board.ranked.firstOrNull()?.score ?: 0.0
    }

    /** TopK 平均总分：只在切片内取均值；空切片返 0。 */
    fun topKAverage(board: WeightBoard): Double {
        // 先取 TopK 切片；空切片无均值可言。
        if (board.topK.isEmpty()) return 0.0
        return board.topK.map { it.score }.sum() / board.topK.size
    }

    /**
     * 两方案名次一致性：同位次 id 相同的位置数。
     * 用于比较均衡与密度优先两套方案排序结论的稳定程度。
     */
    fun rankAgreement(first: WeightBoard, second: WeightBoard): Int {
        // 先取两边较短长度，超出部分不参与同位比较。
        val common = minOf(first.ranked.size, second.ranked.size)
        if (common == 0) return 0
        // 逐位次比对 id；相同记一次一致，不比较分值只看名次落点。
        var agree = 0
        for (index in 0 until common) {
            if (first.ranked[index].id == second.ranked[index].id) agree += 1
        }
        return agree
    }

    /** 榜首是否互换：两看板 Top1 id 不同则为 true；任一空看板返 false。 */
    fun topSwapped(first: WeightBoard, second: WeightBoard): Boolean {
        // 空看板无榜首可换；两边都有榜首才比较 id。
        if (first.ranked.isEmpty() || second.ranked.isEmpty()) return false
        return first.ranked.first().id != second.ranked.first().id
    }

    /** 段贡献总和校验：逐条两段贡献之和应等于总分；返回偏差最大值，供自检核对口径。 */
    fun contributionDeviation(board: WeightBoard): Double {
        // 空看板偏差为零；逐条算 |贡献和 - 总分|，取最大偏差。
        if (board.ranked.isEmpty()) return 0.0
        return board.ranked.maxOf {
            val sum = it.contribution.densityContrib + it.contribution.paperContrib
            kotlin.math.abs(sum - it.score)
        }
    }

    /** 密度倾向：平均花样段占比过半则整批偏纹样饱满；空看板返 false。 */
    fun densityLeaning(board: WeightBoard): Boolean {
        // 复用汇总的平均花样占比；过半即密度倾向，阈值取 0.5 中性线。
        return summarize(board).avgDensityShare > 0.5
    }

    /** 纸张倾向：平均纸张段占比过半则整批偏省纸；与密度倾向互补。 */
    fun paperLeaning(board: WeightBoard): Boolean {
        // 口径与 densityLeaning 对称，取纸张段平均占比。
        return summarize(board).avgPaperShare > 0.5
    }

    /** 总分跨度：榜首总分减榜尾总分；空看板返 0，反映一批条目拉开的差距。 */
    fun scoreSpread(board: WeightBoard): Double {
        // 空看板无跨度；非空取首条与末条总分之差。
        if (board.ranked.isEmpty()) return 0.0
        return board.ranked.first().score - board.ranked.last().score
    }

    /** TopK id 序列出口：供界面只展示前列标识，不暴露全量分解。 */
    fun topKIds(board: WeightBoard): List<String> {
        // 映射 TopK 切片；空切片返空表。
        return board.topK.map { it.id }
    }

    /** 后半批条数：总分低于中位数位置的条目数；用于看长尾分布。 */
    fun lowerHalfCount(board: WeightBoard): Int {
        // 总数折半向下取整；上半批不进长尾计数。
        return board.ranked.size / 2
    }

    /** 榜首领先幅度：榜首总分减第二名总分；不足两条返 0。 */
    fun topLead(board: WeightBoard): Double {
        // 两条以上才有第二名；单条或空表领先幅度记零。
        if (board.ranked.size < 2) return 0.0
        return board.ranked[0].score - board.ranked[1].score
    }

    /** 达线条目数：总分不低于阈值的条目条数；阈值外条目不进计数。 */
    fun countAboveThreshold(board: WeightBoard, threshold: Double): Int {
        // 逐条比对总分；空看板自然为零，不抛异常。
        return board.ranked.count { it.score >= threshold }
    }

    /** 平均原始密度：成功参与排序条目的密度均值；空看板返 0。 */
    fun averageDensity(board: WeightBoard): Double {
        // 密度留档字段直接取均值；NaN 密度在 Host 已回退，这里不再二次清洗。
        if (board.ranked.isEmpty()) return 0.0
        return board.ranked.map { it.density }.sum() / board.ranked.size
    }

    /** 平均原始耗用：条目纸张耗用均值；空看板返 0，反映整批用料水平。 */
    fun averagePaperUse(board: WeightBoard): Double {
        // 与 averageDensity 对称；耗用均值供台账比较用料偏重。
        if (board.ranked.isEmpty()) return 0.0
        return board.ranked.map { it.paperUseMm2 }.sum() / board.ranked.size
    }
}
