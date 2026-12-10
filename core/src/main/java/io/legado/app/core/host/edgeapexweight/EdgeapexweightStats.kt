package io.legado.app.core.host.edgeapexweight

/**
 * 双权重排序汇总统计（edgeapexweight）。
 * 统计只消费 Host 产出的 WeightedEntry，不重复打分；
 * 空集合所有指标回安全零值，保证看板与测试拿不到 null。
 */
object EdgeapexweightStats {

    // 平均得分：条目数为零时回 0，不做除零。
    fun averageScore(entries: List<WeightedEntry>): Double {
        if (entries.isEmpty()) return 0.0
        return entries.map { it.score }.average()
    }

    // 损耗贡献合计：衡量一批工序对磨石的总压力，供护石调度参考。
    fun totalWearContrib(entries: List<WeightedEntry>): Double =
        entries.sumOf { it.wearContrib }

    // 锐度贡献合计：衡量一批工序带出的总刃口提升。
    fun totalSharpContrib(entries: List<WeightedEntry>): Double =
        entries.sumOf { it.sharpContrib }

    // 最佳条目：得分最高；空表回 null 由上层判空，榜单场景默认非空。
    fun bestEntry(entries: List<WeightedEntry>): WeightedEntry? =
        entries.maxByOrNull { it.score }

    // 负得分条目数：这些工序得不偿失，应在回炉序列里优先复核。
    fun negativeScoreCount(entries: List<WeightedEntry>): Int =
        entries.count { it.score < 0.0 }

    // 两段占比是否闭合：sharpShare + wearShare 应等于 1；
    // 容差 1e-9，浮点累计误差在此以内视为闭合。
    fun sharesClosed(entry: WeightedEntry): Boolean =
        kotlin.math.abs(entry.sharpShare + entry.wearShare - 1.0) <= 1e-9

    /**
     * 两套方案名次一致的条数：按 label 对齐两边榜单比较 rank。
     * 适用条件：两榜条目集合相同；缺标签的一侧不计入一致数。
     */
    fun schemeAgreement(
        balanced: List<WeightedEntry>,
        saving: List<WeightedEntry>
    ): Int {
        val left = balanced.associateBy { it.label }
        val right = saving.associateBy { it.label }
        var same = 0
        // 遍历共同标签，名次相同才计一致；标签不匹配的直接跳过。
        left.forEach { (label, entry) ->
            val other = right[label]
            if (other != null && entry.rank == other.rank) same += 1
        }
        return same
    }

    // 榜单覆盖率：上榜条目数 / 传入记录数；记录数为零回 0。
    fun topKRatio(top: List<WeightedEntry>, totalRecords: Int): Double {
        if (totalRecords <= 0) return 0.0
        return top.size.toDouble() / totalRecords
    }

    // 损耗偏重条目数：磨损段占比高于锐度段的条目，护石方案下应压后。
    fun wearHeavyCount(entries: List<WeightedEntry>): Int =
        entries.count { it.wearShare > it.sharpShare }

    // 得分离散度：最高减最低；少于两件记 0，不抛异常。
    fun scoreSpread(entries: List<WeightedEntry>): Double {
        if (entries.size <= 1) return 0.0
        return entries.maxOf { it.score } - entries.minOf { it.score }
    }

    // 中位得分：条目按得分排序取中位；偶数件取中间两值均值；空表回 0。
    fun medianScore(entries: List<WeightedEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val sorted = entries.sortedBy { it.score }
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid].score
        else (sorted[mid - 1].score + sorted[mid].score) / 2.0
    }

    // TopK 标签清单：按名次取前 k 条标签；k 越界按现有条目数取。
    fun topLabels(entries: List<WeightedEntry>, k: Int): List<String> {
        if (k <= 0) return emptyList()
        return entries.sortedBy { it.rank }.take(k).map { it.label }
    }

    // 损耗降序序列：磨石压力最大的排前，安排护石轮换时从上往下压。
    fun wearRanked(entries: List<WeightedEntry>): List<WeightedEntry> =
        entries.sortedByDescending { it.wearContrib }

    /** 锐度贡献最强条目：出刃取向复盘时单独取锐度头名；无条目回 null，由上层判空。 */
    fun strongestSharp(entries: List<WeightedEntry>): WeightedEntry? =
        entries.maxByOrNull { it.sharpContrib }

    // 平均锐度段占比：衡量榜单整体偏锐度还是偏损耗；空表回 0.5 中性值。
    fun averageSharpShare(entries: List<WeightedEntry>): Double {
        if (entries.isEmpty()) return 0.5
        return entries.map { it.sharpShare }.average()
    }

    // 正分条数：与 negativeScoreCount 互补，合计应等于总条目数。
    fun positiveCount(entries: List<WeightedEntry>): Int =
        entries.count { it.score > 0.0 }

    // 生成单方案报告：均值、两段合计、正分数一次汇总，空表回零值报告。
    fun report(entries: List<WeightedEntry>, scheme: WeightScheme): SchemeReport =
        SchemeReport(
            scheme = scheme,
            averageScore = averageScore(entries),
            totalSharpContrib = totalSharpContrib(entries),
            totalWearContrib = totalWearContrib(entries),
            positiveCount = positiveCount(entries)
        )

    // 榜单均衡度：锐度合计与损耗合计之比；损耗合计为 0 时回 -1 标明不可比。
    fun balanceRatio(entries: List<WeightedEntry>): Double {
        val wear = totalWearContrib(entries)
        val sharp = totalSharpContrib(entries)
        if (wear <= 0.0) return -1.0
        return sharp / wear
    }

    /** 标签是否上榜：按 label 精确匹配即可判重名工序是否进过榜单，重复标签取首条。 */
    fun labelExists(entries: List<WeightedEntry>, label: String): Boolean =
        entries.any { it.label == label }

    // 标签名次：未上榜回 -1，供上层区分末位与缺失。
    fun rankOfLabel(entries: List<WeightedEntry>, label: String): Int =
        entries.firstOrNull { it.label == label }?.rank ?: -1

    // 平均损耗段占比：衡量榜单整体护石压力；空表回 0.5 中性值。
    fun averageWearShare(entries: List<WeightedEntry>): Double {
        if (entries.isEmpty()) return 0.5
        return entries.map { it.wearShare }.average()
    }

    // 得分达标条目：得分不低于给定阈值的条目，阈值由上层按工况设定。
    fun entriesAbove(entries: List<WeightedEntry>, threshold: Double): List<WeightedEntry> =
        entries.filter { it.score >= threshold }

    // 方案对照一致率：同位标签数 / 共同标签数；无共同标签回 0。
    fun agreementRate(pairs: List<RankPair>): Double {
        if (pairs.isEmpty()) return 0.0
        return pairs.count { it.sameRank }.toDouble() / pairs.size
    }

    // 锐度主导条目：锐度段占比高于损耗段的条目，出刃取向明显。
    fun sharpHeavyCount(entries: List<WeightedEntry>): Int =
        entries.count { it.sharpShare > it.wearShare }
}
