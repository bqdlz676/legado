package io.legado.app.core.prefetch.report

/** 缓存复用判定：判断某章是否已在缓存集合中 */
object ReuseCheck {

    /**
     * 章节已在缓存集合中即视为命中复用，无需再预取。
     * 为什么用 Set 而非 List：命中判断需 O(1)，集合查找避免逐条扫描拖慢调度热路径。
     */
    fun hit(chapter: Int, cached: Set<Int>): Boolean = chapter in cached
}
