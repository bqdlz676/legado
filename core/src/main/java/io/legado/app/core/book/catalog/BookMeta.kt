package io.legado.app.core.book.catalog

/**
 * 书目元数据条目：一行（或同 id 合并后的多行）底本在目录层的只读快照。
 *
 * 字段口径以 `app/src/main/assets/books/_catalog.tsv` / `_language.tsv` 现表为准：
 * - [id]：catalog `file` 列（含 `.txt` 后缀），目录内唯一键；
 * - [title]：catalog `title` 列；
 * - [author]：作者列去掉朝代前缀后的余部；`待核` 记缺省，不编；
 * - [dynasty]：作者列前缀朝代（清 / 明 / 元 / 宋 / 唐 / 汉 / 近人 …），拆不出记缺省；
 * - [category]：来源路径二级目录（小说 / 演义 / 话本 / 文评 / 地理 / 政书 …）；
 * - [subCategory]：来源路径一级目录（集藏 / 史藏 …）；
 * - [edition]：catalog `底本(版本)` 列；
 * - [language]：language 表按 file 关联的首现语种；
 * - [sourceUrl]：来源列内抽出的 http(s) 链接；
 * - [hasSkeleton]：书名命中骨架表 `book` 列（骨架归属 core/lexicon/skeleton，本件只读标记）。
 *
 * 同 id 多行（多版本 / 多语种）合并时，版本进 [editions]、语种进 [languages]，首现去重；
 * 单数字段取首条非空值，后行只补缺、不覆盖已有值。
 */
data class BookMeta(
    val id: String,
    val title: String,
    val author: String? = null,
    val dynasty: String? = null,
    val category: String? = null,
    val subCategory: String? = null,
    val edition: String? = null,
    val language: String? = null,
    val sourceUrl: String? = null,
    val hasSkeleton: Boolean = false,
    /** 同 id 多行合并出的版本清单，首现序去重；单行时与 [edition] 同源。 */
    val editions: List<String> = emptyList(),
    /** 同 id 多行合并出的语种清单，首现序去重；单行时与 [language] 同源。 */
    val languages: List<String> = emptyList(),
) {
    /** 作者是否入账：供统计层按条数计「有作者」，不写百分比。 */
    val hasAuthor: Boolean get() = author != null
}
