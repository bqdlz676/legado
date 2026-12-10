package io.legado.app.core.a2.dedupe2

/**
 * 待去重书目：书名、作者、字数与来源可信度。
 *
 * 为什么字数与来源可信度随书目一起带过来：分组只看书名作者，择优才用字数与
 * 可信度；分完组还要回传给择优层，故字段在同一入参上，避免两层之间再转一次手。
 *
 * @param wordCount 全文字数；用于完整度比较，负值按 0 兜底
 * @param sourceTrust 来源可信度 0..100；越界值由择优层钳制，不在分组层抛错
 */
data class CandidateBook(
    val bookId: String,
    val title: String,
    val author: String,
    val wordCount: Long,
    val sourceTrust: Int,
)

/**
 * 分组后的单本：归一键、是否落在重复组、是否非法出局。
 *
 * @param dupGroup 同键书目 ≥2 本时为 true；单本不进重复组
 * @param invalid 归一后键为空（书名或作者缺到无法成键）时为 true，不参与分组
 */
data class GroupedBook(
    val book: CandidateBook,
    val key: String,
    val dupGroup: Boolean,
    val invalid: Boolean,
)

/**
 * 分组回执：重复组、单本、非法出局三本清单分开列。
 *
 * 为什么三类分开而不是一锅塞进一个列表：上层遍历重复组做择优，单本直接留架，
 * 非法本留痕待补录；混在一起要靠标记反复筛，漏一支就会误删或误留。
 */
data class GroupResult(
    val dupGroups: Map<String, List<GroupedBook>>,
    val singletons: List<GroupedBook>,
    val invalidBooks: List<GroupedBook>,
)

/**
 * 重复书分组：按书名归一 + 作者归一建键，同键视为同一本书的不同副本。
 *
 * 为什么归一键放在分组层而不是交给调用方拼：空格、大小写、书名号这些噪声在
 * 各数据源里写法不一，键口径散到外层就会出现「同书不同键」漏判；收口在一处
 * 归一，分组与统计才用同一把尺子。
 */
object Group {

    /**
     * 书名作者归一：去首尾空白、转小写、剥书名号与括号、压叠内部空白，拼成键。
     *
     * 为什么只剥常见中文书名号与方括号：这些是古籍数据源最常见的包装噪声；
     * 更激进的分词/繁简转换属于另一层语义对齐，本层不做，避免把真不同的书并掉。
     *
     * @return 归一后的键；书名或作者归一后为空则返空串，调用方据此判 invalid
     */
    fun normalize(title: String, author: String): String {
        val normTitle = normalizeField(title)
        val normAuthor = normalizeField(author)
        if (normTitle.isEmpty() || normAuthor.isEmpty()) {
            return ""
        }
        return "$normTitle|$normAuthor"
    }

    /**
     * 按归一键分组。
     *
     * 键为空的书目直接进 [GroupResult.invalidBooks]，不参与任何分组；
     * 同键 ≥2 本的组进 [GroupResult.dupGroups]，单本进 [GroupResult.singletons]。
     */
    fun group(books: List<CandidateBook>): GroupResult {
        val invalidBooks = mutableListOf<GroupedBook>()
        val byKey = LinkedHashMap<String, MutableList<GroupedBook>>()

        books.forEach { book ->
            val key = normalize(book.title, book.author)
            if (key.isEmpty()) {
                invalidBooks.add(GroupedBook(book = book, key = "", dupGroup = false, invalid = true))
                return@forEach
            }
            val grouped = GroupedBook(book = book, key = key, dupGroup = false, invalid = false)
            byKey.getOrPut(key) { mutableListOf() }.add(grouped)
        }

        val dupGroups = LinkedHashMap<String, List<GroupedBook>>()
        val singletons = mutableListOf<GroupedBook>()
        byKey.forEach { (key, members) ->
            if (members.size >= 2) {
                // copy 生成新对象：标记只改回执，不回写入参，避免分组结果二次遍历漂移。
                dupGroups[key] = members.map { it.copy(dupGroup = true) }
            } else {
                singletons.add(members.first())
            }
        }

        return GroupResult(
            dupGroups = dupGroups,
            singletons = singletons,
            invalidBooks = invalidBooks,
        )
    }

    /** 单字段归一：小写、剥包装符号、压叠空白；结果为空串说明该字段缺失。 */
    private fun normalizeField(raw: String): String {
        val stripped = raw.trim().lowercase()
            .replace(Regex("[《》「」『』【】\\[\\]()（）]"), "")
            .replace(Regex("\\s+"), " ")
        return stripped.trim()
    }
}
