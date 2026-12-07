package io.legado.app.core.chapcache.window

/**
 * 展开后的窗口章号快照（不可变纯数据，纯 JVM）。
 *
 * 为什么前后侧分开存：阅读方向上「上一批邻居」与「下一批邻居」的预取优先级不同，分开存便于
 * 接线层按侧排优先级；[all] 再合成升序全量供包含判定与去重。
 *
 * 〔口径〕
 * - [before] / [after] 均为升序章号列表，均不含当前章；当前章单独存 [currentChapter]。
 * - 列表由规划器在卷首 / 卷末收缩后回传，调用方拿到的章号必然在目录拓扑内。
 */
data class WindowSpan(
    val currentChapter: Int,
    val before: List<Int>,
    val after: List<Int>,
) {

    /** 全量章号升序：前侧 + 当前章 + 后侧；合成时再排一次序，防止入参顺序漂移。 */
    val all: List<Int>
        get() = (before + currentChapter + after).sorted()

    /** 窗口章数：前侧 + 当前章 + 后侧。 */
    val size: Int
        get() = before.size + 1 + after.size

    /** 包含判定：当前章或任一邻居章号命中。 */
    fun contains(chapter: Int): Boolean =
        chapter == currentChapter || chapter in before || chapter in after
}
