package io.legado.app.core.text.layout.prefetch
import kotlin.math.abs

/**
 * 缓存淘汰次序只读回执。
 *
 * @property evictOrder 可淘汰键，离当前页距离由远到近；最远的先被踢。
 * @property pinnedKept 受保护未入选淘汰的键：当前页与固定钉住项。
 * @property empty 缓存为空时为 true；此时淘汰次序与保护清单均为空。
 */
data class EvictResult(
    val evictOrder: List<PrefetchKey>,
    val pinnedKept: List<PrefetchKey>,
    val empty: Boolean,
)

/**
 * 淘汰次序裁决：按离当前页距离降序，当前页与钉住项永不进入淘汰清单。
 *
 * 为什么保护当前页：缓存吃紧时若把正在看的页踢掉，翻回当下帧要重建排版，观感卡顿；
 * 钉住项由上层指定（如目录邻页、书签锚点）。距离口径与优先级层一致，跨章权重高于章内偏移。
 */
object EvictOrder {

    /** 章距权重：与 [Priority] 同口径，保证远近排序在两层之间不漂移。 */
    private const val CHAPTER_WEIGHT = 1000

    /**
     * 给出淘汰次序。
     *
     * @param cached 当前缓存键。
     * @param currentKey 正在看的页；永不淘汰。
     * @param pinned 固定钉住键；永不淘汰。
     */
    fun evictOrder(
        cached: List<PrefetchKey>,
        currentKey: PrefetchKey,
        pinned: Set<PrefetchKey>,
    ): EvictResult {
        if (cached.isEmpty()) return EvictResult(evictOrder = emptyList(), pinnedKept = emptyList(), empty = true)

        val protected = pinned + currentKey
        val distinct = cached.distinctBy { it.stableString() }
        val eligible = distinct.filterNot { protected.contains(it) }
        val kept = distinct.filter { protected.contains(it) }

        val order = eligible.sortedWith(
            compareByDescending<PrefetchKey> { distance(it, currentKey) }
                .thenBy { it.stableString() },
        )

        return EvictResult(
            evictOrder = order,
            pinnedKept = kept,
            empty = false,
        )
    }

    /** 距离：跨章按章权重折算，同章按页偏移；与优先级层口径一致。 */
    private fun distance(key: PrefetchKey, currentKey: PrefetchKey): Int {
        if (key.invalid || currentKey.invalid) return Int.MAX_VALUE
        return abs(key.chapterIndex - currentKey.chapterIndex) * CHAPTER_WEIGHT +
            abs(key.pageOrdinal - currentKey.pageOrdinal)
    }
}
