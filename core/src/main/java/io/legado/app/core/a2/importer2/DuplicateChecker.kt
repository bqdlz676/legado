package io.legado.app.core.a2.importer2

/**
 * 书籍身份：题名、作者、内容签名。
 *
 * @param signature 内容签名（目录/正文摘要口径由装配层给）；签名精确匹配判重复，
 * 题名作者归一化匹配判疑似，避免把不同书的同笔名误判成重复。
 */
data class BookIdentity(
    val title: String,
    val author: String,
    val signature: String,
)

/** 重复判定三态：新书、重复、疑似。 */
enum class DuplicateVerdict { NEW, DUPLICATE, SIMILAR }

/**
 * 重复书判定：签名精确命中判重复；题名作者归一化命中判疑似；都不中判新书。
 *
 * 为什么归一化只压空白与大小写：全角半角、异体字、别名归一是词典层职责，本层不猜；
 * 疑似条目交上层人工或二次比对，不自动去重。
 */
object DuplicateChecker {

    /**
     * 与既有书单比对。
     * @param candidate 待导入身份。
     * @param existing 库内既有身份表。
     */
    fun check(candidate: BookIdentity, existing: List<BookIdentity>): DuplicateVerdict {
        val normalizedCandidate = normalize(candidate.title) to normalize(candidate.author)

        for (item in existing) {
            if (item.signature.isNotEmpty() && item.signature == candidate.signature) {
                return DuplicateVerdict.DUPLICATE
            }
            val normalizedExisting = normalize(item.title) to normalize(item.author)
            if (normalizedExisting == normalizedCandidate && normalizedCandidate.first.isNotEmpty()) {
                return DuplicateVerdict.SIMILAR
            }
        }
        return DuplicateVerdict.NEW
    }

    /** 归一化：去首尾空白、折叠内部连续空白、转小写；空串保持空串。 */
    private fun normalize(text: String): String =
        text.trim().lowercase().replace(Regex("\\s+"), " ")
}
