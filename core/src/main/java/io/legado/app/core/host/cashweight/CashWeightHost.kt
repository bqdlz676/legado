package io.legado.app.core.host.cashweight

/**
 * 库藏排序宿主：纯 JVM 计分，不依赖平台类型；非法条目进 rejected，全程不抛。
 * 排序确定：同分按馆藏编号字典序升序兜底，保证同批多次排序结果一致。
 */
class CashWeightHost(private val spec: CashWeightSpec? = null) {

    private var state: CashWeightState = CashWeightState.Idle
    private var lastBatch: CashWeightBatch? = null
    private var pendingScheme: CashWeightScheme = spec?.scheme ?: CashWeightScheme.BY_COUNT

    /** 当前状态只读出口：上层按 State 分流，不摸内部可变字段。 */
    fun state(): CashWeightState = state

    /** 动作分派：Rank 走校验加计分，SwitchScheme 换默认方案，Reset 归零。 */
    fun dispatch(action: CashWeightAction): CashWeightState {
        return when (action) {
            is CashWeightAction.Rank -> rank(action.items, action.scheme, action.topK)
            is CashWeightAction.SwitchScheme -> switchScheme(action.scheme)
            CashWeightAction.Reset -> reset()
        }
    }

    /**
     * 排序主流程：先拦 TopK 非法与空批，再分合法/非法，最后计分切片。
     * 顺序有讲究：TopK 与空批先于条目校验，避免空批上走进归一化除零。
     */
    private fun rank(items: List<CashWeightItem>, scheme: CashWeightScheme, topK: Int): CashWeightState {
        if (topK <= 0) {
            return fail(CashWeightError.E_BAD_TOPK)
        }
        if (items.isEmpty()) {
            state = CashWeightState.Empty
            lastBatch = null
            return state
        }
        val valid = mutableListOf<CashWeightItem>()
        val rejected = mutableListOf<CashWeightItem>()
        for (item in items) {
            if (isValid(item)) {
                valid.add(item)
            } else {
                rejected.add(item)
            }
        }
        if (valid.isEmpty()) {
            val batch = CashWeightBatch(
                ranked = emptyList(),
                rejected = rejected,
                scheme = scheme,
                topK = topK,
                validCount = 0,
                error = CashWeightError.E_ALL_REJECTED,
            )
            lastBatch = batch
            state = CashWeightState.Failed(CashWeightError.E_ALL_REJECTED)
            return state
        }
        val maxCount = valid.maxByOrNull { it.count }?.count ?: 0
        val ranked = scoreAndSort(valid, scheme, maxCount, topK)
        val batch = CashWeightBatch(
            ranked = ranked,
            rejected = rejected,
            scheme = scheme,
            topK = topK,
            validCount = valid.size,
            error = CashWeightError.OK,
        )
        lastBatch = batch
        state = if (rejected.isEmpty()) CashWeightState.Ready(batch) else CashWeightState.Degraded(batch)
        return state
    }

    /** 条目合法性：枚数非负，成色有限且落在 [0,1]；任一不满足即入 rejected 留痕。 */
    private fun isValid(item: CashWeightItem): Boolean {
        if (item.count < 0) return false
        if (!item.fineness.isFinite()) return false
        return item.fineness >= 0.0 && item.fineness <= 1.0
    }

    /** 计分：枚数按本批最大枚数归一，成色本身已是比值；两部分相加为总分。 */
    private fun scoreAndSort(
        valid: List<CashWeightItem>,
        scheme: CashWeightScheme,
        maxCount: Long,
        topK: Int,
    ): List<CashWeightRanked> {
        val scored = valid.map { item ->
            val countNorm = if (maxCount > 0) item.count.toDouble() / maxCount.toDouble() else 0.0
            val countPart = scheme.countCoef * countNorm
            val finenessPart = scheme.finenessCoef * item.fineness
            val contribution = CashWeightContribution(
                countPart = countPart,
                finenessPart = finenessPart,
                total = countPart + finenessPart,
            )
            CashWeightRanked(
                item = item,
                score = contribution.total,
                contribution = contribution,
                rank = 0,
            )
        }
        // 同分按编号升序兜底：字典序确定，避免哈希序导致同批排序漂移。
        val ordered = scored.sortedWith(
            compareByDescending<CashWeightRanked> { it.score }.thenBy { it.item.id }
        )
        val sliced = ordered.take(topK)
        return sliced.mapIndexed { index, ranked ->
            ranked.copy(rank = index + 1)
        }
    }

    private fun switchScheme(scheme: CashWeightScheme): CashWeightState {
        pendingScheme = scheme
        return state
    }

    private fun fail(error: CashWeightError): CashWeightState {
        lastBatch = null
        state = CashWeightState.Failed(error)
        return state
    }

    private fun reset(): CashWeightState {
        lastBatch = null
        state = CashWeightState.Idle
        return state
    }

    /** 最近一批结果供统计件取用；无记录返回 null，由 Stats 兜底。 */
    fun lastBatch(): CashWeightBatch? = lastBatch

    /** 当前默认方案直读；供展示层标注本次榜单口径。 */
    fun currentScheme(): CashWeightScheme = pendingScheme

    /** 合法条目直读分数；空态返回 0.0，避免上层拆箱判空。 */
    fun topScore(): Double = lastBatch?.ranked?.firstOrNull()?.score ?: 0.0

    /** 榜内编号直出：按名次顺序，供上层下拉与对照展示。 */
    fun rankedIds(): List<String> = lastBatch?.ranked?.map { it.item.id } ?: emptyList()

    /** 驳回条目数直读：空批记 0，便于统计件单列降级比例。 */
    fun rejectedCount(): Int = lastBatch?.rejected?.size ?: 0

    /** 榜首贡献占比：总分非零时按两段归一；总分零或空态返回零占比，避免除零。 */
    fun topShare(): CashWeightShare {
        val top = lastBatch?.ranked?.firstOrNull() ?: return CashWeightShare(0.0, 0.0)
        val total = top.contribution.total
        if (total <= CashWeightRules.EPSILON) return CashWeightShare(0.0, 0.0)
        return CashWeightShare(
            countShare = top.contribution.countPart / total,
            finenessShare = top.contribution.finenessPart / total,
        )
    }
}
