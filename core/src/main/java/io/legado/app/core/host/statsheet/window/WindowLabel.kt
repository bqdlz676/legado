package io.legado.app.core.host.statsheet.window

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.WeekFields

/**
 * 窗口展示标签：把半开窗口渲染成视图行上的中文短标签。
 *
 * 口径：
 * - 日：`12/6`（月/日）；
 * - 周：`第 N 周 · 12/7–12/13`，N 取 ISO 周年内周序，区间为周一到周日，终点排他窗回退一日；
 * - 月：`2026年12月`。
 *
 * 时区由构造注入，与切分器同一口径；本件不读系统钟，纯格式推导。
 */
class WindowLabel(private val zoneId: ZoneId) {

    /**
     * 渲染窗口标签。
     *
     * @param window 待展示窗口。
     * @return 按口径拼好的中文标签；不返回 null。
     */
    fun label(window: StatsWindow): String {
        val start = Instant.ofEpochMilli(window.startMs).atZone(zoneId)
        val endExclusive = Instant.ofEpochMilli(window.endMs).atZone(zoneId)
        return when (window.type) {
            StatsWindow.Type.DAY -> "${start.monthValue}/${start.dayOfMonth}"
            StatsWindow.Type.WEEK -> {
                val weekNo = start.get(WeekFields.ISO.weekOfWeekBasedYear())
                val lastDay = endExclusive.minusDays(1)
                "第 $weekNo 周 · ${start.monthValue}/${start.dayOfMonth}–" +
                    "${lastDay.monthValue}/${lastDay.dayOfMonth}"
            }
            StatsWindow.Type.MONTH -> "${start.year}年${start.monthValue}月"
        }
    }
}
