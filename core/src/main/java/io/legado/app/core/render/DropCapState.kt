package io.legado.app.core.render

/**
 * 首字下沉与首行缩进状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「一段开篇文字能否做首字下沉、首字占几行、后续文本绕排缩进几格、
 * 不可行时如何回退为普通首行缩进」的决策模型与状态 / 事件序列；不切句、不分页、不算行高
 * 折算、不绘像素。行内折行归 `core/compute/LineBreakPolicy.kt`，段落缩进层级归
 * `core/compute/IndentHierarchy.kt`，本件只在下沉这一专题上出决策数据，实际字形放大与
 * 绕排坐标由后置接线层另单消费。
 *
 * 〔单位口径〕格（一字身宽 = 1 格），与 `IndentHierarchy` 同口径，不做 px / dp / sp 换算；
 * 决策结果与段首文本逐字对齐，不静默丢字符。无法合法落位走封闭 sealed 分支，禁 `null`
 * 兜底、禁默认值静默降级、禁空白态。
 *
 * 〔阈值集中〕占行数区间、默认首行缩进宽度、全 / 半角格宽全部收在 [DropCapThresholds]，
 * 分支内不散落魔法数；取值依据见各常量 KDoc。
 */
object DropCapThresholds {

    /** 下沉占行数下限：中文通例首字下沉至少占两行，单字与正文同高不成「下沉」体量。 */
    const val DROP_CAP_MIN_LINES: Int = 2

    /** 下沉占行数上限：三行已具开篇标题感；四行以上会压垮版心、挤掉后续正文，规格切片无条目，此为兜底上限。 */
    const val DROP_CAP_MAX_LINES: Int = 3

    /** 默认首行缩进字数：两字，中文排版通例段首空两格；与既有 `IndentHierarchy.DEFAULT_FIRST_LINE_INDENT_CHARS` 同口径。 */
    const val DEFAULT_FIRST_LINE_INDENT_CHARS: Int = 2

    /** 全角字符占格：CJK 汉字 / 全角标点整格。 */
    const val FULL_WIDTH_CELLS: Float = 1f

    /** 半角字符占格：拉丁字母 / 半角数字 / 半角符号半格。 */
    const val HALF_WIDTH_CELLS: Float = 0.5f
}

/**
 * 段落输入模型：段首文本、是否段首、行高。
 *
 * @property text 段首起的段落原文（下标对齐基准）。
 * @property isParagraphStart 是否为段落开篇；下沉只在段首段尝试，续接段不处理下沉。
 * @property lineHeightCells 行高（格）；供接线层叠放放大后的首字用，本状态机不做行高折算。
 */
data class DropCapParagraph(
    val text: String,
    val isParagraphStart: Boolean,
    val lineHeightCells: Float,
)

/** 首字字符分类：供下沉接受 / 回退分支判定，与断行禁则表互不绑定。 */
enum class HeadCharKind {
    /** 可下沉字符：汉字、拉丁字母、数字等实义字符。 */
    LETTER,

    /** 开 / 闭引号：引号领起的对话句，首字下沉会把引号孤立在首行，回退缩进。 */
    OPEN_QUOTE,

    /** 留位枚举：闭引号与开引号同属引号族，统一由引号回退分支处理。 */
    CLOSE_QUOTE,

    /** 句读 / 括号 / 间隔号等标点：标点不具首字体量，回退缩进。 */
    PUNCTUATION,

    /** 段首空白：跳过并记录跳过量，再取其后首字。 */
    WHITESPACE,

    /** 跳空后无字符：空段，走拒绝分支。 */
    EMPTY,
}

/** 下沉不可行回退原因码：可回退缩进，但不做首字下沉。 */
enum class FallbackReason {
    /** 首字为引号（「 ” 『 》 等）：引号领起句不做下沉。 */
    HEAD_IS_QUOTE,

    /** 首字为标点（，。、；：？！…— 等）：标点无实义体量，不做下沉。 */
    HEAD_IS_PUNCTUATION,
}

/** 拒绝原因码：段落无法参与下沉规划，不补默认下沉、不补默认缩进。 */
enum class DropCapRejectReason {
    /** 空段 / 纯空白：无可排字符，下沉与缩进均无对象。 */
    EMPTY_PARAGRAPH,

    /** 下沉占行数越界：不在 [DropCapThresholds.DROP_CAP_MIN_LINES] .. [DropCapThresholds.DROP_CAP_MAX_LINES] 区间。 */
    LINES_INVALID,

    /** 缩进宽度非法：首行缩进字数为负，口径倒挂，属规格非法而非可回退项。 */
    INDENT_WIDTH_INVALID,
}

/**
 * 首字下沉规划的封闭状态集：四态互斥，覆盖「纯缩进 / 下沉成立 / 回退缩进 / 拒绝」全部出口。
 */
sealed class DropCapState {

    /**
     * 无下沉：只做普通首行缩进（默认两字符宽），不放大首字、不绕排。
     *
     * @property firstLineIndentCells 首行缩进格数。
     * @property note 落定说明（如非段首不处理下沉），供接线层与排障读。
     */
    data class PlainIndent(
        val firstLineIndentCells: Int,
        val note: String,
    ) : DropCapState()

    /**
     * 下沉成立：首字放大占 [dropLines] 行，后续文本前 [wrapIndentCells] 格绕排。
     *
     * @property dropChar 下沉首字（已跳过段首空白后的第一个实义字符）。
     * @property dropLines 下沉占行数，落在 [DropCapThresholds.DROP_CAP_MIN_LINES] .. [DropCapThresholds.DROP_CAP_MAX_LINES]。
     * @property wrapIndentCells 后续文本绕排左缩进格数，等于首字自身宽度。
     * @property skippedWhitespace 段首跳过的空白字符数。
     * @property remainderText 去掉跳空空白与首字后的后续文本，供绕排段消费。
     */
    data class DroppedCap(
        val dropChar: Char,
        val dropLines: Int,
        val wrapIndentCells: Float,
        val skippedWhitespace: Int,
        val remainderText: String,
    ) : DropCapState()

    /**
     * 下沉不可行：回退为普通首行缩进，携带不可行原因。
     *
     * @property reason 不可行原因（非空，回源到首字分类与具体字符）。
     * @property reasonCode 回退原因码。
     * @property skippedWhitespace 段首跳过的空白字符数。
     * @property firstLineIndentCells 回退后的首行缩进格数。
     */
    data class FallbackIndent(
        val reason: String,
        val reasonCode: FallbackReason,
        val skippedWhitespace: Int,
        val firstLineIndentCells: Int,
    ) : DropCapState()

    /**
     * 拒绝：段落无法参与下沉规划，携带拒绝原因；不补默认下沉、不补默认缩进。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     * @property skippedWhitespace 段首跳过的空白字符数；未走到跳空步为 0。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: DropCapRejectReason,
        val skippedWhitespace: Int,
    ) : DropCapState()
}

/**
 * 状态机事件序列：按规划顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。
 */
sealed class DropCapEvent {

    /** 收到一段规划输入。 */
    data class ParagraphReceived(val paragraph: DropCapParagraph) : DropCapEvent()

    /** 段首跳过空白，记录跳过量。 */
    data class WhitespaceSkipped(val count: Int) : DropCapEvent()

    /** 首字已检视并分类；跳空后无字符时 [char] 为 null、[kind] 为 [HeadCharKind.EMPTY]。 */
    data class HeadCharInspected(val char: Char?, val kind: HeadCharKind) : DropCapEvent()

    /** 规划结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: DropCapState) : DropCapEvent()
}
