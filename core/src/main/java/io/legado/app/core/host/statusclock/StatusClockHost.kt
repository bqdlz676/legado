package io.legado.app.core.host.statusclock

/**
 * 顶栏时钟迁移器（纯 JVM，可单测）。
 *
 * 判据对应：
 * - 显示文本：HH:mm 两位零填充拼接；24 小时制直取小时，12 小时制 0 点归 12 点；
 * - 跨日刷新：当前分钟为当天最后一分钟（23:59）时，下一次刷新跨过零点；
 * - 下次刷新毫秒：距下一分钟边界的整毫秒数，正好落在边界上则顺延一个完整分钟；
 * - 越界分钟钳制回 [0,1439] 走 Degraded；nowMs 为负走 Failed；读数缺失走 Empty。
 */
class StatusClockHost {

    /** 最近一次收口结果；初始为未读数空态，不使用 null。 */
    var outcome: ClockOutcome = ClockOutcome.Empty(
        reasonKey = "clock.initial",
        suggestion = "尚未收到时刻读数，顶栏时钟先留空",
    )
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: StatusClockStats = StatusClockStats.Empty
        private set

    /**
     * 由分钟序号与时钟基准毫秒戳收口显示结果。
     *
     * @param minuteOfDay 当天分钟序号，合法区间 [0,1439]。
     * @param hour24 true 为 24 小时制，false 为 12 小时制。
     * @param nowMs 调用方给定的当前毫秒戳，必须非负；本方法不读系统时钟。
     */
    fun render(minuteOfDay: Int, hour24: Boolean, nowMs: Long): ClockOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (nowMs < 0L) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            outcome = ClockOutcome.Failed(
                errorKey = "clock.now-negative",
                suggestion = "nowMs 必须为非负毫秒戳，丢弃本次时钟刷新",
            )
            return outcome
        }
        if (minuteOfDay < 0 || minuteOfDay > ClockConst.MAX_MINUTE_OF_DAY) {
            val clamped = minuteOfDay.coerceIn(0, ClockConst.MAX_MINUTE_OF_DAY)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            outcome = ClockOutcome.Degraded(
                text = formatText(clamped, hour24),
                minuteOfDay = clamped,
                hour24 = hour24,
                crossDay = clamped == ClockConst.MAX_MINUTE_OF_DAY,
                nextRefreshMs = nextRefreshMs(nowMs),
                note = "minute-out-of-range",
            )
            return outcome
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        outcome = ClockOutcome.Ready(
            text = formatText(minuteOfDay, hour24),
            minuteOfDay = minuteOfDay,
            hour24 = hour24,
            crossDay = minuteOfDay == ClockConst.MAX_MINUTE_OF_DAY,
            nextRefreshMs = nextRefreshMs(nowMs),
        )
        return outcome
    }

    /** 时刻读数缺失：收口空态文案键与建议，等待回填。 */
    fun missing(): ClockOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        outcome = ClockOutcome.Empty(
            reasonKey = "clock.time-missing",
            suggestion = "等待系统时刻回填，顶栏时钟先留空",
        )
        return outcome
    }

    /** HH:mm 拼接：小时与分钟均两位零填充。 */
    private fun formatText(minuteOfDay: Int, hour24: Boolean): String {
        val h24 = minuteOfDay / 60
        val minute = minuteOfDay % 60
        val hour = if (hour24) h24 else toHour12(h24)
        return "${pad2(hour)}:${pad2(minute)}"
    }

    /** 24 点制小时转 12 点制：0 点与 12 点均显示 12。 */
    private fun toHour12(h24: Int): Int {
        val h = h24 % 12
        return if (h == 0) 12 else h
    }

    /** 整数两位零填充，仅用于时钟时分。 */
    private fun pad2(value: Int): String {
        return if (value < 10) "0$value" else "$value"
    }

    /** 距下一分钟边界的毫秒数；边界时刻顺延完整一分钟，避免刷新间隔为 0。 */
    private fun nextRefreshMs(nowMs: Long): Long {
        val remainder = nowMs % ClockConst.MS_PER_MINUTE
        return if (remainder == 0L) ClockConst.MS_PER_MINUTE else ClockConst.MS_PER_MINUTE - remainder
    }
}
