package io.legado.app.core.cache

/**
 * 章节缓存淘汰决策纯函数内核（零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：缓存该留哪几章、该先丢哪几章，是由「字节预算、当前章位置、保护窗口、
 * 收藏集、最近访问序」五项输入推出的规则判定；不触碰磁盘、网络、全局缓存实例，也不做
 * 真实 IO。接线层把现状快照归一成本件的 [EvictRequest] 后注入，本件不 import `android.*`、
 * `androidx.*` 与 `io.legado.app.ui.*`。
 *
 * 〔判定口径〕
 * - 保护项永不淘汰：当前章前后各 N 章，以及收藏章，一律不进淘汰队列。
 * - 淘汰按 LRU：可淘汰项按最近访问序升序（最久未用在前），同序时按章节序号升序兜底，
 *   保证同输入两次决策逐序一致（确定性，不依赖哈希表迭代序）。
 * - 水位线：占用降到预算 × [WATERLINE_RATIO] 即停；硬预算内的温和修剪与超预算的压力
 *   淘汰分别落到 [EvictReason.LRU_OLDEST] 与 [EvictReason.OVER_WATERLINE]。
 * - 一切非法输入走 sealed 结论分支，禁 `null`、禁默认值兜底、禁静默降级、禁空白态。
 */
object ChapterCacheEvictor {

    /**
     * 水位线系数（闭区间 (0,1]）：占用 ≤ 预算 × 该系数即停止淘汰。
     *
     * 为什么是 0.9：留一成余量吸收翻章时的小幅波动，避免刚腾出空间又被下一章顶回红线；
     * 系数集中此处定义，分支内不散落魔法数。规格切片只给了峰值预算口径，未给水位线，
     * 0.9 为本件推演兜底档位，B 段可按真实阅读样本复核。
     */
    const val WATERLINE_RATIO: Float = 0.9f

    /**
     * 保护窗口兜底默认值（章）：当前章前后各 N 章受保护。
     *
     * 依据：`docs/落文-规格切片/切片-08-性能红线.md:62`「只保留前后各 3 章排版缓存，
     * 其余释放」。调用方未显式给 N 时以 3 为参照；本件决策仍以请求内传入的 N 为准。
     */
    const val DEFAULT_PROTECT_WINDOW: Int = 3

    /**
     * 预取窗口兜底默认值（章）：当前章向前 / 向后各 K 章纳入预取候选。
     *
     * 依据：`docs/落文-规格切片/切片-08-性能红线.md:12`「预载前后各一章的排版缓存」。
     * 同样只作参照默认值，决策口径以请求内传入的 K 为准。
     */
    const val DEFAULT_PREFETCH_WINDOW: Int = 1

    /**
     * 单条缓存项快照；字段只读，本件绝不就地修改入参集合。
     *
     * @param chapterIndex 章节序号（全书内递增，可负号保留位号，不参与本件合法性校验）
     * @param bytes 该章排版缓存占用字节数；负数落 [EvictVerdict.InvalidItem]
     * @param lastAccessSeq 最近访问序：数值越小越久未用；同序时按 [chapterIndex] 兜底排序
     */
    data class CacheItem(
        val chapterIndex: Int,
        val bytes: Long,
        val lastAccessSeq: Long,
    )

    /**
     * 一次淘汰评估的输入快照；集合入参在件内复制后操作，调用方原集合不被改写。
     *
     * @param items 现有缓存项清单；件内复制后排序与筛选，不就地改原表
     * @param budgetBytes 缓存字节预算（硬上限）；≤ 0 落 [EvictVerdict.InvalidBudget]
     * @param currentChapter 当前阅读章序号；不在缓存时结论留痕「当前章未缓存」
     * @param prefetchWindowK 预取窗口 K：当前章向前 / 向后各 K 章；为负落 [EvictVerdict.InvalidWindow]
     * @param protectWindowN 保护窗口 N：当前章前后各 N 章；为负落 [EvictVerdict.InvalidWindow]
     * @param favoriteChapters 已收藏章序号集；收藏章视同保护项，永不淘汰
     */
    data class EvictRequest(
        val items: List<CacheItem>,
        val budgetBytes: Long,
        val currentChapter: Int,
        val prefetchWindowK: Int,
        val protectWindowN: Int,
        val favoriteChapters: Set<Int>,
    )

