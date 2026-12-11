package io.legado.app.core.render

/**
 * 文本入页边界预检 · 封闭状态模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔职责〕在渲染内核接线路由前守四类边界出口的预检分类：① 空文本（零长度 / 纯空白）落
 * 空态，不造默认段落、不抛空指针；② 单令牌超列宽的溢出信号先行标出，断在哪、避头尾
 * 如何拉回归断行内核；③ 极端字号先过字号闸：非有限 / 非正拒绝，越出规格区间如实夹取并
 * 带回原值与生效值；④ 块级跨页只登记委托去向，不在本件重算分页。
 *
 * 〔与既有件边界·不并存两套实现〕
 * - 断行 / 断点选取 / 避头尾 / CJK 拉丁混排切行：归 `core/compute/LineBreakPolicy`（横排）
 *   与 `core/compute/VerticalPunctuationPolicy`（竖排）；本件只标溢出信号，不排行、不选断点。
 * - 空段段落归类：归 `core/compute/LayoutPipelineDirector` 的 BlankParagraph 条件；本件只在
 *   文本入口分零长 / 纯空白两态，不做段落Kind判定。
 * - 块级跨页：块高超整页归 [PageResidualMeasurer]，表格行超整页归 [TablePageSplitter]。
 * - 行高换算与字号夹取反推行高：归 [LineHeightResolver]；本件只守入页字号闸，不反推行高。
 *
 * 〔规格锚点〕字号区间对齐 `core/src/main/java/io/legado/app/core/render/LineHeightState.kt`
 * 的 FONT_SIZE_MIN=10 / FONT_SIZE_MAX=24（注音小字 10sp 为规格内最小档，正文 18sp）；
 * 竖排列宽见 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「列宽 = 屏幕宽 × 0.82」，本件
 * 只认接线层回填的列宽格数，不做屏幕宽换算。
 *
 * 〔单位口径〕宽度为格（一字身 = 1 格），字号沿用请求方口径（阅读页 sp）；本件不做 px / dp
 * / sp 换算。决策数据不可变，非法输入走封闭 sealed 分支，禁 `null` 兜底、禁裸抛、禁空白态。
 */
object TextBoundaryThresholds {

    /** 字号下限：对齐 [LineHeightThresholds.FONT_SIZE_MIN]（注音小字 10sp）。 */
    const val FONT_SIZE_MIN: Float = LineHeightThresholds.FONT_SIZE_MIN

    /** 字号上限：对齐 [LineHeightThresholds.FONT_SIZE_MAX]（正文规格上沿 24sp）。 */
    const val FONT_SIZE_MAX: Float = LineHeightThresholds.FONT_SIZE_MAX

    /** 列宽下限（格）：须 ≥ 1，无列宽可排属几何非法。 */
    const val COLUMN_WIDTH_MIN_CELLS: Float = 1f

    /** 浮点比较容差：宽度累计误差约 1e-6，避免「恰好装满」被误判溢出。 */
    const val WIDTH_EPSILON: Float = 1e-6f
}

/** 令牌断行机会：只作溢出策略提示；断点选取归断行内核。 */
enum class BreakKind {
    /** CJK 字符：可按字边界断行；单字超列宽时提示按字硬断出口。 */
    CJK_CHAR,

    /** 拉丁词：词内不断行；词超列宽提示裁切标记出口。 */
    LATIN_WORD,

    /** 不可断单元（数字串 / 专名 / 内嵌图占位）：整体不可拆；超列宽提示裁切标记出口。 */
    UNBREAKABLE,
}

/**
 * 行内令牌（不可纯数据；宽度由上游度量端口回填）。
 *
 * @property text 令牌原文；本件不做分词，分词归上游切段。
 * @property widthCells 令牌宽（格）；须为非负有限值。
 * @property breakKind 断行机会登记，仅用于溢出策略提示。
 */
data class BoundaryToken(
    val text: String,
    val widthCells: Float,
    val breakKind: BreakKind,
)

/** 字号越界方向夹取轴。 */
enum class FontAxis {
    /** 低于下限：夹到 [TextBoundaryThresholds.FONT_SIZE_MIN]。 */
    TOO_SMALL,

    /** 高于上限：夹到 [TextBoundaryThresholds.FONT_SIZE_MAX]。 */
    TOO_LARGE,
}

/** 字号闸封闭结论：接受 / 夹取 / 拒绝 三态互斥。 */
sealed class FontGuard {

    /** 接受：字号在规格区间内，[sizeSp] 为生效字号。 */
    data class Accepted(val sizeSp: Float) : FontGuard()

