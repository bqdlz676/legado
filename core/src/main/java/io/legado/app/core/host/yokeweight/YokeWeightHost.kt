package io.legado.app.core.host.yokeweight

/** 校验注记：码值加可读说明。 */
data class WeightCheck(val code: WeightErrorCode, val message: String)

/** 排序结果密封族：成功携带注记，失败携带校验结论。 */
sealed class WeightResult {
    data class Success(val stats: YokeWeightStats) : WeightResult()
    data class Failure(val check: WeightCheck) : WeightResult()
}

/**
 * 双权重车队排序 Host：载重与里程分别归一后按方案配比加权，输出 TopK 与逐项分解。
 * 纯函数；坏输入走错误码，不抛异常；同分时按编号字典序兜底，保证结果确定。
 */
object YokeWeightHost {

    /**
     * 归一化：原值除以表内最大值，结果压到 [0,1]。
     * 为什么除最大值而不是均值：车队表长短不一，最大值对极端值更敏感，
     * 且零表时基准为 0，回退归一值 0，不产生除零。
     */
    fun normalize(raw: Double, max: Double): Double {
        if (!raw.isFinite() || raw < 0.0) return 0.0
        if (!max.isFinite() || max <= 0.0) return 0.0
        val ratio = raw / max
        return when {
            ratio > 1.0 -> 1.0
            ratio < 0.0 -> 0.0
            else -> ratio
        }
    }

    /** 校验：空表、非法 K、空编号依次判出；顺序固定以保证幂等。 */
    fun check(entries: List<YokeWeightEntry>, k: Int): WeightCheck {
        if (entries.isEmpty()) {
            return WeightCheck(WeightErrorCode.E_EMPTY, "车队表为空")
        }
        if (k <= 0) {
            return WeightCheck(WeightErrorCode.E_INVALID_K, "K 必须为正整数")
        }
        if (entries.any { it.id.isBlank() }) {
            return WeightCheck(WeightErrorCode.E_BAD_ENTRY, "存在空编号条目")
        }
        return WeightCheck(WeightErrorCode.OK, "条目齐备")
    }

    /** 表内基准载重：取有限非负最大值；全坏回退 0，normalize 内部再兜。 */
    private fun maxLoad(entries: List<YokeWeightEntry>): Double {
        return entries.map { it.load }.filter { it.isFinite() && it >= 0.0 }.maxOrNull() ?: 0.0
    }

    /** 表内基准里程：口径与载重基准一致，避免两项归一尺度错位。 */
    private fun maxMileage(entries: List<YokeWeightEntry>): Double {
        return entries.map { it.mileage }.filter { it.isFinite() && it >= 0.0 }.maxOrNull() ?: 0.0
    }

    /**
     * 单条打分：两项归一值各乘方案权重，贡献分列保留。
     * 权重之和恒为 1，总分落在 [0,1]；换方案只换配比，不换归一流程。
     */
    private fun score(
        entry: YokeWeightEntry,
        maxLoad: Double,
        maxMileage: Double,
        scheme: WeightScheme
    ): RankedEntry {
        val normLoad = normalize(entry.load, maxLoad)
        val normMileage = normalize(entry.mileage, maxMileage)
        val loadContrib = normLoad * scheme.loadWeight
        val mileageContrib = normMileage * scheme.mileageWeight
        return RankedEntry(
            id = entry.id,
            rank = 0,
            total = loadContrib + mileageContrib,
            loadContrib = loadContrib,
            mileageContrib = mileageContrib
        )
    }

