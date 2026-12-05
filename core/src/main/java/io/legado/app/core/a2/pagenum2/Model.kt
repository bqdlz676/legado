package io.legado.app.core.a2.pagenum2

/**
 * 页码三态标记（包内自声明，不跨包引用）：
 * - PLAIN：形态规范、数值在界内，原文即标准写法。
 * - ASSUMED：首尾空白推定剥离、罗马小写推定大写、全角数字推定半角后接受。
 * - CLAMPED：解析值超出上界 [PageNumRules2.MAX]，钳制到上界入账。
 * - INVALID：空串、非法字符、数值越界、分数左右错配或整行非页码行。
 *
 * 为什么三态分开而不是一个 boolean：推定串与钳制串可信度不同，混桶后上层
 * 无法区分「原件规范」与「归一后可用」，需回源复核的会被悄悄放过。
 */
enum class PageNumMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 页码五形态 + 非页码行。 */
enum class PageForm2 {
    DI_JIE,   // 第N页
    DASHED,   // - N -
    FRACTION, // N/M
    ROMAN,    // 罗马页码
    HAN,      // 中文数字页
    NONE,     // 非页码行
}

/** 校验失败类别。 */
enum class PageIssueKind2 {
    EMPTY,         // 空串或去空白后为空
    ILLEGAL_CHAR, // 含当前形态不允许的字符
    BAD_RANGE,    // 解析值 ≤0 或超位阶上限
    BAD_PAIR,     // 分数 N/M 中 N > M，左右错配
    NOT_PAGE_LINE, // 五种形态均不匹配
}

/**
 * 校验失败定位项。
 * @property kind 失败类别
 * @property line 1 基行号；-1 表示整段入参
 * @property at 行内 0 基下标；-1 表示无法定位
 * @property detail 人读说明，仅留痕不参与计算
 */
data class PageIssue2(
    val kind: PageIssueKind2,
    val line: Int,
    val at: Int,
    val detail: String,
)

/**
 * 单行页码识别回执。
 * @property raw 原始行文本
 * @property value 页码值（1 基）；非法态为 null
 * @property total 分数形态的分母 M；其余形态为 null
 * @property form 命中形态
 * @property mark 三态标记
 * @property issue 失败定位；通过态为 null
 */
data class PageNumOut2(
    val raw: String,
    val value: Int?,
    val total: Int?,
    val form: PageForm2,
    val mark: PageNumMark2,
    val issue: PageIssue2?,
)

/** 序列中的一帧有效页码。 */
data class SeqEntry2(
    val line: Int,
    val out: PageNumOut2,
)

/** 跳号 / 回落留痕项。 */
data class Jump2(
    val from: Int,
    val to: Int,
    val atLine: Int,
    val detail: String,
)

/** 剥离出的页眉页脚页码行。 */
data class StripLine2(
    val line: Int,
    val raw: String,
    val out: PageNumOut2,
)

/**
 * 一整段多行文本的页码画像：正文与剥离页码行分账，序列单调性留痕。
 * @property body 非页码正文行（保持原序）
 * @property pageLines 剥离出的页码行（页眉 / 页脚）
 * @property entries 按行序排列的有效页码帧
 * @property skips 向上跳号留痕（to > from+1）
 * @property drops 向下回落留痕（to < from）
 * @property repeatCount 同值重复帧数
 */
data class PageBlock2(
    val body: List<String>,
    val pageLines: List<StripLine2>,
    val entries: List<SeqEntry2>,
    val skips: List<Jump2>,
    val drops: List<Jump2>,
    val repeatCount: Int,
)
