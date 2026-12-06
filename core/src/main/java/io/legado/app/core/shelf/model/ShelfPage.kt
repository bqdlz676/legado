package io.legado.app.core.shelf.model

/**
 * 一页查询结果：当前页条目 + 全量命中数 + 是否还有下一页。
 *
 * 〔边界〕total 是过滤后的全量命中数，不是本页条数；hasMore 由引擎按分页边界推导，
 * UI 据此决定是否展示「加载更多」，本层不持有翻页位置。
 */
data class ShelfPage(
    val items: List<ShelfBook>,
    val total: Int,
    val hasMore: Boolean,
)
