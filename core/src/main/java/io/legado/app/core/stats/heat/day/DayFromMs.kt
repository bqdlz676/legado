package io.legado.app.core.stats.heat.day

/**
 * 毫秒时间戳 → 日序数换算纯函数件。
 *
 * 口径：`ms` 为 UTC 毫秒（epoch millis）；本地日界 = UTC 时刻加上时区偏移秒数后，按整日界截断。
 * 偏移非法（超出 ±18:00 世界覆盖范围）钳为 0，按 UTC 日界回算，不抛异常、不读默认时区。
 *
 * 为什么偏移由入参给：内核不持系统时钟、不查时区规则表；上层拿到当前偏移后传入，同一份输入
 * 两次调用结果完全一致。
 */
object DayFromMs {

    /** 合法偏移上限：±18 小时 = 64800 秒；超出即非法。 */
    const val MAX_OFFSET_SECONDS: Int = 18 * 3600

    /** 一日毫秒数。 */
    private const val DAY_MS: Long = 86_400_000L

    /**
     * 由 UTC 毫秒与时区偏移秒数换当日 [DayKey]。
     *
     * @param ms UTC 毫秒时间戳，可负（早于 1970）
     * @param offsetSeconds 本地相对 UTC 的偏移秒数（东八区 = 8*3600）；非法钳 0
     */
    fun dayOf(ms: Long, offsetSeconds: Int): DayKey {
        val offset = if (offsetSeconds in -MAX_OFFSET_SECONDS..MAX_OFFSET_SECONDS) {
            offsetSeconds
        } else {
            0
        }
        val localMs = ms + offset.toLong() * 1000L
        val epochDay = Math.floorDiv(localMs, DAY_MS)
        return DayKey.fromEpochDay(epochDay)
    }
}
