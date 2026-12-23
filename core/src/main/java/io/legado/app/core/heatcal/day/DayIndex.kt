package io.legado.app.core.heatcal.day

/**
 * 日序换算：把毫秒时间戳折算成自 1970-01-01 起的“第几天”。
 * 纯 JVM 实现，不引用系统日期日历类；跨天边界固定为 86_400_000L 毫秒。
 */
object DayIndex {

    // 一天的毫秒数：常量固定，避免运行期时区、夏令时或系统时钟干扰划天（规格要求按 86400000L 划天）。
    private const val DAY_MS: Long = 86_400_000L

    /**
     * 由毫秒时间戳求日序（1970-01-01 = 0）。
     * 负时间戳必须向下取整（floor toward -∞）：-1ms 仍属于第 -1 天，不能向 0 靠拢而丢日。
     */
    fun of(nowMs: Long): Long {
        // Long 原生除法向 0 截断，负数会误向上靠拢；正数直接整除，负数先退到上一个整天边界再除。
        return if (nowMs >= 0) nowMs / DAY_MS else (nowMs - DAY_MS + 1) / DAY_MS
    }
}
