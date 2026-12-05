package io.legado.app.core.a2.hmsfmt2

import kotlin.math.abs

/**
 * 时分秒辅助件：时间单位常量、零填位、段值校验与总秒数拆解。
 *
 * 为什么规则表单独成件：核心件只做回执编排，段值边界与秒数分解收敛在本件；
 * 后续若要扩展毫秒段或新档位，只动本件字典与算式，不动回执口径。
 *
 * 纯内存算术：无 IO、无线程、无可变全局；入参出参均不可变。
 */
object HmsRules2 {

    const val SECONDS_PER_MINUTE: Int = 60
    const val SECONDS_PER_HOUR: Int = 3600
    const val SECONDS_PER_DAY: Int = 86400

    /** 分 / 秒段合法上界：0..59；小时与天数段不设上界。 */
    const val SUB_HOUR_MAX: Int = 59

    /** 两位零填位：5 → "05"，12 → "12"。 */
    fun pad2(n: Int): String = n.toString().padStart(2, '0')

    /** 段内是否全为数字且非空。 */
    fun allDigits(seg: String): Boolean = seg.isNotEmpty() && seg.all { it.isDigit() }

    /** 分 / 秒段夹回 0..59。 */
    fun clampSubHour(v: Int): Int = v.coerceIn(0, SUB_HOUR_MAX)

    /** 总秒数拆解为天 / 时 / 分 / 秒（取绝对值，符号由回执层保留）。 */
    fun decompose(totalSeconds: Long): Decomposed {
        val absTotal = abs(totalSeconds)
        val days = (absTotal / SECONDS_PER_DAY).toInt()
        val hours = ((absTotal % SECONDS_PER_DAY) / SECONDS_PER_HOUR).toInt()
        val minutes = ((absTotal % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE).toInt()
        val seconds = (absTotal % SECONDS_PER_MINUTE).toInt()
        return Decomposed(days, hours, minutes, seconds)
    }

    /** 拆解结果回执。 */
    data class Decomposed(
        val days: Int,
        val hours: Int,
        val minutes: Int,
        val seconds: Int,
    )
}
