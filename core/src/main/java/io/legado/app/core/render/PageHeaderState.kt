package io.legado.app.core.render

/**
 * 页眉页脚排版截断状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「页眉左段（书名）·中段（章节名）·右段（页码）在可用格宽内，
 * 如何优先保全页码段完整、剩余格宽按字数比例贪心分配、超宽段加省略号并回报截断位置、
 * 最小段宽不足的整段如何省略、非法输入如何拒绝」的决策模型与状态 / 事件序列；
 * 不读字形度量、不读皮肤字号、不做折行分页、不绘像素。行内图片占位归
 * [InlineImagePlacer]，首字下沉归 [DropCapPlanner]，本件只管页眉页脚这一行三段文字。
 *
 * 〔单位口径〕格（一字身宽 = 1 格），与 [DropCapThresholds] 同口径，不做 px / dp / sp 换算；
 * 决策数据不可变，截断位置如实回报，不静默丢字符。无法合法落位走封闭 sealed 分支，
 * 禁 `null` 兜底、禁默认值静默降级、禁空白态。
 *
 * 〔阈值集中〕最小段宽、字段上限、省略号字符与占格全部收在 [PageHeaderThresholds]，
 * 分支内不散落魔法数；取值依据见各常量 KDoc。
 */
object PageHeaderThresholds {

    /**
     * 单段可排最小格宽：一段保留可见须达到此格宽，不足则整段省略（不挤压成单字残影）。
     * 兜底理由：规格切片 `docs/落文-规格切片/切片-09-阅读页竖排.md:7` 只给正文列宽 / 字号 /
     * 行距，未给页眉页脚段宽；参照段首缩进两字通例（[DropCapThresholds.DEFAULT_FIRST_LINE_INDENT_CHARS]
     * = 2）取两字身格为下沿。
     */
    const val MIN_SEGMENT_CELLS: Float = 2.0f

    /**
     * 单字段字符数上限：任一段（书名 / 章节名 / 页码）超出即拒绝，不在内核里静默裁字。
     * 兜底理由：规格未给页眉字段长度档；页眉标签通例不超过二十字，取 24 防脏字段灌入。
     * 长正文摘录上限另见 `AnnotationExport.MAX_EXCERPT_CHARS`（120），不套用到页眉短标签。
     */
    const val MAX_FIELD_CHARS: Int = 24

    /**
     * 省略号字符：超宽段截断后段尾追加；与既有 `AnnotationExport` 超限留痕所用「…」同字符。
     * 兜底理由：规格切片未指定省略号字形，按中文排版通例取单字符省略号 U+2026。
     */
    const val ELLIPSIS_CHAR: Char = '…'

    /** 省略号占格：全角字符整格，与 [DropCapThresholds.FULL_WIDTH_CELLS] 同口径。 */
    const val ELLIPSIS_CELLS: Float = 1.0f

    /** 全角字符占格：CJK 汉字 / 全角标点整格。 */
    const val FULL_WIDTH_CELLS: Float = 1f

    /** 半角字符占格：拉丁字母 / 半角数字 / 半角符号半格。 */
    const val HALF_WIDTH_CELLS: Float = 0.5f
}

/** 三段角色：页眉左段书名、中段章节名、右段页码（保护段，永不截断）。 */
enum class SegmentRole {
    /** 左段：书名。 */
    LEFT,

    /** 中段：章节名。 */
    MIDDLE,

    /** 右段：页码，保护段，完整保留、不加省略号、不被整段省略。 */
    RIGHT,
}

/**
 * 页眉页脚一行输入模型：三段原文 + 可用格宽。
 *
 * @property leftText 左段书名；允许空串（单段为空时其余两段照常规划）。
 * @property middleText 中段章节名；允许空串。
 * @property pageNumber 右段页码；须为非空纯数字串，非法走拒绝分支。
 * @property availableCells 本行可用格宽；必须 > 0，否则拒绝。
 */
data class PageHeaderContent(
    val leftText: String,
    val middleText: String,
    val pageNumber: String,
    val availableCells: Float,
)