    /**
     * 排序主入口：算基准、逐条打分、总分降序、同分编号升序、截断 TopK、连续编排名次。
     * 为什么同分再按编号排：否则同分行顺序受输入顺序影响，重复调用结果不稳定，违背幂等。
     */
    fun rank(entries: List<YokeWeightEntry>, k: Int, scheme: WeightScheme): WeightResult {
        val check = check(entries, k)
        if (check.code != WeightErrorCode.OK) {
            return WeightResult.Failure(check)
        }
        val baseLoad = maxLoad(entries)
        val baseMileage = maxMileage(entries)
        val scored = entries.map { score(it, baseLoad, baseMileage, scheme) }
            .sortedWith(compareByDescending<RankedEntry> { it.total }.thenBy { it.id })
        val take = scored.take(k)
        val top = take.mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }
        val stats = YokeWeightStats(
            scheme = scheme,
            requestedK = k,
            totalCount = entries.size,
            top = top,
            maxLoad = baseLoad,
            maxMileage = baseMileage
        )
        return WeightResult.Success(stats)
    }

    /** 方案切换对照：同一批条目在两套方案下的第一名编号，供上层并列展示。 */
    fun championByScheme(entries: List<YokeWeightEntry>): Map<WeightScheme, String?> {
        return WeightScheme.values().associate { scheme ->
            val result = rank(entries, 1, scheme)
            val champion = (result as? WeightResult.Success)?.stats?.top?.firstOrNull()?.id
            scheme to champion
        }
    }

    /** 载重里程比：载重除以里程；里程非正回退 0，避免除零与无穷透传。 */
    fun loadMileageRatio(entry: YokeWeightEntry): Double {
        if (!entry.load.isFinite() || entry.load < 0.0) return 0.0
        if (!entry.mileage.isFinite() || entry.mileage <= 0.0) return 0.0
        return entry.load / entry.mileage
    }

    /** 方案描述文案：把权重配比与倾向拼成一句话，口径来自枚举常量。 */
    fun schemeDescription(scheme: WeightScheme): String {
        return "${scheme.label}方案：载重权重 ${scheme.loadWeight}，里程权重 ${scheme.mileageWeight}。"
    }

    /** 总分折算百分制：归一值乘 100，压到 0 到 100；坏值回退 0。 */
    fun toPercent(score: Double): Double {
        if (!score.isFinite() || score < 0.0) return 0.0
        val clamped = if (score > 1.0) 1.0 else score
        return clamped * 100.0
    }

    /** 车队载重合计：负值与 NaN 计零，保证合计可幂等复算。 */
    fun totalLoad(entries: List<YokeWeightEntry>): Double {
        return entries.sumOf { if (it.load.isFinite() && it.load >= 0.0) it.load else 0.0 }
    }

    /** 车队里程合计：口径与载重合计一致，两项总量并列供概览展示。 */
    fun totalMileage(entries: List<YokeWeightEntry>): Double {
        return entries.sumOf { if (it.mileage.isFinite() && it.mileage >= 0.0) it.mileage else 0.0 }
    }

    /** 两条目分差：按编号取分数；缺条目回退 0，不抛异常。 */
    fun scoreGap(entries: List<YokeWeightEntry>, firstId: String, secondId: String, scheme: WeightScheme): Double {
        val result = rank(entries, entries.size, scheme)
        val stats = (result as? WeightResult.Success)?.stats ?: return 0.0
        val first = stats.top.firstOrNull { it.id == firstId }?.total ?: return 0.0
        val second = stats.top.firstOrNull { it.id == secondId }?.total ?: return 0.0
        return first - second
    }

    /** 权重自洽校验：两套方案权重之和都应为 1，供排障核对配比是否被改乱。 */
    fun weightsBalanced(): Boolean {
        return WeightScheme.values().all {
            Math.abs(it.loadWeight + it.mileageWeight - 1.0) <= 1e-12
        }
    }

    /** 可用条目过滤：编号非空、数值有限非负；坏条目剔除后再排序，避免污染基准。 */
    fun usableEntries(entries: List<YokeWeightEntry>): List<YokeWeightEntry> {
        return entries.filter { it.isUsable() }
    }

    /** 可用条目计数：与过滤列表同源，供概览展示参与排序的实际规模。 */
    fun usableCount(entries: List<YokeWeightEntry>): Int {
        return usableEntries(entries).size
    }

    /** 平均载重：只计可用条目；无可用条目回退零，不造除零。 */
    fun averageLoad(entries: List<YokeWeightEntry>): Double {
        val usable = usableEntries(entries)
        if (usable.isEmpty()) return 0.0
        return totalLoad(usable) / usable.size
    }

    /** 平均里程：口径与平均载重一致，两项均值并列供概览。 */
    fun averageMileage(entries: List<YokeWeightEntry>): Double {
        val usable = usableEntries(entries)
        if (usable.isEmpty()) return 0.0
        return totalMileage(usable) / usable.size
    }

    /** 按编号取条目：找不到回退 null 以外由调用方判空；此处返回可选注记。 */
    fun findById(entries: List<YokeWeightEntry>, id: String): YokeWeightEntry? {
        return entries.firstOrNull { it.id == id }
    }

    /** 方案权重快照：方案到配比的映射，供上层切换时展示当前口径。 */
    fun schemeWeightSnapshot(): Map<WeightScheme, Pair<Double, Double>> {
        return WeightScheme.values().associate {
            it to (it.loadWeight to it.mileageWeight)
        }
    }

    /** 返回条数是否达到请求 K：表长不足时未达，属正常截断而非错误。 */
    fun reachedRequestedK(stats: YokeWeightStats): Boolean {
        return stats.returnedCount() >= stats.requestedK
    }

    /** 载重最高条目：可用表内按载重取首；空表回退 null 由调用方兜。 */
    fun heaviest(entries: List<YokeWeightEntry>): YokeWeightEntry? {
        return usableEntries(entries).maxByOrNull { it.load }
    }

    /** 里程最远条目：口径与载重最高一致，取可用表内最大值。 */
    fun longestMileage(entries: List<YokeWeightEntry>): YokeWeightEntry? {
        return usableEntries(entries).maxByOrNull { it.mileage }
    }

    /** 方案标签快照：编号到中文短名的映射，供方案切换控件直接取用。 */
    fun schemeLabels(): Map<WeightScheme, String> {
        return WeightScheme.values().associateWith { it.label }
    }

    /** 排序摘要文案：方案、条数、头名拼一句，供概览行直接展示。 */
    fun rankSummary(stats: YokeWeightStats): String {
        val champion = stats.top.firstOrNull()?.id ?: "无"
        return "${stats.schemeLabel()}｜上榜 ${stats.returnedCount()}｜头名 $champion"
    }

    /** 车队总量对照：载重合计与里程合计成对返回，供概览两行并列展示。 */
    fun fleetTotals(entries: List<YokeWeightEntry>): Pair<Double, Double> {
        return totalLoad(entries) to totalMileage(entries)
    }

    /** 方案总数：固定两套，供控件枚举条目数，避免硬编码 2。 */
    fun schemeCount(): Int {
        return WeightScheme.values().size
    }
}
