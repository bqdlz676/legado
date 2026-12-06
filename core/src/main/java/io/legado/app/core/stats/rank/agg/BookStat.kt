package io.legado.app.core.stats.rank.agg

/**
 * 一次按书上报的阅读记录（不可变纯数据；聚合层只读它，不就地改字段）。
 *
 * 口径对齐既有 stats 层：时长单位毫秒（对齐 ReadingSpan.durationMs），读数为字数（对齐
 * ReadingSpan.chars）；时刻为 epoch 毫秒，由上层入参注入，本层不读系统钟、不查时区。
 *
 * @param bookId 书籍标识；同书才合并，不同书不混并。
 * @param bookName 书名快照；聚合时只留存第一次见到的名字，后续同书上报不改名。
 * @param chars 本次阅读字数；非正（≤0）条目由聚合层忽略，不入书维统计。
 * @param durationMs 本次阅读时长毫秒；负值在归并时钳 0，不计负时长。
 * @param progress 本次进度百分比；归并时钳到 0..100。
 * @param readMs 本次阅读时刻（epoch 毫秒，上层注入）。
 */
data class BookRead(
    val bookId: String,
    val bookName: String,
    val chars: Int,
    val durationMs: Long,
    val progress: Int,
    val readMs: Long,
)

/**
 * 书维统计快照：一本书的累计读数、累计时长、最后阅读时刻与进度。
 *
 * 钳制口径：累计读数 / 累计时长负值一律钳 0；进度百分比钳到 0..100。构造走 [create]
 * 工厂，出口字段恒在合法区间内，不把负值或越界进度外露。
 *
 * @param bookId 书籍标识。
 * @param bookName 书名快照（首见名）。
 * @param totalChars 累计读数（字数，非负）。
 * @param totalMs 累计时长（毫秒，非负）。
 * @param lastReadMs 最后阅读时刻（epoch 毫秒，取全书最晚一条）。
 * @param progress 进度百分比（0..100）。
 */
data class BookStat(
    val bookId: String,
    val bookName: String,
    val totalChars: Long,
    val totalMs: Long,
    val lastReadMs: Long,
    val progress: Int,
) {

    companion object {
        /** 进度百分比下限。 */
        const val MIN_PROGRESS = 0

        /** 进度百分比上限。 */
        const val MAX_PROGRESS = 100

        /**
         * 工厂构造：读数 / 时长负值钳 0，进度钳 [MIN_PROGRESS]..[MAX_PROGRESS]。
         */
        fun create(
            bookId: String,
            bookName: String,
            totalChars: Long,
            totalMs: Long,
            lastReadMs: Long,
            progress: Int,
        ): BookStat = BookStat(
            bookId = bookId,
            bookName = bookName,
            totalChars = totalChars.coerceAtLeast(0L),
            totalMs = totalMs.coerceAtLeast(0L),
            lastReadMs = lastReadMs,
            progress = progress.coerceIn(MIN_PROGRESS, MAX_PROGRESS),
        )
    }
}
