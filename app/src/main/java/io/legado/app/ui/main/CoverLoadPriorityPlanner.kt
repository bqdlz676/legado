package io.legado.app.ui.main

/**
 * WB285 · 封面请求出队次序纯函数规划器（零线程、零全局状态、零平台依赖）。
 *
 * 为什么归本件：可见区优先、失败重试降权、同权重稳定入队序、队列容量淘汰，都是可在纯 JVM
 * 单测内逐分支推演的纯规则；真正的封面解码、缓存命中判定、Glide 调度与视图绑定归接线层，
 * 本件只产出「下一批谁先请求、谁被淘汰」的方案快照，不就地改动入参。
 *
 * 〔纯度承诺〕不读系统时钟、不引 `Random`、不抛运行时异常、不就地改动入参；同一输入两次
 * 规划结果逐项一致（幂等）。时基与随机因子本件都不需要：入队次序由 [CoverLoadItem.enqueueSeq]
 * 显式注入，淘汰判定只看排序结果。
 *
 * 〔排序口径〕优先级键按下列次序逐档决胜（键值小者先出队）：
 *  1. 可见档位：窗口内条目档位 0，窗口外档位 1；可见区永远先于区外，与失败次数无关；
 *  2. 失败次数：同档内 [CoverLoadItem.failureCount] 少者先；失败越多越靠后（降权）；
 *  3. 入队序号：前两键并列时 [CoverLoadItem.enqueueSeq] 升序；入参顺序逆序也不影响确定序。
 *
 * 〔分域边界（W22）〕本件只算封面请求出队次序：不碰解码（归 `help/glide`）、不碰缓存
 * （归 `model/CacheBook` 与图片缓存域）、不碰下载退避（归 `ui/download`）、不碰缩放锚点几何
 * （归 `ui/image`）。各域同义机器各自独立，禁止在本件内复用其台账。
 */
object CoverLoadPriorityPlanner {

    /**
     * 规划入口：纯函数，给定可见窗口 + 条目表 + 历史失败次数，返回下次取件序列与淘汰项。
     *
     * 守卫闸按固定次序校验：容量 → 窗口越界 → 失败次数 → 空白 id → 重复 id → 已淘汰回潮；
     * 任一不过返回对应 [CoverLoadPriorityState.Rejected]，不静默夹取默认值、不降级出队。
     *
     * @param items 待规划条目表；历史失败次数已写入各条目 [CoverLoadItem.failureCount]
     * @param window 可见窗口（闭区间）；空条目表时窗口不参与越界判定，出空序列
     * @param capacity 存活队列容量上限；≤ 0 整批拒绝，默认回源 [CoverLoadPriorityLimits]
     * @param previouslyEvicted 上一轮已淘汰条目 id 集合；命中即拒绝回潮，默认空集
     * @return [CoverLoadPriorityState.Scheduled]（出队序列 + 淘汰清单）或细分拒绝态
     */
    fun plan(
        items: List<CoverLoadItem>,
        window: CoverLoadVisibleWindow,
        capacity: Int = CoverLoadPriorityLimits.DEFAULT_CAPACITY,
        previouslyEvicted: Set<String> = emptySet(),
    ): CoverLoadPriorityState {
        validateCapacity(capacity)?.let { return it }
        validateWindow(items, window)?.let { return it }
        validateFailures(items)?.let { return it }
        validateBlankIds(items)?.let { return it }
        validateDuplicates(items)?.let { return it }
        validateEvictedReflow(items, previouslyEvicted)?.let { return it }

        val ranked = items.sortedWith(
            compareBy(
                { tierOf(it, window) },
                { it.failureCount },
                { it.enqueueSeq },
            ),
        )
        val kept = ranked.take(capacity)
        val evicted = ranked.drop(capacity)
        return CoverLoadPriorityState.Scheduled(
            queue = kept,
            evicted = evicted,
            window = window,
            capacity = capacity,
        )
    }

    /** 可见档位：窗口内 0，窗口外 1；档位先于失败次数决胜。 */
    private fun tierOf(item: CoverLoadItem, window: CoverLoadVisibleWindow): Int =
        if (item.tableIndex in window.firstVisible..window.lastVisible) 0 else 1

