package io.legado.app.core.host.wedgeblockweight
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 双权重排序宿主：合法条目归一化 → 加权综合分 → 降序排名 → 量级分组 → TopK 切片。
 * 同入参两次排序结果等值；并列时按 id 升序兜底，保证次序确定可复现。
 */
class WedgeblockweightHost {

    private var lastState: WeightState = WeightState.empty(WeightScheme.BALANCED, null, 0L)
    private var rankedCount: Int = 0
    private var rejectedCount: Int = 0
    private var lastScheme: WeightScheme = WeightScheme.BALANCED
    private var top1Id: String? = null
    private var averageYield: Double = 0.0
    private var averageTime: Double = 0.0
    private var topYield: Double = 0.0
    private var fastestTime: Double = 0.0

    /**
     * 对一批条目按指定方案排序。
     * 流程：先剔非法条目；再对两维做 min-max 归一化；
     * 工时越低越好，故工时归一化取反向；综合分加权后降序排列并分段分组。
     * 为什么归一化、加权与分组只在此处算一遍：内部累计统计随最近一次排序更新，外部不就地改条目权重，
     * 保证同一批条目重复排序的名次与分组可复现，非法条目只进 rejected 不打断整批。
     */
    fun rank(
        entries: List<WorkshopEntry>,
        scheme: WeightScheme,
        topK: Int,
        nowMs: Long
    ): WeightState {
        lastScheme = scheme
        if (entries.isEmpty()) {
            val state = WeightState.empty(scheme, WeightError.EmptyEntries, nowMs)
            lastState = state
            return state
        }

        val valid = entries.filter { entryValid(it) }
        val rejected = entries.filter { !entryValid(it) }
        if (valid.isEmpty()) {
            val state = WeightState(
                items = emptyList(),
                topK = emptyList(),
                scheme = scheme,
                rejected = rejected,
                error = WeightError.AllInvalid,
                snapshotAtMs = nowMs
            )
            lastState = state
            return state
        }

        val minYield = valid.minOf { it.yieldRate }
        val maxYield = valid.maxOf { it.yieldRate }
        val minTime = valid.minOf { it.worktimeHours }
        val maxTime = valid.maxOf { it.worktimeHours }

        val scored = valid.map { entry ->
            // 出油率归一化：区间为零时全员并列取 1.0，避免除零与并列失分。
            val yieldNorm = normalize(entry.yieldRate, minYield, maxYield)
            // 工时归一化：反向归一化，耗时越短得分越高；区间为零同样取 1.0。
            val timeNorm = 1.0 - normalize(entry.worktimeHours, minTime, maxTime)
            val yieldPart = scheme.yieldWeight * yieldNorm
            val timePart = scheme.timeWeight * timeNorm
            val composite = yieldPart + timePart
            // 贡献分解：各段实得分 / 综合分；综合分为零时两段占比均记 0.0。
            val yieldShare: Double
            val timeShare: Double
            if (composite > 0.0) {
                yieldShare = yieldPart / composite
                timeShare = timePart / composite
            } else {
                yieldShare = 0.0
                timeShare = 0.0
            }
            WeightedItem(
                entry = entry,
                composite = composite,
                yieldNorm = yieldNorm,
                timeNorm = timeNorm,
                yieldShare = yieldShare,
                timeShare = timeShare,
                band = RankBand.MIDDLE,
                rank = 0
            )
        }

        // 降序排综合分；并列按 id 升序，保证同输入次序稳定（幂等可复现）。
        val sorted = scored.sortedWith(
            compareByDescending<WeightedItem> { it.composite }.thenBy { it.entry.id }
        )
        val sized = sorted.mapIndexed { index, item ->
            item.copy(rank = index + 1, band = bandOf(index + 1, sorted.size))
        }

        val k = topK.coerceIn(0, sized.size)
        val top = sized.take(k)

        val state = WeightState(
            items = sized,
            topK = top,
            scheme = scheme,
            rejected = rejected,
            error = null,
            snapshotAtMs = nowMs
        )
        record(state)
        lastState = state
        return state
    }

    /** 对比两套方案的名次变动：同一批条目分别按均衡与出油优先排序，
     *  逐条给出两方案名次与升降；非法条目不参与对比。 */
    fun compareSchemes(entries: List<WorkshopEntry>, nowMs: Long): List<SchemeMove> {
        val balanced = rank(entries, WeightScheme.BALANCED, entries.size, nowMs)
        val yieldFirst = rank(entries, WeightScheme.YIELD_FIRST, entries.size, nowMs)
        val balancedRank = balanced.items.associate { it.entry.id to it.rank }
        val yieldRank = yieldFirst.items.associate { it.entry.id to it.rank }
        return balancedRank.keys.map { id ->
            val b = balancedRank.getValue(id)
            val y = yieldRank.getValue(id)
            SchemeMove(id = id, rankBalanced = b, rankYieldFirst = y, move = b - y)
        }.sortedBy { it.id }
    }

    /** 复位：清空统计与最近状态。 */
    fun reset(nowMs: Long): WeightState {
        rankedCount = 0
        rejectedCount = 0
        top1Id = null
        averageYield = 0.0
        averageTime = 0.0
        topYield = 0.0
        fastestTime = 0.0
        lastState = WeightState.empty(lastScheme, null, nowMs)
        return lastState
    }

    /** 取最近一次排序状态。 */
    fun current(): WeightState = lastState

    /** 汇总当前统计快照。 */
    fun stats(): WedgeblockweightStats = WedgeblockweightStats(
        rankedCount = rankedCount,
        rejectedCount = rejectedCount,
        lastScheme = lastScheme,
        top1Id = top1Id,
        averageYield = averageYield,
        averageTime = averageTime,
        topYield = topYield,
        fastestTime = fastestTime,
        snapshotAtMs = lastState.snapshotAtMs
    )

    /** min-max 归一化：区间长度为零时返回 1.0（并列满分），否则线性映射到 [0,1]。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        val span = max - min
        if (span <= 0.0) return 1.0
        return (value - min) / span
    }

    /** 名次分组：前三分之一为前列，后三分之一为榜尾，其余中游；
     *  条目极少时（1–2 条）全部记前列，避免空分组。 */
    private fun bandOf(rank: Int, size: Int): RankBand {
        if (size <= 2) return RankBand.TOP
        val topCut = ceil(size / 3.0).toInt()
        val bottomStart = size - floor(size / 3.0).toInt()
        return when {
            rank <= topCut -> RankBand.TOP
            rank > bottomStart -> RankBand.BOTTOM
            else -> RankBand.MIDDLE
        }
    }

    private fun record(state: WeightState) {
        rankedCount = state.items.size
        rejectedCount = state.rejected.size
        top1Id = state.items.firstOrNull()?.entry?.id
        if (state.items.isNotEmpty()) {
            averageYield = state.items.map { it.entry.yieldRate }.average()
            averageTime = state.items.map { it.entry.worktimeHours }.average()
            topYield = state.items.maxOf { it.entry.yieldRate }
            fastestTime = state.items.minOf { it.entry.worktimeHours }
        } else {
            averageYield = 0.0
            averageTime = 0.0
            topYield = 0.0
            fastestTime = 0.0
        }
    }
}
