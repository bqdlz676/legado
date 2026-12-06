package io.legado.app.ui2.statspage.state

/**
 * 统计区间：近一周 / 近一月 / 近一年。区间边界按日序日界，左闭右开 `[0, days)`。
 */
enum class StatsRange {
    Week,
    Month,
    Year,
    ;

    /** 区间覆盖的天数上限（日序 0 起算，含端点 days-1，不含 days）。 */
    fun days(): Int = when (this) {
        Week -> DAYS_WEEK
        Month -> DAYS_MONTH
        Year -> DAYS_YEAR
    }
}

/**
 * 区间切片：保留 dayIndex 落在 `[0, range.days())` 内的点，按 dayIndex 升序返回。
 * 空表返回空表；负日序 / 越界日序剔除；分钟原样透传，不改写。
 */
fun slice(daily: List<DayPoint>, range: StatsRange): List<DayPoint> {
    val bound = range.days()
    return daily
        .filter { it.dayIndex >= 0 && it.dayIndex < bound }
        .sortedBy { it.dayIndex }
}

/** 区间人读标题，用于页头分段切换文案。 */
fun rangeTitle(r: StatsRange): String = when (r) {
    StatsRange.Week -> "近一周"
    StatsRange.Month -> "近一月"
    StatsRange.Year -> "近一年"
}

private const val DAYS_WEEK = 7
private const val DAYS_MONTH = 30
private const val DAYS_YEAR = 365
