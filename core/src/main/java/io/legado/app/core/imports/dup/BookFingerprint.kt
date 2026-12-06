package io.legado.app.core.imports.dup

/**
 * 待判重书籍指纹：三元组（标题/作者/字数）为主，首段指纹为缺字段降级兜底。
 *
 * 为什么指纹在构造期算好：判重只比对不可变快照，避免两次调用间正文变化影响结论；
 * 作者/字数/首段空白归一为 null，供裁决器识别缺字段并走降级路径。
 */
data class BookFingerprint(
    val title: String,
    val author: String?,
    val wordCount: Long?,
    val firstParagraph: String?,
    val paragraphDigest: String,
) {
    companion object {

        /** 构造指纹：空白作者/首段归一为 null，并预计算首段摘要。 */
        fun of(
            title: String,
            author: String?,
            wordCount: Long?,
            firstParagraph: String?,
        ): BookFingerprint = BookFingerprint(
            title = title.trim(),
            author = author?.trim()?.ifBlank { null },
            wordCount = wordCount,
            firstParagraph = firstParagraph?.trim()?.ifBlank { null },
            paragraphDigest = digest(firstParagraph),
        )

        /**
         * 首段稳定摘要：FNV-1a 32 位手工实现，纯 JVM 不引 java.security。
         * 为什么需要摘要：降级路径只比首段是否同源，不必把整段正文带进判重结果；
         * 同一段落两次摘要必须一致，空段给空串供裁决器识别。
         */
        fun digest(paragraph: String?): String {
            val text = paragraph?.trim().orEmpty()
            if (text.isEmpty()) return ""
            var hash: Long = 2166136261L // FNV offset basis
            for (ch in text) {
                hash = hash xor ch.code.toLong()
                hash = (hash * 16777615L) and 0xFFFFFFFFL // FNV prime，截断到 32 位
            }
            return hash.toString(16)
        }
    }
}
