package io.legado.app.core.host.loadspanweight

/**
 * 双权重排序状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：
 * 1. 入账校验：id 非空、不与已入账候选重复、跨距 ≥0、耗材 ≥0 才入账；
 *    重复 id 单独计数，防止同名案品把归一化基准冲成两份。
 * 2. 归一化在候选集合内做：跨距除以集合最大跨距；耗材取 1 减耗材占比（省料方向）。
 *    最大值为零时归一化记零，不做除法——避免除零，也避免空集合算出 NaN。
 * 3. 综合得分 = 跨距权重×跨距归一 + 耗材权重×耗材归一；权重随方案切换。
 * 4. 贡献分解：跨距段占比 = 跨距段得分 / 综合得分，耗材段占比同理；综合得分为零记零。
 * 5. 排序：得分降序；并列按 id 升序兜底，保证同一份输入两次出榜次序完全一致（幂等）。
 * 6. TopK：k ≤0 出全量；k 大于候选数出全量；空候选出空榜，不抛异常。
 * 7. 双方案对比：无论本次按哪个方案出榜，都同时算两套方案的名次差，
 *    供壳层看「偏重跨距」与「偏重省材」两种取向的分歧；对比覆盖全量候选，不随 TopK 截榜。
 * nowMs 仅入参透传，不取系统时钟。
 */
class LoadspanweightHost {

    /** 当前榜单结论（不可变，外部只读）。 */
    var state: RankingResult = emptyResult(WeightScheme.BALANCED, 0)
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LoadspanweightStats = LoadspanweightStats.Empty
        private set

    private val items: MutableList<CaseItem> = mutableListOf()

