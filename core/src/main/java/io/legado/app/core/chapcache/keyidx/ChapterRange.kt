package io.legado.app.core.chapcache.keyidx

/**
 * 章序区间（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 keyidx：章节缓存常以「一段连续章号」为键（如一次翻页带过的 3-7 章排版缓存），
 * 区间是键的本体；相交、相邻、包含等几何判定都收敛在本件，供归一规划器与编码键复用。
 *
 * 〔合法口径〕
 * - 章号 0 起非负；[start] ≤ [endInclusive] 才是合法区间。
 * - 空区间（start > endInclusive）不抛异常：构造照常落对象，[valid] 为 false 并由规划器
 *   拒绝留痕；非法区间不参与包含 / 相交判定，避免负长度参与排序与合并。
 * - 本件不读时钟、不记日志、不取随机数；不 import `android.*`、`androidx.*`、`java.io.*`、
 *   `java.time.*`、`kotlinx.coroutines.*`。
 */
data class ChapterRange(
    val start: Int,
    val endInclusive: Int,
) {

    /** 合法判定：两端非负且起点不晚于终点；非法区间其余派生口径一律按空处理。 */
    val valid: Boolean
        get() = start >= 0 && endInclusive >= 0 && start <= endInclusive

    /** 区间章数：非法区间返 0，不做 end - start + 1 的负长度口径。 */
    val size: Int
        get() = if (valid) endInclusive - start + 1 else 0

    /** 章号包含判定：非法区间不包含任何章；章号为负也不可能落在合法区间内。 */
    fun contains(chapter: Int): Boolean = valid && chapter in start..endInclusive

    /** 相交判定：两端闭区间有公共章号；任一非法即不相交。 */
    fun overlaps(other: ChapterRange): Boolean =
        valid && other.valid && start <= other.endInclusive && other.start <= endInclusive

    /** 相邻判定：两端之间恰好隔一章（a.end+1 == b.start 或反向），可拼接成连续段。 */
    fun adjacent(other: ChapterRange): Boolean =
        valid && other.valid && (endInclusive + 1 == other.start || other.endInclusive + 1 == start)

    /** 可归一判定：相交或相邻都并入同一段；供规划器扫描时统一调用。 */
    fun connects(other: ChapterRange): Boolean = overlaps(other) || adjacent(other)
}
