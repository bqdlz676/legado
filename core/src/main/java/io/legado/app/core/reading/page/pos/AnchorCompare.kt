package io.legado.app.core.reading.page.pos

/**
 * 锚点字典序比较：先 [ReadAnchor.bookId]，再跨章 [ReadAnchor.chapterIndex]，
 * 同章走 [ReadAnchor.charIndex] → [ReadAnchor.pageIndex]。
 *
 * 〔为何此外层先于内层〕阅读推进方向本身是外层容器先于内层定位：章是外层容器，
 * 字符偏移 / 页号是章内最内层；外层不同时内层数字没有可比性（第 2 章首页恒在第 1 章
 * 末页之后）。两非法锚不比内容，一律按同序返回 0，避免 -1 脏值把排序带偏。
 */
object AnchorCompare {

    /** 字典序比较；返回负 / 零 / 正，同 [Comparable.compareTo] 口径。 */
    fun compare(a: ReadAnchor, b: ReadAnchor): Int {
        if (!a.isValid || !b.isValid) return 0
        a.bookId.compareTo(b.bookId).let { if (it != 0) return it }
        a.chapterIndex.compareTo(b.chapterIndex).let { if (it != 0) return it }
        a.charIndex.compareTo(b.charIndex).let { if (it != 0) return it }
        return a.pageIndex.compareTo(b.pageIndex)
    }

    fun isBefore(a: ReadAnchor, b: ReadAnchor): Boolean = compare(a, b) < 0

    fun isAfter(a: ReadAnchor, b: ReadAnchor): Boolean = compare(a, b) > 0

    fun samePlace(a: ReadAnchor, b: ReadAnchor): Boolean = compare(a, b) == 0
}
