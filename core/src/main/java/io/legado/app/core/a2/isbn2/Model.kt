package io.legado.app.core.a2.isbn2

/**
 * 书号三态标记（包内自声明，不跨包引用）：
 * - PLAIN：原样输入经核验通过，无需归一补正。
 * - ASSUMED：缺末位校验位，由前序位推定期望校验位；回执附推定值，不冒充已验原件。
 * - CLAMPED：输入含可归一字段（全角数字、小写 x、全角连字符 / 空格混排），钳制到规范形后通过。
 * - INVALID：长度错、含非法字符、校验位不符或前缀非法；回执附定位信息。
 *
 * 为什么三态分开而不是一个 boolean：推定值与钳制值在对账链路里可信度不同，
 * 混桶后上层无法区分“原件有效”与“补正后有效”，缺项要回源复核的会被悄悄放过。
 */
enum class IsbnMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 书号形态：ISBN-10 / ISBN-13 / ISSN / 无法识别。 */
enum class IsbnFormat2 { ISBN10, ISBN13, ISSN, UNKNOWN }

/** 校验失败类别。 */
enum class IsbnIssueKind2 {
    EMPTY,            // 空串，或剥离标号与分隔符后为空
    WRONG_LENGTH,     // 位数不符合任何已知形态
    NON_DIGIT,       // 数字位出现非法字符
    BAD_CHECK_DIGIT, // 校验位不符
    BAD_PREFIX,      // EAN 前缀不在已知段
    BAD_X_POSITION   // 校验位 X 出现在末位以外
}

/**
 * 校验失败定位项。
 * @param kind 失败类别
 * @param at 规范化串内 0 基下标；-1 表示无法定位到单字符（整段长度 / 前缀问题）
 * @param detail 人读说明，仅留痕不参与计算
 */
data class IsbnIssue2(val kind: IsbnIssueKind2, val at: Int, val detail: String)

/**
 * 一次书号核验回执。
 * @param format 识别形态
 * @param canonical 归一后的规范串（数字 + 末位大写 X，无分隔符）
 * @param checkDigit 核验或推定的校验位；非法态为 null
 * @param prefix 归一前缀：ISBN-13 三位 EAN；ISBN-10 推定挂接的 978；ISSN 固定 "ISSN"
 * @param mark 三态标记
 * @param issue 失败定位；通过态为 null
 */
data class IsbnRead2(
    val format: IsbnFormat2,
    val canonical: String,
    val checkDigit: Char?,
    val prefix: String,
    val mark: IsbnMark2,
    val issue: IsbnIssue2?,
)
