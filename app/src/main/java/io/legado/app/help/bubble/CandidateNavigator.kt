package io.legado.app.help.bubble

/**
 * 候选「还有 N 种解释」循环 / 列表导航（切片-02 §4 候选切换：气泡顶部一行「还有 N 种解释」，
 * 点击循环或弹列表）。
 *
 * - [remaining] 为除当前项外的候选数；[remainingLabel] 即气泡顶部那一行文案；
 * - [next] / [prev] 在候选间循环（首尾相接），空表返回 null；
 * - [select] 按裸 [BubbleCandidate.query] 定位，点选列表条目后重置当前下标；
 * - 本导航只做纯状态切换，不回查字典；重查由上层拿 [BubbleCandidate.query] 走解析链。
 */
class BubbleCandidateCycle(
    val candidates: List<BubbleCandidate>,
    private var currentIndex: Int = 0,
) {
    /** 候选总数。 */
    val size: Int get() = candidates.size

    /** 当前下标（循环切换后的位置）；空表恒为 0。 */
    val index: Int get() = currentIndex

    /** 除当前项外还可切换的解释数。 */
    val remaining: Int get() = (size - 1).coerceAtLeast(0)

    /** 当前聚焦候选；空表返回 null。 */
    val current: BubbleCandidate? get() = candidates.getOrNull(currentIndex)

    /** 顶部一行文案：多候选「还有 N 种解释」；唯一 / 无候选「仅此一种解释」。 */
    val remainingLabel: String
        get() = when {
            size <= 1 -> "仅此一种解释"
            else -> "还有 $remaining 种解释"
        }

    /** 右切下一条（循环）；空表返回 null。 */
    fun next(): BubbleCandidate? {
        if (candidates.isEmpty()) return null
        currentIndex = (currentIndex + 1) % candidates.size
        return current
    }

    /** 左切上一条（循环）；空表返回 null。 */
    fun prev(): BubbleCandidate? {
        if (candidates.isEmpty()) return null
        currentIndex = (currentIndex - 1 + candidates.size) % candidates.size
        return current
    }

    /** 按裸 query 找下标；无匹配返回 -1。 */
    fun indexOf(query: String): Int = candidates.indexOfFirst { it.query == query }

    /** 点选列表条目：按裸 query 定位并设为当前项；无匹配返回 null，不改动当前下标。 */
    fun select(query: String): BubbleCandidate? {
        val i = indexOf(query)
        if (i < 0) return null
        currentIndex = i
        return current
    }
}
