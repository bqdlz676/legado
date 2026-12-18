package io.legado.app.core.accessibility

/**
 * 可访问性树按屏懒构建策略内核（PRIV-ACCESS-01，纯 JVM，零平台依赖）。
 *
 * 为什么需要它：TalkBack 拖慢 3D / 长列表的根因是一次性构建整棵语义树；本件只规划当前屏
 * 可见窗口，不预构建长列表全部项，标签仍按需可取。不接读屏、不碰渲染线程与平台服务。
 *
 * 〔懒建口径〕条目数超过 [LAZY_THRESHOLD] 时 buildAll=false，只给围绕锚点的可见窗口；
 * 短列表允许全量构建。窗口始终裁剪到 [0, total) 区间，不越界。
 */
object LazySemanticsPolicy {

    /** 超过该条目数即按长列表懒构建，不全树展开。 */
    const val LAZY_THRESHOLD: Int = 20

    /** 默认单屏可见条目上限（窗口大小）。 */
    const val DEFAULT_VISIBLE_CAP: Int = 10

    /** 按需窗口（不可变）。 */
    data class SemanticsWindow(
        val startIndex: Int,
        val visibleCount: Int,
        val total: Int,
    ) {
        /** 窗口是否为空。 */
        val isEmpty: Boolean get() = visibleCount <= 0
    }

    /** 懒构建结果（不可变）。 */
    data class LazyPlan(
        val buildAll: Boolean,
        val window: SemanticsWindow,
        val labelsRetained: Boolean,
    )

    /**
     * 懒构建规划：长列表不全树，返回 buildAll=false 与锚点周围窗口；短列表 buildAll=true。
     * @param total 条目总数。
     * @param anchorIndex 当前锚点（可视中心）下标，越界按端点裁剪。
     * @param visibleCap 单屏可见上限，≤0 回落默认值。
     */
    fun plan(total: Int, anchorIndex: Int = 0, visibleCap: Int = DEFAULT_VISIBLE_CAP): LazyPlan {
        val safeTotal = if (total < 0) 0 else total
        val cap = if (visibleCap <= 0) DEFAULT_VISIBLE_CAP else visibleCap
        if (safeTotal <= LAZY_THRESHOLD) {
            return LazyPlan(
                buildAll = true,
                window = SemanticsWindow(0, safeTotal, safeTotal),
                labelsRetained = true,
            )
        }
        val anchor = anchorIndex.coerceIn(0, safeTotal - 1)
        val half = cap / 2
        val start = (anchor - half).coerceIn(0, (safeTotal - cap).coerceAtLeast(0))
        val count = minOf(cap, safeTotal - start)
        return LazyPlan(
            buildAll = false,
            window = SemanticsWindow(start, count, safeTotal),
            labelsRetained = true,
        )
    }
}
