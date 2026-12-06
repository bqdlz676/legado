package io.legado.app.core.reading.model

/**
 * 阅读位置：章号 + 章内字符偏移 + 全书进度百分比。
 *
 * 三层定位各管一段：[chapterIndex] 选章、[charOffset] 定位章内、[percent] 只作展示
 * 快照，恢复位置时以章号 + 偏移为准，percent 由 [normalized] 按当前章表重算，不沿用
 * 旧快照值（旧章表可能增删章，旧 percent 已失真）。
 *
 * @param chapterIndex 章号；越界值由 [normalized] 夹到有效范围
 * @param charOffset 章内字符偏移；越界值由 [normalized] 夹到 `[0, 章长]`
 * @param percent 全书进度 `0f..1f`；仅展示用，重算后覆盖
 */
data class ReadingPosition(
    val chapterIndex: Int,
    val charOffset: Int,
    val percent: Float,
) {

    /**
     * 归一化到给定章表：章号夹到 `[0, lastIndex]`，字符偏移夹到本章 `[0, length]`，
     * [percent] 按「全文字符位置 / 总字数」重算。
     *
     * 空章表兜底为书首 `(0, 0, 0f)`，不抛异常；总字数为 0 时 percent 记 0f，不除零。
     * 脏入参（负章号、超长偏移、空表）一律贴到最近合法位置，而不是保留原值让上层炸。
     */
    fun normalized(chapters: List<ChapterRef>): ReadingPosition {
        if (chapters.isEmpty()) return ReadingPosition(0, 0, 0f)

        val clampedChapter = chapterIndex.coerceIn(0, chapters.lastIndex)
        val ref = chapters[clampedChapter]
        val clampedOffset = charOffset.coerceIn(0, ref.length)

        val totalChars = chapters.sumOf { it.length }.coerceAtLeast(1)
        val globalOffset = ref.startOffset + clampedOffset
        val recomputedPercent = globalOffset.toFloat() / totalChars

        return ReadingPosition(
            chapterIndex = clampedChapter,
            charOffset = clampedOffset,
            percent = recomputedPercent,
        )
    }
}
