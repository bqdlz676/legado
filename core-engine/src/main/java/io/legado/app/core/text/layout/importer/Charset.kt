package io.legado.app.core.text.layout.importer

/**
 * 编码探测结论：字符集 + 置信度（0..100）。
 *
 * 为什么低置信度回落 UTF-8：中文书多数是 UTF-8 或 GBK，UTF-16 少见；探测不稳时
 * 宁可按 UTF-8 兜底，也不硬信一个低置信结论导致整本乱码。
 */
data class CharsetProbe(
    val charset: Charset,
    val confidence: Int,
    val tags: Set<Tag> = emptySet(),
) {
    enum class Charset { UTF8, GBK, BIG5, UTF16 }

    enum class Tag { LOW_CONFIDENCE, UNKNOWN_NAME, NO_SAMPLE, ASSUMED }

    companion object {
        /** 置信度低于此值即回落兜底编码 UTF-8。 */
        const val LOW_CONFIDENCE_FLOOR: Int = 60

        /**
         * 由编码名与样本量出探测结论。
         *
         * @param name 外部声明的编码名；认不出归 [Tag.UNKNOWN_NAME] 并标 [Tag.ASSUMED] 兜底。
         * @param sampleSize 样本字节数；0 标 [Tag.NO_SAMPLE]，不产出可信结论。
         * @param rawConfidence 原始置信度，超出 0..100 先钳到区间。
         */
        fun probe(name: String?, sampleSize: Int, rawConfidence: Int): CharsetProbe {
            if (sampleSize <= 0) {
                return CharsetProbe(Charset.UTF8, 0, setOf(Tag.NO_SAMPLE))
            }
            val tags = mutableSetOf<Tag>()
            val known = when (name?.trim()?.lowercase().orEmpty()) {
                "utf-8", "utf8" -> Charset.UTF8
                "gbk", "gb2312", "gb18030" -> Charset.GBK
                "big5" -> Charset.BIG5
                "utf-16", "utf16" -> Charset.UTF16
                else -> null
            }
            val confidence = rawConfidence.coerceIn(0, 100)
            var result = known
            if (result == null) {
                tags.add(Tag.UNKNOWN_NAME)
                tags.add(Tag.ASSUMED)
                result = Charset.UTF8
            }
            if (confidence < LOW_CONFIDENCE_FLOOR) {
                tags.add(Tag.LOW_CONFIDENCE)
                result = Charset.UTF8
            }
            return CharsetProbe(result, confidence, tags)
        }
    }
}
