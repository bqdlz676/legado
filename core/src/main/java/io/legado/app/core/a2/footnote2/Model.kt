package io.legado.app.core.a2.footnote2

/**
 * 脚注三态标记（包内自声明，不跨包引用）：
 * - PLAIN：标记规范、配对成立。
 * - ASSUMED：全角星 / 全角括号等推定写法归一后接受。
 * - CLAMPED：编号超出常规位阶，钳制入账留痕。
 * - INVALID：未闭合标记、失配孤注或条目无法解析。
 *
 * 为什么三态分开而不是一个 boolean：推定串与钳制串可信度不同，混桶后上层
 * 无法区分「原件规范」与「归一后可用」，需回源复核的会被悄悄放过。
 */
enum class NoteMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 标记类别：方括号编号 / 圈码 / 星号。 */
enum class NoteKind2 { BRACKET, CIRCLED, STAR }

/** 失配类别。 */
enum class NoteIssueKind2 {
    UNBALANCED,  // 标记未闭合（如 [1 缺 ]）
    ORPHAN_REF,  // 正文有标记，注区无对应条目
    ORPHAN_ENTRY, // 注区有条目，正文无对应标记
    NO_MATCH,    // 配对失败的一般留痕
    EMPTY,       // 入参整体为空
}

/**
 * 校验失败定位项。
 * @property kind 失败类别
 * @property line 1 基行号；-1 表示整段
 * @property at 行内 0 基下标；-1 表示无法定位
 * @property detail 人读说明，仅留痕不参与计算
 */
data class NoteIssue2(
    val kind: NoteIssueKind2,
    val line: Int,
    val at: Int,
    val detail: String,
)

/**
 * 正文内一处脚注标记。
 * @property id 编号；BRACKET / CIRCLED 为解析编号，STAR 为序内序号
 * @property kind 标记类别
 * @property raw 标记原文片段
 * @property line 所在 1 基行号
 * @property at 行内 0 基下标
 * @property mark 三态标记
 */
data class FootRef2(
    val id: Int,
    val kind: NoteKind2,
    val raw: String,
    val line: Int,
    val at: Int,
    val mark: NoteMark2,
)

/**
 * 注区一条脚注条目。
 * @property id 编号；STAR 为序内序号
 * @property kind 标记类别
 * @property text 注文（标记之后的剩余文本，首尾空白已剥）
 * @property line 所在 1 基行号
 * @property mark 三态标记
 */
data class NoteEntry2(
    val id: Int,
    val kind: NoteKind2,
    val text: String,
    val line: Int,
    val mark: NoteMark2,
)

/** 一对正文标记 ↔ 注文条目。 */
data class FootPair2(
    val refLine: Int,
    val entryLine: Int,
    val id: Int,
    val kind: NoteKind2,
)

/** 失配留痕项。 */
data class Mismatch2(
    val kind: NoteKind2,
    val raw: String,
    val line: Int,
    val detail: String,
)

/**
 * 一整段多行文本的脚注画像：正文标记、注区条目、配对结果与失配分账。
 * @property refs 正文标记（按出现顺序）
 * @property entries 注区条目（按行序）
 * @property pairs 成功配对
 * @property mismatches 双向失配留痕
 * @property areaStart 注区起始 0 基下标；-1 表示未检出注区
 */
data class FootDoc2(
    val refs: List<FootRef2>,
    val entries: List<NoteEntry2>,
    val pairs: List<FootPair2>,
    val mismatches: List<Mismatch2>,
    val areaStart: Int,
)
