package io.legado.app.core.book.catalog

/**
 * 书目查询门面：在 [BookCatalog] 只读表上做直取、朝代 / 类别 / 作者筛选与关键词包含检索。
 *
 * 归一在此层做一次：全角 ASCII → 半角、全角空格 → 半角空格、Unicode 简单小写折叠、首尾裁空白；
 * 归一同时作用于查询词与被匹配字段，避免「Ｆａｎ」与「fa」漏召回。本件不做分词、不做繁简、
 * 不做字形容错，那些归检索层另件。
 */
class BookQuery(private val catalog: BookCatalog) {

    /** 按 id 直取；未入账返 null。 */
    fun of(id: String): BookMeta? = catalog.byId(id)

    /** 按朝代筛：归一后相等；未入账朝代返空表。 */
    fun byDynasty(dynasty: String): List<BookMeta> =
        catalog.all().filter { matchesEqual(it.dynasty, dynasty) }

    /** 按类别筛：归一后相等。 */
    fun byCategory(category: String): List<BookMeta> =
        catalog.all().filter { matchesEqual(it.category, category) }

    /** 按作者筛：归一后相等。 */
    fun byAuthor(author: String): List<BookMeta> =
        catalog.all().filter { matchesEqual(it.author, author) }

    /**
     * 关键词包含检索：标题 / 作者 / 类别三字段任一归一后包含查询词即命中；
     * 按目录首现序返回，最多 [limit] 条；空查询返空表，不抛。
     */
    fun search(keyword: String, limit: Int = DEFAULT_LIMIT): List<BookMeta> {
        val kw = normalize(keyword)
        if (kw.isEmpty() || limit <= 0) return emptyList()
        return catalog.all().filter { meta ->
            contains(meta.title, kw) || contains(meta.author, kw) || contains(meta.category, kw)
        }.take(limit)
    }

    private fun matchesEqual(stored: String?, query: String): Boolean {
        val lhs = normalize(stored)
        val rhs = normalize(query)
        return rhs.isNotEmpty() && lhs == rhs
    }

    private fun contains(stored: String?, keyword: String): Boolean =
        stored != null && normalize(stored).contains(keyword)

    companion object {
        /** 检索默认条数上限：目录页一屏加翻页余量，超限由调用方翻页。 */
        const val DEFAULT_LIMIT = 64

        /** 全角 ASCII 区间起点；减去 0xFEE0 回落半角。 */
        private const val FULLWIDTH_FIRST = 0xFF01

        /** 全角 ASCII 区间终点。 */
        private const val FULLWIDTH_LAST = 0xFF5E

        /** 全角空格；归一为半角空格。 */
        private const val FULLWIDTH_SPACE = '　'

        /**
         * 表层归一：全角 → 半角、小写折叠、首尾裁空白；CJK 字原样保留。
         * 纯函数、确定性：同一输入两次调用结果逐字符一致。
         */
        fun normalize(raw: String?): String {
            if (raw == null) return ""
            val folded = StringBuilder(raw.length)
            raw.forEach { ch ->
                folded.append(
                    when {
                        ch.code in FULLWIDTH_FIRST..FULLWIDTH_LAST -> Char(ch.code - 0xFEE0)
                        ch == FULLWIDTH_SPACE -> ' '
                        else -> ch
                    }.lowercaseChar(),
                )
            }
            return folded.toString().trim()
        }
    }
}
