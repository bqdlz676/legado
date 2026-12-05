package io.legado.app.core.a2.nparse2

/**
 * 数字解析三态标记（包内自声明，不跨包引用）：
 * - PLAIN：数字、单位后缀、百分比解析明确。
 * - ASSUMED：首尾空白推定剥离后解析成功；原值留痕在 raw。
 * - CLAMPED：区间下界大于上界，回执保留两端原值，标记反转待上层纠偏。
 * - INVALID：空串、尾部残留字符、数字溢出 Long 范围或区间分隔符缺失 / 重复。
 */
enum class NparseMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单值解析回执。
 * @property raw 输入原文
 * @property value 解析数值；非法态为 null
 * @property suffix 识别到的单位后缀（万 / 亿 / k / K / M）；null 记无后缀
 * @property percent 是否带百分号
 * @property mark 三态标记
 * @property issue 失败说明，仅留痕不参与计算
 */
data class NumOut2(
    val raw: String,
    val value: Long?,
    val suffix: String?,
    val percent: Boolean,
    val mark: NparseMark2,
    val issue: String?,
)

/**
 * 区间解析回执。
 * @property raw 输入原文
 * @property low 下界；非法态为 null
 * @property high 上界；非法态为 null
 * @property mark 三态标记
 * @property invalid 任一端不可解析或区间反转即 true
 * @property issue 失败 / 反转说明，仅留痕不参与计算
 */
data class RangeOut2(
    val raw: String,
    val low: Long?,
    val high: Long?,
    val mark: NparseMark2,
    val invalid: Boolean,
    val issue: String?,
)
