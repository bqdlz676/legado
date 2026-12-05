package io.legado.app.core.a2.hmsfmt2

/**
 * 时分秒三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN]：规范 `ss` / `mm:ss` / `hh:mm:ss` / `d:hh:mm:ss`，无推定、钳制、非法情形。
 * - [ASSUMED]：兜底推定态：首尾空白、显式正号、整段负号（带符号时长按推定接受，总秒数留负）。
 * - [CLAMPED]：越界钳制态：分 / 秒段超出 0..59，夹回 59；被夹段与总秒数留痕。
 * - [INVALID]：非法输入态：空串、非数字段、冒号形态错误；回执留痕不参与强结论。
 *
 * 为什么三态分开而不是一个 boolean：推定串与钳制串在对账链路里可信度不同，
 * 混桶后上层无法区分「原件规范」与「归一后可用」，缺项要回源复核的会被悄悄放过。
 */
enum class HmsMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 校验失败类别。 */
enum class HmsIssueKind2 {
    EMPTY,          // 空串或去空白后为空
    ILLEGAL_CHAR,   // 段内出现非数字字符
    BAD_SHAPE,      // 冒号段数超出 0..3、段空、首尾冒号等形态问题
    BAD_RANGE,      // 段值越界（钳制前留痕用，回执内已夹回）
}

/**
 * 校验失败定位项。
 *
 * @property kind 失败类别
 * @property at 原文内 0 基下标；-1 表示无法定位到单字符（整段范围 / 结构问题）
 * @property detail 人读说明，仅留痕不参与计算
 */
data class HmsIssue2(
    val kind: HmsIssueKind2,
    val at: Int,
    val detail: String,
)

/** 输出档位：解析按段数推定，生成可显式指定；AUTO 按时长量级自动选档。 */
enum class HmsStyle2 { AUTO, SS, MM_SS, HH_MM_SS, D_HH_MM_SS }

/**
 * 时分秒回执。
 *
 * @property raw 输入原文（format 时为入参总秒数串）
 * @property days 天数段；无天数段为 null
 * @property hours 小时段；ss / mm:ss 档为 null
 * @property minutes 分钟段；ss 档为 null
 * @property seconds 秒段
 * @property totalSeconds 带符号总秒数；非法态为 null
 * @property text 零填位规范形；非法态为 null
 * @property negative 是否带负号（总秒数为负）
 * @property mark 三态标记
 * @property issue 失败定位；通过态为 null
 */
data class HmsOut2(
    val raw: String,
    val days: Int?,
    val hours: Int?,
    val minutes: Int?,
    val seconds: Int?,
    val totalSeconds: Long?,
    val text: String?,
    val negative: Boolean,
    val mark: HmsMark2,
    val issue: HmsIssue2?,
)