    /**
     * 淘汰队列中的一条：章序号 + 字节数 + 淘汰原因。
     *
     * @param chapterIndex 被淘汰章序号
     * @param bytes 该章释放字节数
     * @param reason 淘汰原因（见 [EvictReason]），标签可直接回源展示
     */
    data class EvictedEntry(
        val chapterIndex: Int,
        val bytes: Long,
        val reason: EvictReason,
    )

    /**
     * 淘汰原因枚举：两条路径互斥，标签集中此处供展示与回源，不在分支里拼字符串。
     */
    enum class EvictReason(val label: String) {
        /** 久未用：占用未超硬预算、仅在水位线以上做温和 LRU 修剪。 */
        LRU_OLDEST("久未用"),

        /** 超量水位：初始占用已超硬预算，按 LRU 顺序承压淘汰非保护项。 */
        OVER_WATERLINE("超量水位"),
    }

    /**
     * 淘汰决策封闭结论：正常腾出 / 保护项超额 / 预算非法 / 项非法 / 单章超预算 / 窗口非法。
     * 六态互斥，禁 `null`、禁静默降级到默认动作。
     */
    sealed interface EvictVerdict {

        /**
         * 正常结论：已按 LRU 腾出空间，并给出预取清单。
         *
         * @param evictions 淘汰顺序列表（最久未用在前）；每项带淘汰原因
         * @param occupiedBytesAfter 淘汰后剩余占用字节数；≤ 预算 × [WATERLINE_RATIO]
         * @param prefetchChapters 当前章向前 / 向后各 K 章中未缓存的章序号，升序去重
         * @param currentChapterCached 当前章是否已在缓存内；false 时 [note] 留痕
         * @param note 留痕说明；当前章未缓存时为「当前章未缓存」，否则为 `null`
         */
        data class Freed(
            val evictions: List<EvictedEntry>,
            val occupiedBytesAfter: Long,
            val prefetchChapters: List<Int>,
            val currentChapterCached: Boolean,
            val note: String?,
        ) : EvictVerdict

        /**
         * 保护项超额：剩余保护项 alone 已超过硬预算，本件不淘汰任何项，给出超出量。
         *
         * @param protectedBytes 保护项合计字节数（收藏章 + 前后 N 章）
         * @param overBudgetBytes 超出硬预算的字节数（protectedBytes - budgetBytes）
         * @param reason 超额原因短句，可直接回源展示
         */
        data class ProtectedOverflow(
            val protectedBytes: Long,
            val overBudgetBytes: Long,
            val reason: String,
        ) : EvictVerdict

        /** 预算非法：budgetBytes ≤ 0；本态不做任何淘汰判断。 */
        data class InvalidBudget(val budgetBytes: Long, val reason: String) : EvictVerdict

        /** 项非法：存在字节数为负的缓存项；列出首个非法项序号与字节数。 */
        data class InvalidItem(val chapterIndex: Int, val bytes: Long, val reason: String) : EvictVerdict

        /** 单章超预算：任一单章字节数 > 硬预算，腾出空间也放不下，单列该章。 */
        data class SingleChapterOverBudget(
            val chapterIndex: Int,
            val bytes: Long,
            val budgetBytes: Long,
            val reason: String,
        ) : EvictVerdict

        /** 窗口非法：K 或 N 为负；本态不做任何淘汰判断。 */
        data class InvalidWindow(val prefetchWindowK: Int, val protectWindowN: Int, val reason: String) : EvictVerdict
    }

