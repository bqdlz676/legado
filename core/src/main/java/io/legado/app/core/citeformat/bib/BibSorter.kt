// BibSorter: 按 key 字典序稳定排序；同 key 保留输入次序，不额外归一化大小写
package io.legado.app.core.citeformat.bib

object BibSorter {

    // sort: key 升序为主键，原下标为次键；次键兜底保证同 key 不换序（稳定排序）
    fun sort(blocks: List<BibBlock>): List<BibBlock> =
        blocks.mapIndexed { index, b -> index to b }
            .sortedWith(compareBy({ it.second.key }, { it.first }))
            .map { it.second }
}
