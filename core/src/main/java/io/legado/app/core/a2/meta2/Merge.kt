package io.legado.app.core.a2.meta2

/**
 * 单条来源提供的原始书籍元数据。
 *
 * @param provenance 来源标识（站点 / 书库名），冲突留痕时回指出自哪一家
 * @param credibility 来源可信度，越大越可信；本层不规定区间，只按数值降序择优
 * @param title 书名原始串，空白交 [Book.of] 判 MISSING
 * @param author 作者原始串
 * @param category 分类原始串
 * @param wordCount 字数原始整数；负数判 INVALID，不进择优候选
 * @param source 书籍自身来源字段（如原始链接 / 入库渠道），与 [provenance] 区分：后者是合并出处
 */
data class BookSourceEntry(
    val provenance: String,
    val credibility: Double,
    val title: String?,
    val author: String?,
    val category: String?,
    val wordCount: Int?,
    val source: String?,
)

/**
 * 择优后的单个候选取值：保留取值、出处与当时可信度，冲突回源时可复核它凭什么入选。
 */
data class FieldCandidate<T>(
    val value: T,
    val provenance: String,
    val credibility: Double,
)

/**
 * 合并后的单字段结果。
 *
 * @param winner 高可信取值；无任何有效候选时为 null
 * @param loser 被压掉的另一取值；无冲突时为 null。为什么留 loser 而不是只留 winner：
 *  冲突是异说并存，上层若要人工复核「另一家为什么这么写」，被压掉的值必须还在结果里
 * @param conflict 存在两个及以上互不相同的有效取值
 * @param missing 全部来源在该字段都无有效取值
 */
data class MergedField<T>(
    val winner: FieldCandidate<T>?,
    val loser: FieldCandidate<T>?,
    val conflict: Boolean,
    val missing: Boolean,
) {
    val present: Boolean get() = winner != null
}

/** 合并结论：有任意有效字段产出走 [Merged]；全部来源都没贡献有效字段走 [Empty]，不造空壳书。 */
sealed interface MergeOutcome {

    data class Merged(
        val book: MergedBook,
        val conflictFieldCount: Int,
        val invalidWordCountCount: Int,
    ) : MergeOutcome

    data object Empty : MergeOutcome
}

/**
 * 五字段合并结果快照；完整度与冲突数在快照时刻一次性算定，后续合并不改这份数值。
 */
data class MergedBook(
    val title: MergedField<String>,
    val author: MergedField<String>,
    val category: MergedField<String>,
    val wordCount: MergedField<Int>,
    val source: MergedField<String>,
) {

    val presentFieldCount: Int get() = fields.count { it.present }
    val conflictFieldCount: Int get() = fields.count { it.conflict }
    val missingFieldCount: Int get() = fields.count { it.missing }

    private val fields: List<MergedField<*>>
        get() = listOf(title, author, category, wordCount, source)
}

/**
 * 多源元数据合并器：逐字段按来源可信度择优，取值不一致标 conflict 并保留被压掉的另一值。
 *
 * 择优口径：可信度降序；同可信度按入参首现顺序稳定保留。为什么用稳定次序：可信度打平时
 * 没有第二判据，入参顺序本身是装载优先级的兜底线索，排序结果不能随实现版本漂移，否则
 * 同一份语料两次合并选出的 winner 不同，对账对不上。
 *
 * 冲突口径：只按取值是否相等判定，不做归一模糊比对。近义但不同的两条说法不并条，
 * 模糊合并会让被吞掉的异说无法恢复；是否视为同义交上层策略另单。
 */
object MetaMerger {

    /**
     * 合并一组来源条目。
     *
     * @param entries 来源序列；空序列直接给 [MergeOutcome.Empty]
     */
    fun merge(entries: List<BookSourceEntry>): MergeOutcome {
        if (entries.isEmpty()) return MergeOutcome.Empty

        val books = entries.map { entry ->
            entry to Book.of(entry.title, entry.author, entry.category, entry.wordCount, entry.source)
        }
        val invalidWordCountCount = books.count { it.second.invalid }

        val title = choose(collect(books) { it.title })
        val author = choose(collect(books) { it.author })
        val category = choose(collect(books) { it.category })
        val wordCount = choose(collect(books) { it.wordCount })
        val source = choose(collect(books) { it.source })

        val merged = MergedBook(
            title = title,
            author = author,
            category = category,
            wordCount = wordCount,
            source = source,
        )
        if (merged.presentFieldCount == 0) return MergeOutcome.Empty

        return MergeOutcome.Merged(
            book = merged,
            conflictFieldCount = merged.conflictFieldCount,
            invalidWordCountCount = invalidWordCountCount,
        )
    }

    /** 从每条来源抽取某字段的有效候选；INVALID / MISSING 不进候选集。 */
    private fun <T> collect(
        books: List<Pair<BookSourceEntry, Book>>,
        pick: (Book) -> BookField<T>,
    ): List<FieldCandidate<T>> = books.mapNotNull { (entry, book) ->
        val field = pick(book)
        if (field.present) {
            FieldCandidate(field.requireValue(), entry.provenance, entry.credibility)
        } else {
            null
        }
    }

    /** 逐字段择优：无候选判 missing；有候选取可信度最高者，出现不同取值标 conflict 并留次高异说。 */
    private fun <T> choose(candidates: List<FieldCandidate<T>>): MergedField<T> {
        if (candidates.isEmpty()) {
            return MergedField(winner = null, loser = null, conflict = false, missing = true)
        }
        val ordered = candidates.sortedByDescending { it.credibility }
        val winner = ordered.first()
        val distinctValues = candidates.map { it.value }.distinct()
        if (distinctValues.size <= 1) {
            return MergedField(winner = winner, loser = null, conflict = false, missing = false)
        }
        val loser = ordered.firstOrNull { it.value != winner.value }
        return MergedField(winner = winner, loser = loser, conflict = true, missing = false)
    }
}
