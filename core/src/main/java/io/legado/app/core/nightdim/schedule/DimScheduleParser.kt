package io.legado.app.core.nightdim.schedule

/**
 * 定时窗口字符串解析；纯字符串手工切分，不引入 java.time 或正则库依赖。
 */
object DimScheduleParser {

    /**
     * 接受形如 "22:30-06:30@40" 的串；小时/分钟越界、格式缺段、亮度非法均返回 null。
     */
    fun parse(raw: String): DimSchedule? {
        val atSplit = raw.split("@")
        if (atSplit.size != 2) return null

        val level = atSplit[1].trim().toIntOrNull() ?: return null
        if (level !in 0..100) return null

        val dashSplit = atSplit[0].split("-")
        if (dashSplit.size != 2) return null
        val start = parseMinute(dashSplit[0].trim()) ?: return null
        val end = parseMinute(dashSplit[1].trim()) ?: return null

        return DimSchedule(start, end, level)
    }

    /** "HH:MM" → 当天分钟；任一段为空、非数字或越界返回 null。 */
    private fun parseMinute(token: String): Int? {
        val colon = token.split(":")
        if (colon.size != 2) return null
        val hour = colon[0].trim().toIntOrNull() ?: return null
        val minute = colon[1].trim().toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }
}
