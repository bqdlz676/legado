// 排序器：命中数高的章节靠前；同数按标题字典序；sortedWith 稳定，同序保持原相对次序
package io.legado.app.core.hitsegment.list

object GroupSorter {

    private val comparator = compareByDescending<HitGroup> { it.hits.size }
        .thenBy { it.chapterTitle }

    fun sort(groups: List<HitGroup>): List<HitGroup> = groups.sortedWith(comparator)
}
