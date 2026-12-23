package io.legado.app.ui.book.read.stats

import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * 单段阅读会话留痕（不可变纯数据；落库即 JSONL 一行）。
 *
 * 字段口径（与 core `ReadingStatsAggregator.SessionEvent` 对齐，便于直接转接聚合）：
 * - [id] 会话稳定标识（一次进章到收口的留痕），去重与回源据此复合时间戳判定。
 * - [startedAt] / [endedAt] epoch 毫秒；会话起 / 止，须后者晚于前者。
 * - [bookUrl] / [bookName] / [author] 书卷身份；缺失身份串回落空串，不落 null。
 * - [chapterStart] / [chapterEnd] 起始 / 结束章序号（非负）；差值 > 1 判跳读归内核口径。
 * - [charsRead] 本段推进字数（W85 字符序列长度口径，页正文字符长度合计），≥ 0。
 * - [pageCount] 本段翻页 / 滚动次数，≥ 0。
 */
data class ReadStatsEvent(
    val id: String,
    val startedAt: Long,
    val endedAt: Long,
    val bookUrl: String,
    val bookName: String,
    val author: String,
    val chapterStart: Int,
    val chapterEnd: Int,
    val charsRead: Int,
    val pageCount: Int,
) {

    /** 序列化为 JSON 行；落盘只走本出口，字段名不散落别处。 */
    fun toJson(): String = GSON.toJson(this)

    companion object {
        /** 解码一行；空白 / 脏数据回落 null，由读侧跳过，不抛穿透到页面。 */
        fun fromJson(line: String?): ReadStatsEvent? {
            if (line.isNullOrBlank()) return null
            return GSON.fromJsonObject<ReadStatsEvent>(line.trim()).getOrNull()
        }
    }
}
