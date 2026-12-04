package io.legado.app.core.book.catalog

/**
 * 目录盘点统计：总书目、有作者条数、朝代种数、类别种数。
 *
 * 口径按条数计，不写百分比：作者是否入账只看 [BookMeta.author] 是否非空；
 * 朝代 / 类别种数只数非空去重值，缺省不计入任何一种。文案形如
 * 「有作者 812 条 / 总 1129 条」，供目录页与体检页直接落字。
 */
class BookCatalogStats(private val catalog: BookCatalog) {

    /** 入账书目总条数。 */
    fun total(): Int = catalog.size()

    /** 有作者条目条数（author 非空即计）。 */
    fun withAuthorCount(): Int = catalog.all().count { it.hasAuthor }

    /** 不同朝代种数（非空去重；未题不计）。 */
    fun dynastyCount(): Int = catalog.all().mapNotNull { it.dynasty }.distinct().size

    /** 不同类别种数（非空去重；未题不计）。 */
    fun categoryCount(): Int = catalog.all().mapNotNull { it.category }.distinct().size

    /** 作者入账对账文案：按条数写，不折算百分比。 */
    fun authorRecordText(): String =
        "有作者 ${withAuthorCount()} 条 / 总 ${total()} 条"
}
