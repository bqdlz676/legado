package io.legado.app.core.stats.rank.view

import io.legado.app.core.stats.rank.agg.BookStat

/**
 * 榜单一行：行号、书 id、书名、读数展示串、进度展示串。
 *
 * 展示串只做纯格式化，不读视图尺寸、不接资源文案；单位口径：读数为字数，进度为百分比。
 *
 * @param rank 行号 / 名次（1 起）。
 * @param bookId 书籍标识。
 * @param bookName 书名；空名兜底为「未命名」。
 * @param charsText 读数展示串（字数 / 万字）。
 * @param progressText 进度展示串（带百分号）。
 */
data class RankRow(
    val rank: Int,
    val bookId: String,
    val bookName: String,
    val charsText: String,
    val progressText: String,
) {

    companion object {
        /** 由书维统计组装一行；行号由名次层给定。 */
        fun from(stat: BookStat, rank: Int): RankRow = RankRow(
            rank = rank,
            bookId = stat.bookId,
            bookName = stat.bookName.ifBlank { "未命名" },
            charsText = formatChars(stat.totalChars),
            progressText = "${stat.progress}%",
        )

        /**
         * 字数展示：≥10000 折万字（一位小数，尾零省略），否则整字；负值按 0 计。
         */
        fun formatChars(chars: Long): String {
            val c = chars.coerceAtLeast(0L)
            if (c < 10_000L) return "$c 字"
            val wan = c / 1_0000.0
            val whole = wan.toLong()
            val frac = ((wan - whole) * 10).toInt()
            return if (frac == 0) "$whole 万字" else "$whole.$frac 万字"
        }
    }
}
