package io.legado.app.core.stats.hourband.slot

import io.legado.app.core.stats.heat.day.DayFromMs
import io.legado.app.core.stats.heat.day.DayKey

/**
 * 毫秒时间戳 → 本地整点小时 + 日期键 的纯函数件。
 *
 * 口径对齐 [DayFromMs]：`ms` 为 UTC 毫秒（epoch millis，可负）；本地时刻 = UTC 时刻加时区偏移秒数，
 * 再按日界截断出小时与日键。偏移非法（超出 ±18:00 世界覆盖范围）钳 0，按 UTC 回算；
 * 不读系统钟、不查时区规则表，同一份输入两次调用结果一致。
 *
 * 为什么日期键复用 [DayKey]：日界截断口径在 heat.day 已定，本层只补小时一维，不另造日期序数。
 */
object HourOfMs {

    private const val HOUR_MS: Long = 3_600_000L
    private const val DAY_MS: Long = 86_400_000L

    /**
     * 本地时刻结果。
     *
     * @property hour 本地整点 0..23
     * @property day 本地日键（含偏移后的日界归属）
     */
    data class Local(
        val hour: Int,
        val day: DayKey,
    )

    /**
     * 由 UTC 毫秒与时区偏移秒数换本地小时与日键。
     *
     * @param ms UTC 毫秒时间戳，可负（早于 1970）
     * @param offsetSeconds 本地相对 UTC 的偏移秒数（东八区 = 8*3600）；非法钳 0
     */
    fun at(ms: Long, offsetSeconds: Int): Local {
        val offset = if (offsetSeconds in -DayFromMs.MAX_OFFSET_SECONDS..DayFromMs.MAX_OFFSET_SECONDS) {
            offsetSeconds
        } else {
            0
        }
        val localMs = ms + offset.toLong() * 1000L
        // 取正余数：负毫秒同样能落进 0..23 格，早年份不出现负小时。
        val hour = floorMod(localMs, DAY_MS) / HOUR_MS
        val day = DayFromMs.dayOf(ms, offsetSeconds)
        return Local(hour.toInt(), day)
    }

    /** 对正除数取非负余数；纯算术实现，不依赖平台取模规则。 */
    private fun floorMod(a: Long, b: Long): Long = ((a % b) + b) % b
}
