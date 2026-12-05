package io.legado.app.core.a2.qss2

/**
 * 引文三态标记（包内自声明，不跨包引用）：
 * - PLAIN：单行闭合、层级正确、配平无瑕疵。
 * - ASSUMED：跨行续接推定——开引号与闭引号落在不同行，内容按下一行续接拼回。
 * - CLAMPED：层级越界钳制——第三层及错层开引号按当前最深层钳制入账，issue 留痕。
 * - INVALID：未闭合、孤立闭引号、闭引号错配或引注〔〕未配平，值不可信。
 *
 * 为什么三态分开而不是一个 boolean：续接推定串与错层钳制串在对账链路里可信度
 * 不同，混桶后上层无法区分「原件规范」与「归一后可用」，需回源复核的会被放过。
 */
enum class QssMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 校验失败类别。 */
enum class QssIssueKind2 {
    UNCLOSED,        // 到文末仍有开引号未闭合
    ORPHAN_CLOSE,    // 无配对开引号的闭引号，或闭引号与开引号错配
    BAD_DEPTH,       // 层级越界：该层开了错层引号
    UNBALANCED_NOTE, // 书内引注〔〕未配平（孤立开 / 闭括号）
    EMPTY,           // 入参整体为空（无行内容）
}

/**
 * 校验失败定位项。
 * @property kind 失败类别
 * @property line 1 基行号；-1 表示整段无法定位
 * @property at 行内 0 基下标；-1 表示无法定位到单字符
 * @property detail 人读说明，仅留痕不参与计算
 */
data class QssIssue2(
    val kind: QssIssueKind2,
    val line: Int,
    val at: Int,
    val detail: String,
)

/**
 * 一段引文归属记录。
 * @property id 包内序号（1 基，按开引号出现顺序）
 * @property level 层级：0=外层「」，1=内层『』
 * @property text 引号内文本（首尾空白已剥；跨行续接处以换行衔接）
 * @property openLine 开引号所在 1 基行号
 * @property closeLine 闭引号所在 1 基行号；未闭合时为末行行号
 * @property mark 三态标记
 * @property issue 失败定位；通过态为 null
 */
data class QuoteSpan2(
    val id: Int,
    val level: Int,
    val text: String,
    val openLine: Int,
    val closeLine: Int,
    val mark: QssMark2,
    val issue: QssIssue2?,
)

/**
 * 一条书内引注〔〕记录。
 * @property text 括号内注文
 * @property line 所在 1 基行号
 * @property at 开括号行内 0 基下标
 * @property mark 三态标记
 * @property issue 失败定位；配平态为 null
 */
data class NoteSpan2(
    val text: String,
    val line: Int,
    val at: Int,
    val mark: QssMark2,
    val issue: QssIssue2?,
)

/**
 * 一整段多行文本的引文 / 引注画像。
 * @property quotes 引文归属记录（按开引号顺序）
 * @property notes 书内引注记录（按出现顺序）
 * @property issues 全部失败留痕（按行序）
 */
data class QssDoc2(
    val quotes: List<QuoteSpan2>,
    val notes: List<NoteSpan2>,
    val issues: List<QssIssue2>,
)
