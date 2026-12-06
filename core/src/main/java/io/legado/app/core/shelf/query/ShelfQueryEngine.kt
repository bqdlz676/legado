package io.legado.app.core.shelf.query

import io.legado.app.core.shelf.model.ShelfBook
import io.legado.app.core.shelf.model.ShelfPage
import io.legado.app.core.shelf.model.ShelfQuery
import io.legado.app.core.shelf.store.ShelfIndex

/**
 * 查询引擎：在内存索引上完成「过滤 → 排序 → 分页」三段流水线；纯同步、纯函数口径。
 *
 * 〔边界〕引擎不持有索引以外的状态，不记忆上一次分页位置；每次 run 独立计算。
 * 过滤口径：group 非空时按状态桶筛；关键词非空时按标题 / 作者包含筛（索引内归一）。
 * 分页口径：offset 为负按 0；limit ≤ 0 按 [DEFAULT_LIMIT]；offset 越界返回空页且
 * hasMore=false；total 始终是过滤排序后的全量命中数，与本页条数无关。
 */
class ShelfQueryEngine(private val index: ShelfIndex) {

    fun run(q: ShelfQuery): ShelfPage {
        val filtered = filter(q)
        val sorted = ShelfSorter.sort(filtered, q.sort)

        val offset = if (q.offset < 0) 0 else q.offset
        val limit = if (q.limit <= 0) DEFAULT_LIMIT else q.limit
        val total = sorted.size

        if (offset >= total) {
            return ShelfPage(items = emptyList(), total = total, hasMore = false)
        }
        val end = minOf(offset + limit, total)
        val page = sorted.subList(offset, end).toList()
        val hasMore = end < total
        return ShelfPage(items = page, total = total, hasMore = hasMore)
    }

    private fun filter(q: ShelfQuery): List<ShelfBook> {
        var pool = index.byKeyword(q.keyword)
        if (q.group != null) pool = pool.filter { it.group == q.group }
        return pool
    }

    private companion object {
        /** 默认每页条数：limit ≤ 0 时回落此值；与 ShelfQuery 默认 limit 对齐。 */
        const val DEFAULT_LIMIT: Int = 50
    }
}
