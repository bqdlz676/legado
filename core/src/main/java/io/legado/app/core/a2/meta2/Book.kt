package io.legado.app.core.a2.meta2

/**
 * 单字段取值状态。
 *
 * 为什么把「缺」与「非法」拆成两态：缺字段是上游没给，属于正常空集；非法是上游给了但
 * 口径不成立（如负字数），需要单独留痕交上层排查。两者若都压成空串，下游无法区分
 *「没有」和「错了」，对账时会把脏数据当空集放过。
 */
enum class FieldStatus {
    /** 有可用取值。 */
    PRESENT,

    /** 上游未给或给了空白；本层不允许用空串冒充该字段。 */
    MISSING,

    /** 上游给了取值但口径非法；原值保留以便回源复核。 */
    INVALID,
}

/**
 * 单个元数据字段快照。
 *
 * @param value PRESENT / INVALID 时保留原值；MISSING 恒为 null，上层不得把 null 回填成空串
 * @param status 取值状态，判定口径见 [FieldStatus]
 */
data class BookField<T>(val value: T?, val status: FieldStatus) {

    val present: Boolean get() = status == FieldStatus.PRESENT
    val missing: Boolean get() = status == FieldStatus.MISSING
    val invalid: Boolean get() = status == FieldStatus.INVALID

    /** 取 PRESENT 取值；调用前必须先判 [present]，非 present 取值即契约违例，直接打断而不是返回空壳。 */
    fun requireValue(): T = checkNotNull(value) { "字段非 PRESENT，无取值可取" }

    companion object {

        fun <T> missing(): BookField<T> = BookField(null, FieldStatus.MISSING)

        fun <T> present(value: T): BookField<T> = BookField(value, FieldStatus.PRESENT)

        fun <T> invalid(value: T?): BookField<T> = BookField(value, FieldStatus.INVALID)
    }
}

/**
 * 书籍元数据快照：书名 / 作者 / 分类 / 字数 / 来源五字段，各自带状态。
 *
 * 为什么字段全部包成 [BookField] 而不是裸 String / Int：裸值无法表达「这个字段是缺的」，
 * 下游只能靠空串或 -1 猜，猜法随人变；状态显式化后，完整度统计与合并择优都有同一口径。
 */
data class Book(
    val title: BookField<String>,
    val author: BookField<String>,
    val category: BookField<String>,
    val wordCount: BookField<Int>,
    val source: BookField<String>,
) {

    /** 整书是否非法：口径只认字数为负；其余字段缺不构成整书非法。 */
    val invalid: Boolean get() = wordCount.invalid

    val presentFieldCount: Int get() = fields.count { it.present }
    val missingFieldCount: Int get() = fields.count { it.missing }
    val invalidFieldCount: Int get() = fields.count { it.invalid }

    private val fields: List<BookField<*>>
        get() = listOf(title, author, category, wordCount, source)

    companion object {

        /** 文本字段归一：null 与纯空白一律判 MISSING；非空白仅去首尾空白，不做繁简、大小写折叠。 */
        private fun textField(raw: String?): BookField<String> =
            if (raw.isNullOrBlank()) BookField.missing() else BookField.present(raw.trim())

        /**
         * 从原始入参构造一本书。
         *
         * 字数口径：null 判 MISSING；负数判 INVALID 并保留原值；非负整数判 PRESENT。
         * 为什么负数在这里拦而不是留给合并层：字数非法是单条来源自身的口径错误，越早拦下，
         * 合并择优时就不会把一个负字数当成有效候选参与比选。
         */
        fun of(
            title: String?,
            author: String?,
            category: String?,
            wordCount: Int?,
            source: String?,
        ): Book {
            val words = when {
                wordCount == null -> BookField.missing<Int>()
                wordCount < 0 -> BookField.invalid(wordCount)
                else -> BookField.present(wordCount)
            }
            return Book(
                title = textField(title),
                author = textField(author),
                category = textField(category),
                wordCount = words,
                source = textField(source),
            )
        }
    }
}
