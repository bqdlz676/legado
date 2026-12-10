package io.legado.app.core.host.grindbevelweight

/**
 * 双权重排序宿主。
 * 为什么用 min-max 归一化：硬度与工时量纲不同，不归一直接加权会被大数值信号淹没。
 * 为什么要做零区间保护：一批坯件硬度全相同时极差为零，若不兜底就会除零得 NaN。
 * 适用条件：参评条目必须落在硬度/工时合法区间内；非法条目剔除并计数，不抛异常。
 */
class SwordRankHost {

    /** 主入口：按方案排序取 TopK，返回报告；无效条目只计数不进入名次。 */
    fun rank(entries: List<SwordEntry>, scheme: WeightScheme, k: Int): RankReport {
        // 先分离合法与非法：非法条目不参与归一化，避免把整批的极差带偏。
        val valid = entries.filter { isValid(it) }
        val invalidCount = entries.size - valid.size

        if (valid.isEmpty()) {
            return RankReport(
                rows = emptyList(),
                scheme = scheme,
                k = clampK(k, 0),
                invalidCount = invalidCount
            )
        }

        // 极差统计：硬度、工时各自的最小最大值，归一化用。
        val minH = valid.minOf { it.hardnessHrc }
        val maxH = valid.maxOf { it.hardnessHrc }
        val minL = valid.minOf { it.laborHours }
        val maxL = valid.maxOf { it.laborHours }

        val rows = valid.map { entry ->
            val hNorm = normalize(entry.hardnessHrc, minH, maxH)
            val lNorm = normalize(entry.laborHours, minL, maxL)
            val hardContrib = scheme.hardnessWeight * hNorm
            val laborContrib = scheme.laborWeight * lNorm
            val score = hardContrib + laborContrib
            val shares = splitShares(hardContrib, laborContrib, score)
            RankedRow(
                entry = entry,
                score = score,
                hardnessShare = shares.first,
                laborShare = shares.second,
                rank = 0
            )
        }

        // 排序：得分降序；同分按编号升序，保证同批多次运行名次稳定（幂等）。
        val sorted = rows.sortedWith(
            compareByDescending<RankedRow> { it.score }.thenBy { it.entry.id }
        )

        // 名次回填：从 1 开始；取 K 名，K 越界时夹到合法区间。
        val clampedK = clampK(k, sorted.size)
        val top = sorted.take(clampedK).mapIndexed { index, row ->
            row.copy(rank = index + 1)
        }

        return RankReport(
            rows = top,
            scheme = scheme,
            k = clampedK,
            invalidCount = invalidCount
        )
    }

    /** 合法性：编号非空、数值有限、落在区间内；任一不满足即剔除。 */
    private fun isValid(entry: SwordEntry): Boolean {
        if (entry.id.isBlank()) return false
        if (!entry.hardnessHrc.isFinite() || !entry.laborHours.isFinite()) return false
        if (entry.hardnessHrc < RankBounds.MIN_HARDNESS ||
            entry.hardnessHrc > RankBounds.MAX_HARDNESS
        ) return false
        if (entry.laborHours < RankBounds.MIN_LABOR_HOURS ||
            entry.laborHours > RankBounds.MAX_LABOR_HOURS
        ) return false
        return true
    }

    /** min-max 归一化：极差为零时回中点 0.5，等价于该信号不区分强弱。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) return 0.5
        val ratio = (value - min) / (max - min)
        return ratio.coerceIn(0.0, 1.0)
    }

    /** 贡献占比：总分为零时各给一半，避免除零；占比和为 1。 */
    private fun splitShares(hard: Double, labor: Double, score: Double): Pair<Double, Double> {
        if (score <= 0.0) return 0.5 to 0.5
        return (hard / score) to (labor / score)
    }

    /** K 值夹取：负数回 0，超条目数回条目数，保证 take 不越界。 */
    private fun clampK(k: Int, size: Int): Int {
        if (k <= 0) return 0
        return if (k > size) size else k
    }

    /** 两套方案对比：同一批条目分别排名，便于观察权重切换对名次的影响。 */
    fun compareSchemes(entries: List<SwordEntry>, k: Int): Map<WeightScheme, RankReport> =
        WeightScheme.values().associateWith { scheme -> rank(entries, scheme, k) }

    /** 归一化画像列表：保留归一后双信号与贡献量，供贡献分解明细展示。 */
    fun profileList(entries: List<SwordEntry>, scheme: WeightScheme): List<RankProfile> {
        val valid = entries.filter { isValid(it) }
        if (valid.isEmpty()) return emptyList()
        val minH = valid.minOf { it.hardnessHrc }
        val maxH = valid.maxOf { it.hardnessHrc }
        val minL = valid.minOf { it.laborHours }
        val maxL = valid.maxOf { it.laborHours }
        return valid.map { entry ->
            val hNorm = normalize(entry.hardnessHrc, minH, maxH)
            val lNorm = normalize(entry.laborHours, minL, maxL)
            RankProfile(
                entry = entry,
                normalizedHardness = hNorm,
                normalizedLabor = lNorm,
                hardnessContribution = scheme.hardnessWeight * hNorm,
                laborContribution = scheme.laborWeight * lNorm
            )
        }
    }

    /** 方案间名次差：均衡方案名次减硬度优先方案名次，正数表示硬度优先下更靠前。 */
    fun rankDeltas(entries: List<SwordEntry>, k: Int): List<RankDelta> {
        val balanced = rank(entries, WeightScheme.BALANCED, k)
        val hardened = rank(entries, WeightScheme.HARDNESS_FIRST, k)
        val balancedRank = balanced.rows.associate { it.entry.id to it.rank }
        return hardened.rows.map { row ->
            val b = balancedRank[row.entry.id] ?: row.rank
            RankDelta(
                id = row.entry.id,
                rankBalanced = b,
                rankHardnessFirst = row.rank,
                delta = b - row.rank
            )
        }
    }

    /** 方案合法性：权重和必须为一，否则配置有误，调用方应阻断入算。 */
    fun schemeValid(scheme: WeightScheme): Boolean = scheme.isNormalized()

    /** 贡献分解文案：把硬度/工时占比拼成一行说明，避免展示层重复格式化。 */
    fun contributionText(row: RankedRow): String =
        "硬度占比 ${"%.2f".format(row.hardnessShare)}，工时占比 ${"%.2f".format(row.laborShare)}"

    /** 条目合规性单查：供录入侧先判断单件能否入排名。 */
    fun isValidEntry(entry: SwordEntry): Boolean = isValid(entry)

    /** 默认方案：未指定权重时走均衡，避免偏科结论先入为主。 */
    fun defaultScheme(): WeightScheme = WeightScheme.BALANCED

    /** 合规条目数：批量入算前先看有多少条能用，不足两条无法拉开名次。 */
    fun validCount(entries: List<SwordEntry>): Int =
        entries.count { isValid(it) }

    /** 条目编号去重：同编号后条覆盖前条，保证榜单编号唯一。 */
    fun deduplicate(entries: List<SwordEntry>): List<SwordEntry> =
        entries.associateBy { it.id }.values.toList()
}
