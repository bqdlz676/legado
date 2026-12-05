package io.legado.app.core.a2.epoch2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 日期合法、换算正常，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：JDN 反解出的格里历日期早于 1582-10-15 切换点，属外推口径，按推定留痕。
 * - [CLAMPED] 越界钳制态：日序号超出当月天数，夹回当月末日。
 * - [INVALID] 非法输入态：年份 / 月份越界、日序号小于 1、时分秒越界；回执留痕不参与强结论。
 */
enum class EpochMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 历法口径：儒略历 / 格里历。切换点 1582-10-15（格里历）。 */
enum class CalendarStyle2 { JULIAN, GREGORIAN }

/**
 * 年月日回执。
 *
 * @param year 公元纪年；1..9999 为合法带
 * @param month 月份 1..12
 * @param day 日序号；越界时已钳回当月末日
 * @param style 历法口径
 * @param mark 三态标记
 */
data class DateYmd2(
    val year: Int,
    val month: Int,
    val day: Int,
    val style: CalendarStyle2,
    val mark: EpochMark2,
)

/**
 * JDN 回执：儒略日数与对应年月日。
 *
 * @param jdn 整数儒略日数（正午起算口径的日序号）；非法回执回 0
 * @param date 对应年月日
 */
data class JdnStamp2(val jdn: Long, val date: DateYmd2)

/**
 * 纪元秒回执。
 *
 * @param jdn 对应 JDN
 * @param unixSeconds POSIX 纪元秒（1970-01-01 00:00:00Z 起算，不计闰秒）；非法回执回 0
 * @param mark 三态标记
 */
data class EpochStamp2(val jdn: Long, val unixSeconds: Long, val mark: EpochMark2)
