package io.legado.app.core.host.tengweight

/**
 * 纤维双权重排序 · 宿主状态机与计算层。
 * 职责：装载并逐条校验条目 → 按当前权重方案打分分解 → 降序稳定排名 → 截取 TopK。
 * 排名是纯函数：同一批条目 + 同一方案，重复计算结果一致（幂等）。
 */

/** 装载结果包装：首错码与快照同出，快照永不为 null。 */
data class WeightResult(
    val code: WeightErrorCode,
    val stats: FiberWeightStats
)

class FiberWeightHost {

    /** 已装载条目；校验通过后才写入。 */
    private var entries: List<FiberEntry> = emptyList()

    /** 当前权重方案，默认均衡。 */
    private var scheme: WeightScheme = WeightScheme.BALANCED

    /** 最近一次快照；初始为空排名快照。 */
    private var snapshot: FiberWeightStats = FiberWeightStats.empty(scheme)

    /** 最近一次装载错误码；装载成功记 OK。 */
    private var lastError: WeightErrorCode = WeightErrorCode.OK

    /**
     * 装载条目：逐条校验，首错即返；再查重复 id。
     * 为什么首错即返：单条非法会污染贡献分解，先定位第一条错比整体吞掉更可测。
     */
    fun load(entries: List<FiberEntry>): WeightResult {
        for (entry in entries) {
            val code = entry.validate()
            if (code != WeightErrorCode.OK) {
                lastError = code
                snapshot = FiberWeightStats.invalid(scheme, code)
                this.entries = emptyList()
                return WeightResult(code, snapshot)
            }
        }
        val seen = mutableSetOf<String>()
        for (entry in entries) {
            if (!seen.add(entry.id)) {
                lastError = WeightErrorCode.DUPLICATE_ID
                snapshot = FiberWeightStats.invalid(scheme, WeightErrorCode.DUPLICATE_ID)
                this.entries = emptyList()
                return WeightResult(WeightErrorCode.DUPLICATE_ID, snapshot)
            }
        }
        this.entries = entries
        lastError = WeightErrorCode.OK
        recompute()
        return WeightResult(WeightErrorCode.OK, snapshot)
    }

    /** 切换权重方案：换方案后立即重算排名与分解。 */
    fun selectScheme(next: WeightScheme) {
        scheme = next
        recompute()
    }

    /** 当前全量排名（降序）；未装载时为空列表。 */
    fun rank(): List<FiberScore> = snapshot.ranked

    /**
     * 截取 TopK：k 钳到 [0, 条目数]；k 大于总数返回全部，k 为 0 返回空。
     * 为什么钳制：调用方常传界面选中数，越界不应抛异常。
     */
    fun topK(k: Int): List<FiberScore> {
        val total = snapshot.ranked.size
        val safe = when {
            k < 0 -> 0
            k > total -> total
            else -> k
        }
        return snapshot.ranked.subList(0, safe)
    }

    /** 按当前方案给单条打分：两侧得分与合计分开记，供贡献分解展示。 */
    private fun score(entry: FiberEntry): FiberScore {
        val densityScore = scheme.densityWeight * entry.density
        val absorbencyScore = scheme.absorbencyWeight * entry.absorbency
        return FiberScore(
            id = entry.id,
            densityScore = densityScore,
            absorbencyScore = absorbencyScore,
            total = densityScore + absorbencyScore
        )
    }

    /**
     * 重算：打分 → 总分降序 → 同分按 id 升序。
     * 为什么加 id 次序：同分若不兜底次序，集合遍历顺序一变排名就飘，幂等性被破坏。
     */
    private fun recompute() {
        val scored = entries.map { score(it) }
        val sorted = scored.sortedWith(
            compareByDescending<FiberScore> { it.total }.thenBy { it.id }
        )
        val average = averageOf(sorted)
        val max = sorted.maxByOrNull { it.total }?.total ?: 0.0
        val min = sorted.minByOrNull { it.total }?.total ?: 0.0
        val tied = countTies(sorted)
        val topShare = championShare(sorted)
        snapshot = FiberWeightStats(
            valid = lastError == WeightErrorCode.OK,
            errorCode = lastError,
            scheme = scheme,
            schemeLabel = scheme.label(),
            densityWeight = scheme.densityWeight,
            absorbencyWeight = scheme.absorbencyWeight,
            ranked = sorted,
            totalCount = sorted.size,
            topK = emptyList(),
            averageScore = average,
            maxScore = max,
            minScore = min,
            tiedCount = tied,
            topShare = topShare
        )
    }

    /** 头名得分占总分比例：总分 0 时退 0，避免除零。 */
    private fun championShare(scores: List<FiberScore>): Double {
        if (scores.isEmpty()) return 0.0
        var sum = 0.0
        for (s in scores) sum += s.total
        if (sum <= 0.0) return 0.0
        return scores.first().total / sum
    }

    /** 总分均值：空列表返回 0，避免除零。 */
    private fun averageOf(scores: List<FiberScore>): Double {
        if (scores.isEmpty()) return 0.0
        var sum = 0.0
        for (s in scores) sum += s.total
        return sum / scores.size
    }

    /** 同分组数：总分相同的条目每两条记一次并列，供界面标注排名紧凑度。 */
    private fun countTies(scores: List<FiberScore>): Int {
        var ties = 0
        for (i in 1 until scores.size) {
            if (scores[i].total == scores[i - 1].total) ties += 1
        }
        return ties
    }

    /** 只读快照：外部只能取当前快照引用。 */
    fun currentStats(): FiberWeightStats = snapshot

    /** 当前方案；供界面标注权重口径。 */
    fun currentScheme(): WeightScheme = scheme

    /** 头部条目（第一名）的名次档位；空排名返回 null。 */
    fun championTier(): ScoreTier? {
        val ranked = snapshot.ranked
        if (ranked.isEmpty()) return null
        return ranked[0].tier(0, ranked.size)
    }

    /** 头部条目的得分主导侧；空排名返回 null。 */
    fun championSide(): DominantSide? = snapshot.ranked.firstOrNull()?.dominantSide()
}