    /**
     * 事件入口。
     * 为什么入账校验、候选集归一化与双方案对比收口在本入口：重复 id 拦截、跨距/耗材归一与名次兜底次序只随本入口推进，
     * 外部不就地改候选集合，保证同一批案品重复出榜次序一致，复位只清候选榜单而累计台账不清零。
     */
    fun dispatch(event: WeightEvent): RankingResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Add -> onAdd(event)
            is WeightEvent.Rank -> onRank(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onAdd(e: WeightEvent.Add): RankingResult {
        // 空白 id 与负数值视为录入错误，拒绝入账，防止脏候选拉偏归一化基准。
        if (e.id.isBlank() || e.spanMm < 0 || e.materialUnit < 0) {
            stats = stats.copy(rejectedAddCount = stats.rejectedAddCount + 1)
            lastMark = WeightMark.INVALID_ITEM
            lastHint = "loadspanweight-invalid-item"
            return state
        }
        // 重复 id 单独收口：同一案品重复入账会让耗材与跨距基准虚高，名次失真。
        if (items.any { it.id == e.id }) {
            stats = stats.copy(duplicateCount = stats.duplicateCount + 1)
            lastMark = WeightMark.INVALID_ITEM
            lastHint = "loadspanweight-duplicate-id"
            return state
        }
        items.add(CaseItem(id = e.id, spanMm = e.spanMm, materialUnit = e.materialUnit))
        stats = stats.copy(addCount = stats.addCount + 1)
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    private fun onRank(e: WeightEvent.Rank): RankingResult {
        stats = stats.copy(rankCount = stats.rankCount + 1)
        if (items.isEmpty()) {
            // 空候选：返回空榜对象，reason 标明空态，外部不得假设 entries 非空。
            stats = stats.copy(emptyRankCount = stats.emptyRankCount + 1)
            state = emptyResult(e.scheme, e.k)
            lastMark = WeightMark.EMPTY_LIST
            lastHint = "loadspanweight-empty-list"
            return state
        }
        val full = computeEntries(e.scheme)
        // 截榜只动展示名次，归一化基准与双方案对比仍用全量集合，避免截榜后基准漂移。
        val limit = when {
            e.k <= 0 -> full.size
            e.k > full.size -> full.size
            else -> e.k
        }
        val entries = full.take(limit)
        val comparison = buildComparison()
        val summary = buildSummary(full)
        state = RankingResult(
            reason = WeightReason.READY,
            scheme = e.scheme,
            requestedK = e.k,
            total = items.size,
            entries = entries,
            comparison = comparison,
            summary = summary,
        )
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    /** 按指定方案算全量名次条目；空集合返回空表，不做归一化除法。 */
    private fun computeEntries(scheme: WeightScheme): List<RankEntry> {
        if (items.isEmpty()) return emptyList()
        val maxSpan = items.maxOf { it.spanMm }
        val maxMaterial = items.maxOf { it.materialUnit }
        val wS = scheme.spanWeight
        val wM = scheme.materialWeight
        val raw = items.map { item ->
            // 跨距归一：最大值为零记零，保证全零跨距集合不出现除零。
            val spanNorm = if (maxSpan > 0) item.spanMm.toDouble() / maxSpan else 0.0
            // 耗材归一：省料方向，耗材占比越高归一越低；最大值为零记零。
            val materialNorm = if (maxMaterial > 0) 1.0 - item.materialUnit.toDouble() / maxMaterial else 0.0
            val spanPart = wS * spanNorm
            val materialPart = wM * materialNorm
            val score = spanPart + materialPart
            // 占比分解：综合得分为零时两段都记零，不把零分拆成无意义的对半。
            val spanShare = if (score > 0.0) spanPart / score else 0.0
            val materialShare = if (score > 0.0) materialPart / score else 0.0
            RankEntry(
                id = item.id,
                rank = 0,
                score = score,
                spanMm = item.spanMm,
                materialUnit = item.materialUnit,
                spanNorm = spanNorm,
                materialNorm = materialNorm,
                spanShare = spanShare,
                materialShare = materialShare,
                dominance = dominanceOf(spanShare, materialShare),
            )
        }
        // 排序：得分降序，并列按 id 升序，次序确定可复现。
        return raw.sortedWith(compareByDescending<RankEntry> { it.score }.thenBy { it.id })
            .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }

    /** 双方案位次对比：两套方案各算一遍名次，按均衡名次排列，名次差正为省材方案靠前。 */
    private fun buildComparison(): List<SchemeShift> {
        if (items.isEmpty()) return emptyList()
        val balanced = computeEntries(WeightScheme.BALANCED).associateBy { it.id }
        val material = computeEntries(WeightScheme.MATERIAL_FIRST).associateBy { it.id }
        return items.mapNotNull { item ->
            val b = balanced[item.id] ?: return@mapNotNull null
            val m = material[item.id] ?: return@mapNotNull null
            SchemeShift(
                id = item.id,
                rankBalanced = b.rank,
                rankMaterial = m.rank,
                scoreBalanced = b.score,
                scoreMaterial = m.score,
                rankDelta = b.rank - m.rank,
            )
        }.sortedWith(compareBy<SchemeShift> { it.rankBalanced }.thenBy { it.id })
    }

    /** 贡献主导标注：差值超 0.15 才算一段主导，贴近则记均衡，防止占比抖动改标注。 */
    private fun dominanceOf(spanShare: Double, materialShare: Double): String = when {
        spanShare - materialShare > DOMINANCE_GAP -> "跨距主导"
        materialShare - spanShare > DOMINANCE_GAP -> "省材主导"
        else -> "均衡贡献"
    }

    /** 汇总全量得分：榜首、次席、分差与均值；不足两条时分差记零，均值按实际条数算。 */
    private fun buildSummary(full: List<RankEntry>): RankSummary {
        if (full.isEmpty()) {
            return RankSummary(0, 0.0, 0.0, 0.0, 0.0)
        }
        val top = full.first().score
        val runnerUp = if (full.size >= 2) full[1].score else 0.0
        val gap = if (full.size >= 2) top - runnerUp else 0.0
        val average = full.map { it.score }.average()
        return RankSummary(
            entryCount = full.size,
            topScore = top,
            runnerUpScore = runnerUp,
            scoreGap = gap,
            averageScore = average,
        )
    }

    private fun onReset(): RankingResult {
        items.clear()
        state = emptyResult(WeightScheme.BALANCED, 0)
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    private fun emptyResult(scheme: WeightScheme, k: Int): RankingResult = RankingResult(
        reason = WeightReason.EMPTY_LIST,
        scheme = scheme,
        requestedK = k,
        total = 0,
        entries = emptyList(),
        comparison = emptyList(),
        summary = RankSummary(0, 0.0, 0.0, 0.0, 0.0),
    )

    companion object {
        // 主导标注差值阈值：两段占比差超过 0.15 才判一段主导，贴近即均衡贡献。
        const val DOMINANCE_GAP = 0.15
    }
}
