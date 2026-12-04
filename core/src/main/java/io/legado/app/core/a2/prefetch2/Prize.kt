package io.legado.app.core.a2.prefetch2

import kotlin.math.abs

/**
 * 候选章相对当前章的方位：顺翻侧、回翻侧、同章兜底。
 *
 * 为什么分三型而不是只算距离：预取权重首先取决于「读者接下来往哪边翻」，距离近
 * 但方向相反的章，优先级仍低于方向一致的远章；方位是第一档，距离是第二档修正。
 */
enum class PreferSide {
    FORWARD,
    BACKWARD,
    FAR,
}

/**
 * 一条参评候选：方位、评分、是否已在缓存内。
 *
 * @param cached 已在缓存内的章跳过主动预取，仍留在清单里供上层核对命中。
 */
data class PrizeEntry(
    val index: Int,
    val side: PreferSide,
    val score: Double,
    val cached: Boolean,
)

/**
 * 优先级排序回执：active 在前、cached 在后的条目序列，以及缓存命中计数。
 */
data class PrizeResult(
    val entries: List<PrizeEntry>,
    val cachedCount: Long,
)

/**
 * 预取优先级：下一章 > 上一章 > 远处。
 *
 * 为什么权重写成具名常量而不是散在算式里：三档权重是阅读行为统计出来的经验
 * 口径，后续调参只改常量；散在打分式里会让每次调参都要重读整段排序逻辑。
 */
object Prize {

    /** 下一章权重最高：顺翻是主阅读方向，读者翻到即看，预取回报最大。 */
    const val WEIGHT_NEXT: Double = 100.0

    /** 上一章次之：回翻确实发生，但频次与紧急度都低于顺翻，故权重打折。 */
    const val WEIGHT_PREV: Double = 60.0

    /** 远处兜底权重最低：前后章都排完后再补位，只保证不至于全书无缓存。 */
    const val WEIGHT_FAR: Double = 10.0

    /** 每远一章扣减的分数：同方位内越近越优先，衰减幅度小于档间权重差。 */
    const val DISTANCE_DECAY: Double = 5.0

    /**
     * 对候选章打分排序。
     *
     * @param candidates 候选章下标；调用方保证落在全书范围内
     * @param cached 已在缓存内的章下标集合；命中即标 cached 并退到序列尾部
     * @param currentIndex 当前章下标，用于判方位与算距离
     */
    fun rank(candidates: List<Int>, cached: Set<Int>, currentIndex: Int): PrizeResult {
        val entries = candidates.map { index ->
            val side = sideOf(index, currentIndex)
            val distance = abs(index - currentIndex)
            val base = when (side) {
                PreferSide.FORWARD -> WEIGHT_NEXT
                PreferSide.BACKWARD -> WEIGHT_PREV
                PreferSide.FAR -> WEIGHT_FAR
            }
            val score = base - DISTANCE_DECAY * distance
            PrizeEntry(
                index = index,
                side = side,
                score = score,
                cached = index in cached,
            )
        }

        // 未缓存的按评分降序排前面；已缓存的不占主动预取名额，整体退到尾部，
        // 尾部内部仍按评分排，方便上层决定是否需要补刷缓存。
        val active = entries.filterNot { it.cached }.sortedByDescending { it.score }
        val warm = entries.filter { it.cached }.sortedByDescending { it.score }
        val cachedCount = entries.count { it.cached }.toLong()

        return PrizeResult(entries = active + warm, cachedCount = cachedCount)
    }

    /** 判方位：下标大于当前为顺翻侧，小于为回翻侧，相等为同章兜底。 */
    private fun sideOf(index: Int, currentIndex: Int): PreferSide = when {
        index > currentIndex -> PreferSide.FORWARD
        index < currentIndex -> PreferSide.BACKWARD
        else -> PreferSide.FAR
    }
}