/** 拒绝原因码：输入几何 / 字段 / 页码非法，不补默认段、不静默降级。 */
enum class PageHeaderRejectReason {
    /** 可用宽度非正（≤ 0）：无格位可排，属几何非法而非可回退项。 */
    WIDTH_NOT_POSITIVE,

    /** 单字段超上限：任一段字符数 > [PageHeaderThresholds.MAX_FIELD_CHARS]，须上层回传合规字段。 */
    FIELD_TOO_LONG,

    /** 页码非法：空串、含非数字字符；页码为保护段，非法不参与排版。 */
    PAGE_NUMBER_INVALID,

    /** 保护段放不下：可用格宽容不下完整页码段；页码禁截断，不可回退为省略。 */
    PAGE_NUMBER_OVERFLOW,
}

/**
 * 单段排版结果（不可变）：上屏文本、分配格宽、保留字数与截断位置。
 *
 * @property role 段角色。
 * @property onScreenText 上屏文本；截断段段尾含省略号字符，未截断为原文。
 * @property allocatedCells 本段实际分配到的格宽。
 * @property retainedChars 保留字符数（不含省略号）；等于原文长度即未截断。
 * @property truncatedAt 截断位置：原文中首个被截字符下标；未截断为 `null`。
 * @property ellipsisAppended 段尾是否追加了省略号字符。
 */
data class PageHeaderSegmentLayout(
    val role: SegmentRole,
    val onScreenText: String,
    val allocatedCells: Float,
    val retainedChars: Int,
    val truncatedAt: Int?,
    val ellipsisAppended: Boolean,
)

/**
 * 规划封闭状态集：三态互斥，覆盖「三段可排 / 部分段省略 / 拒绝」全部出口。
 */
sealed class PageHeaderState {

    /**
     * 已排版：三段（含空段）均有落位；页码段完整保留，左 / 中段可能带省略号截断。
     *
     * @property segments 三段排版结果，顺序固定 LEFT, MIDDLE, RIGHT。
     * @property totalCells 三段分配格宽合计，不超过可用格宽。
     */
    data class Placed(
        val segments: List<PageHeaderSegmentLayout>,
        val totalCells: Float,
    ) : PageHeaderState()

    /**
     * 已省略：至少一个非空段因不足最小段宽被整段省略；页码段始终保留。
     *
     * @property kept 保留段排版结果（含页码段）。
     * @property elidedRoles 被整段省略的段角色，顺序固定 LEFT, MIDDLE, RIGHT 中命中者。
     * @property ellipsisChar 本件使用的省略号字符；被省略段不在上屏文本中占位。
     * @property reason 省略原因（回源到段角色与实测格宽）。
     */
    data class Elided(
        val kept: List<PageHeaderSegmentLayout>,
        val elidedRoles: List<SegmentRole>,
        val ellipsisChar: Char,
        val reason: String,
    ) : PageHeaderState()

    /**
     * 拒绝：输入非法，携带原因码与实测取值；不补默认段、不补默认页码。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: PageHeaderRejectReason,
    ) : PageHeaderState()
}

/** 状态机事件序列：按规划顺序记录观测与落定节点，供接线层追溯判定路径。 */
sealed class PageHeaderEvent {

    /** 收到一行页眉页脚规划输入。 */
    data class ContentReceived(val content: PageHeaderContent) : PageHeaderEvent()

    /** 页码已检视并校验；[valid] 为 false 时随后落拒绝分支。 */
    data class PageNumberChecked(val valid: Boolean, val raw: String) : PageHeaderEvent()

    /** 一段完成格宽分配与截断核算。 */
    data class SegmentAllocated(val layout: PageHeaderSegmentLayout) : PageHeaderEvent()

    /** 一段因不足最小段宽被整段省略，记录角色与原因。 */
    data class SegmentElided(val role: SegmentRole, val reason: String) : PageHeaderEvent()

    /** 规划结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: PageHeaderState) : PageHeaderEvent()
}
