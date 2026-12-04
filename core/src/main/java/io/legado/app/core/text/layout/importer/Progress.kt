package io.legado.app.core.text.layout.importer

/**
 * 导入进度：总字节、已完成字节、已解析章数。
 *
 * 为什么空源单独成态：totalBytes ≤0 时分母不存在，若照常显示进度会卡在开头误导用户；
 * 空源由上层走空书分支，本件不折算完成比例。
 */
data class Progress(
    val totalBytes: Long,
    val doneBytes: Long,
    val parsedChapters: Int,
    val tags: Set<Tag> = emptySet(),
) {
    /** 空源不算可推进的进度，上层须改走空书分支。 */
    val isValid: Boolean get() = Tag.EMPTY_SOURCE !in tags

    enum class Tag { EMPTY_SOURCE, CLAMPED, ASSUMED }

    companion object {
        /**
         * 归正进度读数：
         * - totalBytes ≤0：判 invalid，返 [Tag.EMPTY_SOURCE]，读数全部归零；
         * - doneBytes > totalBytes：钳到 totalBytes，标 [Tag.CLAMPED]；
         * - doneBytes <0：按 0 计，标 [Tag.ASSUMED]；
         * - parsedChapters <0：按 0 计。
         */
        fun of(totalBytes: Long, doneBytes: Long, parsedChapters: Int): Progress {
            if (totalBytes <= 0) {
                return Progress(0L, 0L, 0, setOf(Tag.EMPTY_SOURCE))
            }
            val tags = mutableSetOf<Tag>()
            var done = doneBytes
            if (done < 0L) {
                done = 0L
                tags.add(Tag.ASSUMED)
            }
            if (done > totalBytes) {
                done = totalBytes
                tags.add(Tag.CLAMPED)
            }
            val chapters = if (parsedChapters < 0) 0 else parsedChapters
            return Progress(totalBytes, done, chapters, tags)
        }
    }
}
