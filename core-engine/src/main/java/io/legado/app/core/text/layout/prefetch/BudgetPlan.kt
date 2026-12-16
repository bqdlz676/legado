package io.legado.app.core.text.layout.prefetch

/**
 * 预算分配只读回执。
 *
 * @property selected 入选键，按优先级降序，同分按稳定串兜底；去重后顺序保持首次出现。
 * @property invalid 预算上限非法（maxPages ≤0 或 maxBytes ≤0）时为 true，入选为空。
 * @property byteCapped 字节预算先于条数耗尽，按字节截断。
 * @property pageCapped 条数预算先于字节耗尽，按条数截断。
 * @property selectedBytes 入选总字节；单页字节由调用方给定。
 */
data class PlanResult(
    val selected: List<PrefetchKey>,
    val invalid: Boolean,
    val byteCapped: Boolean,
    val pageCapped: Boolean,
    val selectedBytes: Long,
)

/**
 * 按优先级降序做预取预算分配：先吃优先级最高的，条数或字节任一先耗尽即截断。
 *
 * 为什么预算与评分分离：评分只看远近与方向，预算要同时受可用条数与内存字节两道闸；
 * 同一优先级序列在不同内存档位下入选集合不同，截断标记回执给上层记账与回放。
 */
object BudgetPlan {

    /**
     * 分配预取名额。
     *
     * @param candidates 候选键；非法键与重复键先剔除。
     * @param priorities 各键评分；缺评分按 0 分兜底。
     * @param maxPages 最多预取页数；≤0 判非法返空。
     * @param maxBytes 最多预取字节；≤0 判非法返空。
     * @param pageBytes 单页字节；≤0 时按 0 计，不触发字节截断。
     */
    fun plan(
        candidates: List<PrefetchKey>,
        priorities: Map<PrefetchKey, PriorityScore>,
        maxPages: Int,
        maxBytes: Long,
        pageBytes: Long,
    ): PlanResult {
        if (maxPages <= 0 || maxBytes <= 0) {
            return PlanResult(selected = emptyList(), invalid = true, byteCapped = false, pageCapped = false, selectedBytes = 0L)
        }

        val valid = candidates.filterNot { it.invalid }.distinctBy { it.stableString() }
        val ranked = valid.sortedWith(
            compareByDescending<PrefetchKey> { priorities[it]?.score ?: 0.0 }
                .thenBy { it.stableString() },
        )

        val selected = mutableListOf<PrefetchKey>()
        var selectedBytes = 0L
        var byteCapped = false
        var pageCapped = false

        for (key in ranked) {
            if (selected.size >= maxPages) {
                pageCapped = true
                break
            }
            val cost = if (pageBytes > 0) pageBytes else 0L
            if (selectedBytes + cost > maxBytes) {
                byteCapped = true
                break
            }
            selected += key
            selectedBytes += cost
        }

        // 走到末尾仍有余量：两道闸都没触到，不打截断标。
        return PlanResult(
            selected = selected,
            invalid = false,
            byteCapped = byteCapped,
            pageCapped = pageCapped,
            selectedBytes = selectedBytes,
        )
    }
}
