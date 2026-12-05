package io.legado.app.core.a2.roman2

/**
 * 罗马数字三态标记（包内自声明，不跨包引用）：
 * - PLAIN：规范形校验通过，原文即标准大写罗马串。
 * - ASSUMED：原文为小写或带首尾空白，按不区分大小写 / 去空白推定接受，回执留规范大写形。
 * - CLAMPED：整数超出 1..3999 上界，钳制到 3999；下界 ≤0 直接判非法。
 * - INVALID：空串、非法字符、减法形违规（IIII / VX / IC 等）或解析值越界。
 *
 * 为什么三态分开而不是一个 boolean：推定串与钳制串在对账链路里可信度不同，
 * 混桶后上层无法区分“原件规范”与“归一后可用”，缺项要回源复核的会被悄悄放过。
 */
enum class RomanMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 校验失败类别。 */
enum class RomanIssueKind2 {
    EMPTY,          // 空串或去空白后为空
    ILLEGAL_CHAR,   // 出现 I V X L C D M 以外字符
    BAD_SUBTRACT,   // 减法形违规：连写超三次、V/L/D 重复、非法减位组合
    OUT_OF_RANGE,   // 解析值不在 1..3999
    ZERO_OR_NEG,    // 入参 ≤0，罗马数字不从零起
}

/**
 * 校验失败定位项。
 * @property kind 失败类别
 * @property at 规范化串内 0 基下标；-1 表示无法定位到单字符（整段范围 / 结构问题）
 * @property detail 人读说明，仅留痕不参与计算
 */
data class RomanIssue2(
    val kind: RomanIssueKind2,
    val at: Int,
    val detail: String,
)

/**
 * 罗马数字互转回执。
 * @property raw 输入原文（toRoman 时为入参数字的十进制串）
 * @property value 整数值；非法态为 null
 * @property text 规范罗马形；非法态为 null
 * @property mark 三态标记
 * @property issue 失败定位；通过态为 null
 */
data class RomanOut2(
    val raw: String,
    val value: Int?,
    val text: String?,
    val mark: RomanMark2,
    val issue: RomanIssue2?,
)
