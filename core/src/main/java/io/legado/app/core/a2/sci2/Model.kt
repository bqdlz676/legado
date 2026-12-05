package io.legado.app.core.a2.sci2

/**
 * 科学计数法三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN]：规范 `d.dddE±n` 大写形，无推定、钳制、非法情形。
 * - [ASSUMED]：兜底推定态：小写 `e`、首尾空白、裸十进制（无指数段，按指数 0 推定）。
 * - [CLAMPED]：越界钳制态：解析值超出 Double 有限范围，钳制到 ±MAX_VALUE。
 * - [INVALID]：非法输入态：空串、非法字符、指数段残缺、非有限字面量；回执留痕不参与强结论。
 *
 * 为什么三态分开而不是一个 boolean：推定串与钳制串在对账链路里可信度不同，
 * 混桶后上层无法区分「原件规范」与「归一后可用」，缺项要回源复核的会被悄悄放过。
 */
enum class SciMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 校验失败类别。 */
enum class SciIssueKind2 {
    EMPTY,          // 空串或去空白后为空
    ILLEGAL_CHAR,   // 出现数字 / 小数点 / 指数符号以外字符
    BAD_SHAPE,      // 尾数缺数字、小数点重复等形态问题
    BAD_EXPONENT,   // 指数段残缺或含非数字
    NON_FINITE,     // 字面量即 NaN / Infinity
    OUT_OF_RANGE,   // 计算值超出有限范围，已钳制
}

/**
 * 校验失败定位项。
 *
 * @property kind 失败类别
 * @property at 原文内 0 基下标；-1 表示无法定位到单字符（整段范围 / 结构问题）
 * @property detail 人读说明，仅留痕不参与计算
 */
data class SciIssue2(
    val kind: SciIssueKind2,
    val at: Int,
    val detail: String,
)

/**
 * 科学计数法回执。
 *
 * @property raw 输入原文（format 时为入参数值的十进制串）
 * @property mantissa 归一尾数（含符号位）；非法态为 null
 * @property exponent 十进制指数；非法态为 null
 * @property sign 符号位：-1 负、0 零、+1 正；零位保留正负零区分（负零记 -1）
 * @property text 归一规范形 `d.dddE±n`；非法态为 null
 * @property mark 三态标记
 * @property issue 失败定位；通过态为 null
 */
data class SciOut2(
    val raw: String,
    val mantissa: Double?,
    val exponent: Int?,
    val sign: Int,
    val text: String?,
    val mark: SciMark2,
    val issue: SciIssue2?,
)
