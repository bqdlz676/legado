package io.legado.app.core.shelf.model

/**
 * 书架查询条件：关键词 / 状态桶 / 排序键 / 分页偏移与条数；全部带默认值，纯数据。
 *
 * 〔边界〕本件不做过滤、排序、分页本身，只携带条件；执行口径见 query 包引擎。
 * 空关键词表示不过滤；group 为 null 表示不限状态。
 */
data class ShelfQuery(
    val keyword: String = "",
    val group: ShelfGroup? = null,
    val sort: ShelfSort = ShelfSort.Recent,
    val offset: Int = 0,
    val limit: Int = 50,
)

/** 排序键封闭集合；同值次序由 ShelfSorter 以 id 升序兜底，保证结果确定可测。 */
enum class ShelfSort { Recent, Title, Progress, Size }
