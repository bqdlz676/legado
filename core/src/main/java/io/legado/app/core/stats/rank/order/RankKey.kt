package io.legado.app.core.stats.rank.order

import io.legado.app.core.stats.rank.agg.BookStat

/**
 * 排行依据三档：读数（累计字数）/ 时长（累计毫秒）/ 进度（百分比）。
 *
 * 三档共用同一个书维统计快照；取哪一档数值由本枚举的 [measureOf] 统一出口，排序层与
 * 并列层不再各自写字段分支，避免档位口径漂移。
 */
enum class RankKey(
    val label: String,
) {
    /** 按累计字数降序。 */
    CHARS("读数"),

    /** 按累计时长（毫秒）降序。 */
    DURATION_MS("时长"),

    /** 按进度百分比降序。 */
    PROGRESS("进度"),
    ;

    /** 取某统计在本档上的可比数值。 */
    fun measureOf(stat: BookStat): Long = when (this) {
        CHARS -> stat.totalChars
        DURATION_MS -> stat.totalMs
        PROGRESS -> stat.progress.toLong()
    }
}
