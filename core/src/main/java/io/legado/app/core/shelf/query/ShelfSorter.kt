package io.legado.app.core.shelf.query

import io.legado.app.core.shelf.model.ShelfBook
import io.legado.app.core.shelf.model.ShelfSort

/**
 * 书架排序纯函数：四种排序键全部稳定排序，主键相同时按 id 升序兜底，保证同输入两次结果逐位一致。
 *
 * 〔边界〕排序不修改原列表，返回新列表；不感知视图层的分组折叠与展示次序。
 * - Recent：lastReadAt 降序（最近读过在前）；
 * - Title：书名 UTF-16 代码单元升序；
 * - Progress：进度降序；
 * - Size：体积降序。
 */
fun sort(books: List<ShelfBook>, by: ShelfSort): List<ShelfBook> {
    val comparator: Comparator<ShelfBook> = when (by) {
        ShelfSort.Recent -> compareByDescending<ShelfBook> { it.lastReadAt }.thenBy { it.id }
        ShelfSort.Title -> compareBy<ShelfBook> { it.title }.thenBy { it.id }
        ShelfSort.Progress -> compareByDescending<ShelfBook> { it.progress }.thenBy { it.id }
        ShelfSort.Size -> compareByDescending<ShelfBook> { it.sizeBytes }.thenBy { it.id }
    }
    return books.sortedWith(comparator)
}