    /**
     * 评估一次淘汰决策：纯函数、确定性；同输入两次返回逐序一致，不就地改入参。
     *
     * 校验顺序：窗口 → 预算 → 项字节 → 单章超预算 → 保护超额 → 正常 LRU 淘汰；
     * 前一条命中即返回对应 sealed 分支，不再往下推演。
     */
    fun decide(request: EvictRequest): EvictVerdict {
        // 入参复制：清单与收藏集都另建容器，后续排序 / 筛选不碰调用方原集合。
        val items = request.items.map { it.copy() }
        val favorites = request.favoriteChapters.toSet()

        // ① 窗口非法：K / N 为负，保护与预取范围都无从定义，先于一切数值判断。
        if (request.prefetchWindowK < 0 || request.protectWindowN < 0) {
            return EvictVerdict.InvalidWindow(
                prefetchWindowK = request.prefetchWindowK,
                protectWindowN = request.protectWindowN,
                reason = "预取窗口 K 与保护窗口 N 均不可为负",
            )
        }

        // ② 预算非法：预算不是正数，占用与水位线无从比较。
        if (request.budgetBytes <= 0) {
            return EvictVerdict.InvalidBudget(
                budgetBytes = request.budgetBytes,
                reason = "缓存预算必须为正数字节",
            )
        }

        // ③ 项非法：任一缓存项字节为负，占用合计无意义，先剔出。
        val badItem = items.firstOrNull { it.bytes < 0 }
        if (badItem != null) {
            return EvictVerdict.InvalidItem(
                chapterIndex = badItem.chapterIndex,
                bytes = badItem.bytes,
                reason = "缓存项字节数不可为负",
            )
        }

        // ④ 单章超预算：腾出任何空间都放不下这一章，先单列。
        val overSized = items.firstOrNull { it.bytes > request.budgetBytes }
        if (overSized != null) {
            return EvictVerdict.SingleChapterOverBudget(
                chapterIndex = overSized.chapterIndex,
                bytes = overSized.bytes,
                budgetBytes = request.budgetBytes,
                reason = "单章字节数已超过硬预算，淘汰其余项也无法容纳",
            )
        }

        val budget = request.budgetBytes
        val protectN = request.protectWindowN
        val current = request.currentChapter
        val cachedIndexes = items.map { it.chapterIndex }.toSet()

        // 保护判定：收藏章，或落在当前章前后 protectN 章之内。
        fun isProtected(item: CacheItem): Boolean {
            if (item.chapterIndex in favorites) return true
            val distance = if (item.chapterIndex >= current) item.chapterIndex - current
            else current - item.chapterIndex
            return distance <= protectN
        }

        val protectedBytes = items.filter { isProtected(it) }.sumOf { it.bytes }

        // ⑤ 保护项超额：保护项合计已超硬预算，非保护项全部腾出也补不回这个缺口；
        //    按口径不淘汰任何项，只给超出量。
        if (protectedBytes > budget) {
            return EvictVerdict.ProtectedOverflow(
                protectedBytes = protectedBytes,
                overBudgetBytes = protectedBytes - budget,
                reason = "保护项（收藏章 + 当前章前后各 $protectN 章）合计已超预算，保护项不可淘汰",
            )
        }

        // ⑥ 正常 LRU 淘汰：可淘汰项按访问序升序，同序按章序号升序兜底，保证确定性。
        val threshold = (budget * WATERLINE_RATIO).toLong()
        val evictable = items
            .filter { !isProtected(it) }
            .sortedWith(compareBy({ it.lastAccessSeq }, { it.chapterIndex }))
            .toMutableList()

        var occupied = items.sumOf { it.bytes }
        val initialOccupied = occupied
        val hardPressure = initialOccupied > budget
        val evictions = mutableListOf<EvictedEntry>()

        while (occupied > threshold && evictable.isNotEmpty()) {
            val victim = evictable.removeAt(0)
            occupied -= victim.bytes
            evictions += EvictedEntry(
                chapterIndex = victim.chapterIndex,
                bytes = victim.bytes,
                reason = if (hardPressure) EvictReason.OVER_WATERLINE else EvictReason.LRU_OLDEST,
            )
        }

        // 预取清单：当前章前后各 K 章邻居中未缓存者，升序去重；当前章本身不计入邻居。
        val k = request.prefetchWindowK
        val prefetch = ((current - k) until current)
            .plus((current + 1)..(current + k))
            .filter { it !in cachedIndexes }
            .distinct()
            .sorted()
            .toList()

        val currentCached = current in cachedIndexes
        val note = if (currentCached) null else "当前章未缓存"

        return EvictVerdict.Freed(
            evictions = evictions.toList(),
            occupiedBytesAfter = occupied,
            prefetchChapters = prefetch,
            currentChapterCached = currentCached,
            note = note,
        )
    }
}
