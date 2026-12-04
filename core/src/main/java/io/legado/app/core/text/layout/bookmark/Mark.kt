package io.legado.app.core.text.layout.bookmark

/**
 * 书签名：归属章序号 + 章内字偏移 + 标题 + 创建序号。
 *
 * 〔口径〕
 * - [invalid]：chapterIndex <0；负章序是占位，upsert 直接跳过，不入表。
 * - [clamped]：charOffset <0 钳 0；偏移不可信，但位置仍可归属到章首。
 * - [autoTitled]：title 空白自动命名「第 N 章」；空名等于丢书签，必须有人能认出。
 * - [titleTrimmed]：title 超 [TITLE_LIMIT] 字截断；截断后保留可辨识前缀。
 *
 * @property id 书签唯一标识；改名与撤销按此定位。
 * @property chapterIndex 章序号；<0 判 [invalid]。
 * @property charOffset 章内字偏移；<0 钳 0 标 [clamped]。
 * @property title 书签标题；空白自动命名，超长截断。
 * @property createdSeq 创建序号；同章同偏移排序时的末位稳定键。
 * @property clamped 偏移曾为负、已钳 0。
 * @property autoTitled 标题空白、已自动命名。
 * @property titleTrimmed 标题超长、已截断。
 */
data class Mark(
    val id: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val title: String,
    val createdSeq: Long,
    val clamped: Boolean = false,
    val autoTitled: Boolean = false,
    val titleTrimmed: Boolean = false,
) {

    /** 负章序：无法归属到真章，记账跳过。 */
    val invalid: Boolean get() = chapterIndex < 0

    companion object {
        /** 标题长度上限；超出截断到此字数。 */
        const val TITLE_LIMIT: Int = 30

        /**
         * 组装书签：偏移 <0 钳 0 标 [clamped]；标题空白自动命名标 [autoTitled]；
         * 标题超长截断标 [titleTrimmed]。章序 <0 不在此处拦截，交由 upsert 跳过。
         */
        fun of(
            id: String,
            chapterIndex: Int,
            charOffset: Int,
            title: String,
            createdSeq: Long,
        ): Mark {
            val clamped = charOffset < 0
            val offset = if (clamped) 0 else charOffset

            val blank = title.isBlank()
            val baseTitle = if (blank) "第 ${chapterIndex + 1} 章" else title.trim()
            val trimmed = baseTitle.length > TITLE_LIMIT
            val finalTitle = if (trimmed) baseTitle.take(TITLE_LIMIT) else baseTitle

            return Mark(
                id = id,
                chapterIndex = chapterIndex,
                charOffset = offset,
                title = finalTitle,
                createdSeq = createdSeq,
                clamped = clamped,
                autoTitled = blank,
                titleTrimmed = trimmed,
            )
        }
    }
}
