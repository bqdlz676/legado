package io.legado.app.core.host.silkfoldweight

/**
 * 榜单汇总：统计得分均摊、离散度、贡献占比偏向与零分条目。
 * 适用条件：只汇总同一批次同一方案的榜单；空榜单回零值，不抛异常。
 */
class SilkfoldweightStats {

    /** 榜单汇总报告：得分与占比都给零值兜底。 */
    data class Report(
        val total: Int,
        val topCount: Int,
        val averageScore: Double,
        val maxScore: Double,
        val minScore: Double,
        val scoreSpread: Double,
        val averageAreaShare: Double,
        val averageHourShare: Double,
        val zeroScoreCount: Int,
    )

    /** 汇总榜单：TopK 条数与全量得分分布分开记。 */
    fun summarize(board: SilkfoldBoard): Report {
        val all = board.all
        val scores = all.map { it.score }
        val averageScore = average(scores)
        val maxScore = scores.maxOrNull() ?: 0.0
        val minScore = scores.minOrNull() ?: 0.0
        val areaShares = all.filter { !it.scoreIsZero }.map { it.areaShare }
        val hourShares = all.filter { !it.scoreIsZero }.map { it.hourShare }

        return Report(
            total = all.size,
            topCount = board.top.size,
            averageScore = averageScore,
            maxScore = maxScore,
            minScore = minScore,
            scoreSpread = maxScore - minScore,
            averageAreaShare = average(areaShares),
            averageHourShare = average(hourShares),
            zeroScoreCount = all.count { it.scoreIsZero },
        )
    }

    /** 均摊：空列表回零，禁止除零。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sumOf { it } / values.size.toDouble()
    }

    /** 按名次取条目：名次从 1 起；越界回 null 由调用方判空。 */
    fun byRank(board: SilkfoldBoard, rank: Int): SilkfoldRanked? {
        return board.all.firstOrNull { it.rank == rank }
    }

    /** 得分最高的条目：空榜单回 null。 */
    fun topItem(board: SilkfoldBoard): SilkfoldRanked? {
        return board.all.firstOrNull()
    }

    /** 面积贡献占比最高的条目：看哪一件最靠料面分量。 */
    fun mostAreaDriven(board: SilkfoldBoard): SilkfoldRanked? {
        if (board.all.isEmpty()) return null
        return board.all.maxByOrNull { it.areaShare }
    }

    /** 工时贡献占比最高的条目：看哪一件最靠工时分量。 */
    fun mostHourDriven(board: SilkfoldBoard): SilkfoldRanked? {
        if (board.all.isEmpty()) return null
        return board.all.maxByOrNull { it.hourShare }
    }

    /** 零分条目清单：面积工时都不可用时落零分，单独登记。 */
    fun zeroScoreItems(board: SilkfoldBoard): List<SilkfoldRanked> {
        return board.all.filter { it.scoreIsZero }
    }

    /** 两套方案名次对照：返回编号到两套名次的映射，看名次挪动。 */
    fun compareSchemes(
        balanced: SilkfoldBoard,
        areaFirst: SilkfoldBoard,
    ): Map<String, Pair<Int, Int>> {
        val map = HashMap<String, Pair<Int, Int>>()
        for (r in balanced.all) {
            val otherRank = areaFirst.all.firstOrNull { it.item.id == r.item.id }?.rank ?: 0
            map[r.item.id] = r.rank to otherRank
        }
        return map
    }

    /** 名次挪动最大的编号：两套方案排名差绝对值最大的一件；空对照回 null。 */
    fun biggestMover(compare: Map<String, Pair<Int, Int>>): String? {
        // 次榜缺席的条目第二名次为哨兵 0，不参与挪动排序，否则按全榜垫底计出假大差。
        val present = compare.filter { it.value.second != 0 }
        if (present.isEmpty()) return null
        return present.maxByOrNull { Math.abs(it.value.first - it.value.second) }?.key
    }

    /** 有效条目数：得分大于零才算入榜；零分只登记不参评。 */
    fun effectiveCount(board: SilkfoldBoard): Int {
        return board.all.count { !it.scoreIsZero }
    }

    /** TopK 均分：看榜首梯队的普遍得分；空 Top 回零。 */
    fun topAverageScore(board: SilkfoldBoard): Double {
        if (board.top.isEmpty()) return 0.0
        return board.top.sumOf { it.score } / board.top.size.toDouble()
    }

    /** 料面主导条目数：面积占比不低于阈值的件数。 */
    fun areaDrivenCount(board: SilkfoldBoard): Int {
        return board.all.count { !it.scoreIsZero && it.areaShare >= SILK_AREA_DOMINANT_RATIO }
    }

    /** 工时主导条目数：工时占比不低于阈值的件数。 */
    fun hourDrivenCount(board: SilkfoldBoard): Int {
        return board.all.count { !it.scoreIsZero && it.hourShare >= SILK_AREA_DOMINANT_RATIO }
    }

    /** 编号到名次的映射：方案对照时直取，不重复遍历榜单。 */
    fun rankMap(board: SilkfoldBoard): Map<String, Int> {
        return board.all.associate { it.item.id to it.rank }
    }

    /**
     * 得分分档：高（≥0.7）、中（0.4–0.7）、低（<0.4）。
     * 分档只看本批次归一得分，不跨批次套用阈值。
     */
    fun scoreBands(board: SilkfoldBoard): Map<String, List<SilkfoldRanked>> {
        val bands = HashMap<String, MutableList<SilkfoldRanked>>()
        for (r in board.all) {
            val band = when {
                r.score >= SILK_SCORE_HIGH_RATIO -> "high"
                r.score >= SILK_SCORE_MID_RATIO -> "middle"
                else -> "low"
            }
            bands.getOrPut(band) { ArrayList() }.add(r)
        }
        return bands
    }

    /** 榜首编号：TopK 首位；空榜单回 null。 */
    fun championId(board: SilkfoldBoard): String? {
        return board.top.firstOrNull()?.item?.id
    }
}
