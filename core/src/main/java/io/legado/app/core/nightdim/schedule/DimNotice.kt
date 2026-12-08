package io.legado.app.core.nightdim.schedule

/**
 * 窗口人类可读描述；分钟补零成 HH:MM，输出与系统通知格式解耦。
 */
object DimNotice {

    /**
     * 输出形如 "22:30–06:30 亮度40%"；level 夹紧到 0..100 再显示。
     */
    fun describe(s: DimSchedule): String {
        val start = formatMinute(s.startMinuteOfDay)
        val end = formatMinute(s.endMinuteOfDay)
        val level = if (s.level < 0) 0 else if (s.level > 100) 100 else s.level
        return "$start–$end 亮度$level%"
    }

    /** 分钟数 → "HH:MM"；小时/分钟均两位补零，越界按 00:00..23:59 兜底。 */
    private fun formatMinute(minuteOfDay: Int): String {
        val safe = if (minuteOfDay < 0) 0 else if (minuteOfDay > 1439) 1439 else minuteOfDay
        val hour = safe / 60
        val minute = safe % 60
        return "${hour.padTwo()}:${minute.padTwo()}"
    }

    /** 单位数补前导零；两位及以上原样返回。 */
    private fun Int.padTwo(): String = if (this < 10) "0$this" else toString()
}
