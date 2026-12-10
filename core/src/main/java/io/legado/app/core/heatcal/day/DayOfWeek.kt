package io.legado.app.core.heatcal.day

/**
 * 星期换算：周一=1 … 周日=7。
 * 锚点：1970-01-01 为周四（=4），其余日序按 7 天循环向前、向后推。
 */
object DayOfWeek {

    // 1970-01-01 的星期值（周四）；所有星期推算都以它为锚，避免引用系统日历 API。
    private const val ANCHOR_DOW: Int = 4

    /**
     * 由日序求星期（1=周一，7=周日）。
     * 负数日序先取非负模 7，保证历史日期落在正确星期，而不是得到负余数。
     */
    fun of(dayIndex: Long): Int {
        // 先把日序折到 0..6 的非负余数，再按锚点偏移；两次取模兜底，避免偏移后越界。
        val r = ((dayIndex % 7) + 7) % 7
        // 结果值域 1..7（星期编号），显式收起为 Int；不把返回类型改 Long，避免波及文件外调用点
        return ((((r + ANCHOR_DOW - 1) % 7) + 7) % 7 + 1).toInt()
    }
}
