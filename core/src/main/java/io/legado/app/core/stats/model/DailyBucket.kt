package io.legado.app.core.stats.model

/**
 * 单日阅读聚合桶（不可变纯数据）。
 *
 * 日序 [dayIndex] 是纯序数（自纪元起的天数，由毫秒数整除日长得来），本层不把它渲染成
 * 年月日；时区偏移、日界平移一律由上层入参决定，内核不读默认时区、不调系统日历。
 *
 * @param dayIndex 日序数；同日桶相加，异日桶禁止相加。
 * @param minutes 当日阅读分钟数（整数，毫秒折算后向下取整）。
 * @param chars 当日阅读字数。
 * @param books 当日读过的去重书籍数；聚合层按书号去重后回填。
 */
data class DailyBucket(
    val dayIndex: Int,
    val minutes: Int,
    val chars: Int,
    val books: Int,
) {

    /**
     * 同日桶相加：分钟、字数、书籍数逐项累加，日序保持不变。
     *
     * @throws IllegalArgumentException 当日序不同时抛出：跨日混桶会把连续打卡串与日均口径
     * 搅乱，异日合并必须由分桶层重新归日，不在这里静默择一。
     */
    fun plus(other: DailyBucket): DailyBucket {
        if (dayIndex != other.dayIndex) {
            throw IllegalArgumentException(
                "异日桶禁止相加：本桶 dayIndex=$dayIndex，另一桶 dayIndex=${other.dayIndex}",
            )
        }
        return DailyBucket(
            dayIndex = dayIndex,
            minutes = minutes + other.minutes,
            chars = chars + other.chars,
            books = books + other.books,
        )
    }
}
