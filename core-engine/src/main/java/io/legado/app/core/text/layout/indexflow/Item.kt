package io.legado.app.core.text.layout.indexflow

/**
 * 索引条目：词头 + 页码串 + 引用计数 + 估算行高。
 *
 * 〔口径〕term 空白判 [invalid]，空词不进索引；refs 为页码串（可空），为空标 [noRef]，
 * 有词无页仍保留留痕，不许当没这条；weightPx 由调用方注入，≤0 判 [invalid]，
 * 高度回落单行高 [FALLBACK_LINE_PX]。坏条目不抛，原样留存供统计对账。
 *
 * @property term 词头原文。
 * @property refs 页码串；null 与空白串同判无页。
 * @property refCount 引用页码数；无页条目归 0。
 * @property weightPx 注入的条目高度（px）；非法时回落单行高。
 * @property invalid 词头空白或高度非法。
 * @property noRef 词头有效但无页码串。
 */
data class Item(
    val term: String,
    val refs: String?,
    val refCount: Int,
    val weightPx: Int,
    val invalid: Boolean,
    val noRef: Boolean,
) {

    /** 条目落版高度（px）；非法条目回落单行高，避免零高挤塌栏流。 */
    val heightPx: Int get() = if (invalid) FALLBACK_LINE_PX else weightPx

    companion object {
        /** 非法高度回落单行高（px）。 */
        const val FALLBACK_LINE_PX: Int = 24

        /**
         * 按口径构造条目。
         *
         * @param term 词头；空白判 invalid 且不进索引。
         * @param refs 页码串，可空。
         * @param refCount 引用页码数；无页时传 0。
         * @param weightPx 注入高度（px）；≤0 判 invalid 并回落单行高。
         */
        fun of(term: String, refs: String?, refCount: Int, weightPx: Int): Item {
            val blankTerm = term.isBlank()
            val badWeight = weightPx <= 0
            val invalid = blankTerm || badWeight
            val noRef = !blankTerm && refs.isNullOrBlank()
            return Item(
                term = term,
                refs = refs,
                refCount = if (noRef) 0 else refCount,
                weightPx = if (badWeight) FALLBACK_LINE_PX else weightPx,
                invalid = invalid,
                noRef = noRef,
            )
        }
    }
}
