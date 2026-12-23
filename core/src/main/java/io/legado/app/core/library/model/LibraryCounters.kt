package io.legado.app.core.library.model

/**
 * 书库计数单体（monoid）：书籍数 / 章节数 / 字数三个分量的纯数值累加。
 *
 * 代数口径（供分片汇总与离线对账复用）：
 * - **结合律**：`(a merge b) merge c` 与 `a merge (b merge c)` 逐分量相等——三个分量各自走整数加法，
 *   加法结合，故汇总顺序不改变终值；多线程分片统计后再归并时，无须保证归并先后。
 * - **单位元**：[ZERO]（全 0）满足 `c merge ZERO = c`；空清单汇总从 ZERO 起算。
 * - **交换律**：整数加法可交换，`a merge b = b merge a`；归并对片间顺序不敏感。
 *
 * 为什么自成一件：计数是跨包共享的纯数值契约，校验层、缓存层、统计层都只认本件类型，
 * 避免各处各造一套 Int/Long 三元组；本件不碰 IO、不读时钟、不打日志。
 *
 * @param books 书籍本数
 * @param chapters 章节累计数
 * @param words 字数累计（Long 防长篇累计溢出 Int）
 */
data class LibraryCounters(
    val books: Int,
    val chapters: Int,
    val words: Long,
) {

    /**
     * 累加一组增量，返回新计数；本对象不变。
     *
     * 调用方保证增量非负；本件不钳位、不倒扣，负增量属于接线层口径错误，不在这里静默吞掉。
     */
    fun bump(books: Int, chapters: Int, words: Long): LibraryCounters =
        LibraryCounters(
            books = this.books + books,
            chapters = this.chapters + chapters,
            words = this.words + words,
        )

    /**
     * 取当前计数的不可变快照；返回副本，后续 [bump] / [merge] 不改快照。
     */
    fun snapshot(): LibraryCounters = copy()

    /**
     * 与另一组计数逐分量相加（monoid 合并），返回新计数；两侧入参均不被修改。
     */
    fun merge(other: LibraryCounters): LibraryCounters =
        LibraryCounters(
            books = books + other.books,
            chapters = chapters + other.chapters,
            words = words + other.words,
        )

    companion object {
        /** 计数单位元：空清单 / 初始化起算点。 */
        val ZERO: LibraryCounters = LibraryCounters(0, 0, 0)
    }
}
