package io.legado.app.ui.rss

/**
 * RSS 订阅文章列表排序与置顶纯函数机器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 排序层级（自上而下，上层并列才交下层）：
 * 1. 置顶层：[FeedOrderKey.PINNED_FIRST] 与 [FeedOrderKey.UNREAD_FIRST] 下置顶文章恒在最前；
 *    [FeedOrderKey.TIME_DESC] 为纯时间口径，置顶不跳层。
 * 2. 键层：时间倒序键不再分层；未读优先键组内未读在前；置顶优先键组内不再分层。
 * 3. 时间层：发布时间大者在前（倒序）。
 * 4. 稳定兜底：时间相同按 id 字典序升序；不依赖排序算法本身的稳定性，也不依赖 hash 序。
 *
 * 守卫顺序：空列表 → 重复 id → 负时间戳；任一闸不过即终结，不再进入排序分支。重复 id 整批拒绝，
 * 不静默去重；负时间戳整批拒绝；非法键名整批拒绝，不回退默认键。
 *
 * 纯度承诺：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果逐项一致（幂等）。
 */
object FeedOrderMachine {

    /**
     * 排序入口：枚举键直传，守卫校验后出封闭结论。
     *
     * @param articles 待排文章快照（入参列表本身不被改写）
     * @param key 排序键枚举
     * @return 排序 / 空列表 / 拒绝三态之一
     */
    fun order(articles: List<FeedOrderArticle>, key: FeedOrderKey): FeedOrderState {
        if (articles.isEmpty()) {
            return FeedOrderState.EmptyList
        }

        findDuplicateIds(articles)?.let { duplicates ->
            return FeedOrderState.Rejected(
                reason = FeedOrderRejectReason.DUPLICATE_ID,
                reasonText = "存在重复文章 id：${duplicates.joinToString("、")}，整批未排序",
                duplicateIds = duplicates,
            )
        }

        findNegativeTime(articles)?.let { bad ->
            return FeedOrderState.Rejected(
                reason = FeedOrderRejectReason.NEGATIVE_TIME,
                reasonText = "文章「${bad.id}」发布时间 ${bad.publishTime} 小于下界 " +
                    "${FeedOrderLimits.MIN_PUBLISH_TIME}，整批未排序",
            )
        }

        val comparator = compareByKey(key)
        val ordered = articles.sortedWith(comparator)
        return FeedOrderState.Sorted(
            orderedIds = ordered.map { it.id },
            key = key,
        )
    }

    /**
     * 排序入口（键名）：先解析键名，非法键名整批拒绝，不静默回退默认键；解析成功转交 [order]。
     *
     * @param articles 待排文章快照
     * @param keyName 排序键原始名（大小写敏感，须与 [FeedOrderKey] 枚举名一致）
     */
    fun orderByName(articles: List<FeedOrderArticle>, keyName: String?): FeedOrderState {
        val key = FeedOrderKey.fromName(keyName) ?: return FeedOrderState.Rejected(
            reason = FeedOrderRejectReason.INVALID_KEY,
            reasonText = "排序键「$keyName」不在三键枚举内（时间倒序/未读优先/置顶优先）",
            invalidKey = keyName,
        )
        return order(articles, key)
    }

    /**
     * 事件入口：排序 / 换键统一走 [order]；机器不持有历史台账，换键所需快照由入参给出。
     *
     * @param articles 当前文章快照
     * @param event 排序或切换键事件
     */
    fun apply(articles: List<FeedOrderArticle>, event: FeedOrderEvent): FeedOrderState =
        when (event) {
            is FeedOrderEvent.SortByKey -> order(articles, event.key)
            is FeedOrderEvent.SwitchKey -> order(articles, event.key)
        }

    /** 重复 id 闸：同批快照内出现多次的 id 按首次重复出现顺序列出；无重复返回 `null`。 */
    private fun findDuplicateIds(articles: List<FeedOrderArticle>): List<String>? {
        val seen = LinkedHashSet<String>()
        val duplicates = LinkedHashSet<String>()
        articles.forEach { article ->
            if (!seen.add(article.id)) {
                duplicates.add(article.id)
            }
        }
        return duplicates.toList().ifEmpty { null }
    }

    /** 负时间戳闸：返回首个时间戳越下界的文章；无越界返回 `null`。 */
    private fun findNegativeTime(articles: List<FeedOrderArticle>): FeedOrderArticle? =
        articles.firstOrNull { it.publishTime < FeedOrderLimits.MIN_PUBLISH_TIME }

    /** 比较链装配：置顶层 → 键层 → 时间倒序 → id 字典序兜底。 */
    private fun compareByKey(key: FeedOrderKey): Comparator<FeedOrderArticle> = Comparator { a, b ->
        pinnedCompare(a, b, key)
            .ifZero { keyLayer(a, b, key) }
            .ifZero { b.publishTime.compareTo(a.publishTime) }
            .ifZero { a.id.compareTo(b.id) }
    }

    /** 置顶比较：非纯时间口径下置顶恒在前；纯时间口径返回 0，交键层与时间层。 */
    private fun pinnedCompare(a: FeedOrderArticle, b: FeedOrderArticle, key: FeedOrderKey): Int {
        if (key == FeedOrderKey.TIME_DESC) return 0
        return when {
            a.isPinned == b.isPinned -> 0
            a.isPinned -> -1
            else -> 1
        }
    }

    /** 键层比较：未读优先组内未读在前；其余键在本层不区分。 */
    private fun keyLayer(a: FeedOrderArticle, b: FeedOrderArticle, key: FeedOrderKey): Int =
        when (key) {
            FeedOrderKey.UNREAD_FIRST -> when {
                a.isRead == b.isRead -> 0
                !a.isRead -> -1
                else -> 1
            }
            FeedOrderKey.TIME_DESC, FeedOrderKey.PINNED_FIRST -> 0
        }

    /** 比较链短路：当前层非零即采用，为零才交下一层。 */
    private inline fun Int.ifZero(next: () -> Int): Int = if (this == 0) next() else this
}
