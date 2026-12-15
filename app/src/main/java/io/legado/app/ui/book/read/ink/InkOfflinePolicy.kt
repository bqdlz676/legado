package io.legado.app.ui.book.read.ink

/**
 * 离线 / 载章失败时的兜底裁决（长计划 N-022）。
 *
 * 为什么单独成件而不是塞进 [InkTextPageResolver]：解析器只看「书 / 章 / 页有没有」，
 * 它拿不到网络与错误，把错误硬塞进去会让每次翻页都多判一次无关入参；
 * 本件是「已知这一章载入失败」之后的第二层裁决，只被失败回调调用。
 *
 * 四条裁决（覆盖所有组合，不含空结果而不提示的洞）：
 *  1. 在线且无错 → [Outcome.None]，上层不叠任何横幅；
 *  2. 在线但有错 → [Outcome.Retry]：书源临时失败，给一次重试，文案不提「网络」以免误导；
 *  3. 离线且有缓存页 → [Outcome.ReadingCache]：直接读缓存，顶部只提示「离线读缓存」，
 *     不给重试按钮（点了也没用，用户会以为坏了）；
 *  4. 离线且无缓存 → [Outcome.NoCache]：整页两行 + 重试入口，恢复网络后可续读。
 *
 * 为什么不把「离线」做成禁用态、把正文藏掉：已缓存的章在断网时完全可以读，
 * 藏掉等于用户花钱下的书白下——这是「降级不许砍功能」的直接落点。
 */
object InkOfflinePolicy {

    const val BANNER_READING_CACHE = "离线 · 正在读已缓存的部分"
    const val BANNER_RETRY = "这一章没能载入"
    const val DETAIL_RETRY = "书源暂时没响应，重试一次；连续失败可换源再试"

    const val TITLE_NO_CACHE = "这一章没有缓存"
    const val DETAIL_NO_CACHE = "现在没有网络，本章也没下载过；联网后回到本章即可续读"

    /** 兜底裁决结果。 */
    sealed interface Outcome {
        /** 无需提示。 */
        data object None : Outcome

        /** 顶部横幅 + 重试入口（在线失败）。 */
        data object Retry : Outcome

        /** 顶部横幅，转读缓存，不给重试（离线有缓存）。 */
        data class ReadingCache(val cachedPageCount: Int) : Outcome

        /** 整页空态 + 重试（离线无缓存）。 */
        data object NoCache : Outcome
    }

    /**
     * @param online 宿主网络判定（真值来自宿主，本件不查网络，保证可离线单测）。
     * @param cachedPageCount 本章已缓存可读页数；0 表示没有缓存。
     * @param failed 最近一次载章是否失败。
     */
    fun decide(online: Boolean, cachedPageCount: Int, failed: Boolean): Outcome {
        val cached = cachedPageCount.coerceAtLeast(0)
        // 触发条件是「失败」而不是「离线」：离线但本章已在手（没触发载入）就是正常阅读，
        // 此时弹「离线」横幅等于把无故障状态报成故障。
        return when {
            !failed -> Outcome.None
            online -> Outcome.Retry
            cached > 0 -> Outcome.ReadingCache(cached)
            else -> Outcome.NoCache
        }
    }

    /** 横幅文案（[Outcome.None] 返回 null，调用方据此不建横幅节点）。 */
    fun bannerOf(outcome: Outcome): String? = when (outcome) {
        Outcome.None -> null
        Outcome.Retry -> BANNER_RETRY
        is Outcome.ReadingCache -> BANNER_READING_CACHE
        Outcome.NoCache -> null
    }

    /** 整页空态文案（只有 [Outcome.NoCache] 需要；其余返回 null，避免与正文同屏抢注意力）。 */
    fun hintOf(outcome: Outcome): InkEmptyStates.InkEmptyHint? = when (outcome) {
        Outcome.NoCache -> InkEmptyStates.InkEmptyHint(
            kind = InkTextPageState.NoChapter,
            title = TITLE_NO_CACHE,
            detail = DETAIL_NO_CACHE,
            retryable = true,
        )
        else -> null
    }

    /** 重试入口是否该出现：只有「在线失败」与「离线无缓存」给，读缓存与正常态不给。 */
    fun retryVisible(outcome: Outcome): Boolean =
        outcome is Outcome.Retry || outcome is Outcome.NoCache
}