    /** 守卫：容量必须为正；非正整批拒绝，不回夹到默认容量。 */
    private fun validateCapacity(capacity: Int): CoverLoadPriorityState.Rejected? {
        if (capacity > 0) return null
        return CoverLoadPriorityState.Rejected(
            reason = CoverLoadRejectReason.NON_POSITIVE_CAPACITY,
            reasonMessage = "队列容量 $capacity 非正，谁都进不了存活序列，整批未落地",
            rejectedItemIds = emptyList(),
        )
    }

    /** 守卫：窗口端点非负、不超条目表末位、起点不大于终点；空表不判越界。末位按条目表内
     *  [CoverLoadItem.tableIndex] 的最大值计，而非入参条数（入参可能是全表的一个子集）。 */
    private fun validateWindow(
        items: List<CoverLoadItem>,
        window: CoverLoadVisibleWindow,
    ): CoverLoadPriorityState.Rejected? {
        if (items.isEmpty()) return null
        val lastTableIndex = items.maxOf { it.tableIndex }
        val outOfBounds = window.firstVisible < 0 ||
            window.lastVisible > lastTableIndex ||
            window.firstVisible > window.lastVisible
        if (!outOfBounds) return null
        return CoverLoadPriorityState.Rejected(
            reason = CoverLoadRejectReason.VISIBLE_WINDOW_OUT_OF_BOUNDS,
            reasonMessage = "可见窗口 [${window.firstVisible}, ${window.lastVisible}] 越界" +
                "（条目表末位索引 $lastTableIndex，合法区间 0..$lastTableIndex），整批未落地",
            rejectedItemIds = emptyList(),
        )
    }

    /** 守卫：任一失败次数为负即拒绝；不回夹到 0。 */
    private fun validateFailures(items: List<CoverLoadItem>): CoverLoadPriorityState.Rejected? {
        val bad = items.firstOrNull { it.failureCount < 0 } ?: return null
        return CoverLoadPriorityState.Rejected(
            reason = CoverLoadRejectReason.NEGATIVE_FAILURE_COUNT,
            reasonMessage = "条目「${bad.id}」失败次数 ${bad.failureCount} 为负，历史计数属坏数据，整批未落地",
            rejectedItemIds = listOf(bad.id),
        )
    }

    /** 守卫：id 空白无标识可去重与回报；不造占位条目。 */
    private fun validateBlankIds(items: List<CoverLoadItem>): CoverLoadPriorityState.Rejected? {
        val blank = items.firstOrNull { it.id.isBlank() } ?: return null
        return CoverLoadPriorityState.Rejected(
            reason = CoverLoadRejectReason.BLANK_ITEM_ID,
            reasonMessage = "有条目 id 为空白，无标识可去重与回报，本次请求未入队",
            rejectedItemIds = listOf(blank.id),
        )
    }

    /** 守卫：同一 id 出现两次即拒绝重复占位；重复组按首次出现顺序回报。 */
    private fun validateDuplicates(items: List<CoverLoadItem>): CoverLoadPriorityState.Rejected? {
        val seen = LinkedHashSet<String>()
        val duplicated = LinkedHashSet<String>()
        for (item in items) {
            if (!seen.add(item.id)) duplicated.add(item.id)
        }
        if (duplicated.isEmpty()) return null
        return CoverLoadPriorityState.Rejected(
            reason = CoverLoadRejectReason.DUPLICATE_ITEM_ID,
            reasonMessage = "条目 ${duplicated.joinToString("、")} 重复请求，已在队列 / 淘汰台账内，拒绝二次占位",
            rejectedItemIds = duplicated.toList(),
        )
    }

    /** 守卫：已淘汰条目再次请求即拒绝回潮；不把淘汰条目塞回队列。 */
    private fun validateEvictedReflow(
        items: List<CoverLoadItem>,
        previouslyEvicted: Set<String>,
    ): CoverLoadPriorityState.Rejected? {
        if (previouslyEvicted.isEmpty()) return null
        val reflow = items.filter { it.id in previouslyEvicted }
        if (reflow.isEmpty()) return null
        return CoverLoadPriorityState.Rejected(
            reason = CoverLoadRejectReason.EVICTED_RE_REQUESTED,
            reasonMessage = "条目 ${reflow.joinToString("、") { it.id }} 已被淘汰后再请求，拒绝回潮",
            rejectedItemIds = reflow.map { it.id },
        )
    }
}