    /** 夹取：越出区间，[originalSp] 为原值、[effectiveSp] 为生效值，[axis] 为越界方向。 */
    data class Clamped(
        val originalSp: Float,
        val effectiveSp: Float,
        val axis: FontAxis,
    ) : FontGuard()

    /** 拒绝：字号非有限或非正，属几何非法而非可回退项。 */
    data class RejectedFont(val reason: String, val reasonCode: BoundaryRejectReason) : FontGuard()
}

/** 空文本原因码。 */
enum class EmptyReason {
    /** 零长度：text == ""。 */
    ZERO_LENGTH,

    /** 纯空白：trim 后为空（空格 / 制表 / 换行）。 */
    BLANK,
}

/** 溢出策略提示：超列宽不可断令牌的固定出口方向；实际裁切 / 硬断执行归断行内核。 */
enum class OverflowPolicy {
    /** 按字硬断：CJK 字符超列宽时沿字边界切断，残字落下行。 */
    HARD_BREAK_CHAR,

    /** 裁切标记：词 / 不可断单元超列宽，本位列宽内裁切并留省略标记位，不拆词。 */
    CLIP_MARK,
}

/** 拒绝原因码：几何 / 规模 / 字号非法；不补默认宽度、不静默裁令牌。 */
enum class BoundaryRejectReason {
    /** 列宽非正或非有限值：无版心宽可排。 */
    COLUMN_WIDTH_INVALID,

    /** 令牌宽为负或非有限值：度量口径非法。 */
    TOKEN_WIDTH_INVALID,

    /** 正文非空但令牌集为空：切段与文本不一致，须上层回传完整令牌序列。 */
    TOKEN_LIST_EMPTY,

    /** 字号非有限值（NaN / ±Infinity）。 */
    FONT_NON_FINITE,

    /** 字号非正（≤ 0）：字号口径非法。 */
    FONT_NOT_POSITIVE,
}

/** 边界预检封闭状态集：空态 / 可移交断行 / 溢出信号 / 拒绝 四态互斥，禁 `null`。 */
sealed class BoundaryState {

    /**
     * 空文本：无字符可排；上层落占位空态，不造默认段落、不抛空指针。
     *
     * @property reason 空态原因码。
     * @property textLength 原始文本长度（原样带回，便于上层区分零长与空白）。
     */
    data class Empty(val reason: EmptyReason, val textLength: Int) : BoundaryState()

    /**
     * 可移交断行：各单令牌均不超列宽，本件不排行；令牌序列按输入序交断行内核
     * （横排 [LineBreakPolicy] / 竖排 VerticalPunctuationPolicy）选断点成行。
     *
     * @property tokens 移交令牌序列，顺序即输入序。
     * @property columnWidthCells 列宽实测值（格）。
     */
    data class ClearToBreak(
        val tokens: List<BoundaryToken>,
        val columnWidthCells: Float,
    ) : BoundaryState()

    /**
     * 溢出信号：存在单令牌超列宽；[policy] 为固定出口方向提示，实际裁切 / 硬断执行归
     * 断行内核。
     */
    data class OverflowUnbreakable(
        val token: BoundaryToken,
        val tokenIndex: Int,
        val columnWidthCells: Float,
        val policy: OverflowPolicy,
    ) : BoundaryState()

    /**
     * 拒绝：输入非法或内部不变量被打破，携带原因码与实测取值。
     */
    data class Rejected(val reason: String, val reasonCode: BoundaryRejectReason) :
        BoundaryState()
}

/** 状态机事件序列：按预检顺序记录观测与落定节点。 */
sealed class BoundaryEvent {

    /** 收到一次边界预检请求。 */
    data class RequestReceived(
        val text: String,
        val tokens: List<BoundaryToken>,
        val columnWidthCells: Float,
        val fontSizeSp: Float,
    ) : BoundaryEvent()

    /** 字号闸落定，携带字号结论。 */
    data class FontGuarded(val font: FontGuard) : BoundaryEvent()

    /** 空文本闸检视；[empty] 为 true 时随后落空态分支。 */
    data class EmptinessChecked(val empty: Boolean, val reason: EmptyReason?) : BoundaryEvent()

    /** 输入维度已检视；[valid] 为 false 时随后落拒绝分支。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : BoundaryEvent()

    /** 检出超列宽令牌，携带溢出信号与策略提示。 */
    data class OverflowFlagged(val token: BoundaryToken, val policy: OverflowPolicy) :
        BoundaryEvent()

    /** 预检结论落定，携带最终状态与字号结论。 */
    data class DecisionRecorded(val state: BoundaryState, val font: FontGuard) : BoundaryEvent()
}
