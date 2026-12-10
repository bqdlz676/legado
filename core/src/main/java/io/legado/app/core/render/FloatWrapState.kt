package io.legado.app.core.render

/**
 * 图文绕排避让状态机阈值集中处；规划器与单测只引用本对象，不在分支内散落魔法数。
 *
 * 〔回源〕`docs/落文-规格切片/` 全篇与 `docs/落文-设计规格.md` 未给浮动插图的跨行上限、
 * 图文最小留白条目（切片-09 阅读页竖排只给列宽 = 屏宽 × 0.82 与行距口径，不涉绕排避让）；
 * 两项阈值均为兜底，取值理由见各常量 KDoc；B 段接线若规格补几何口径，只改本对象一处。
 */
object FloatWrapThresholds {

    /**
     * 占位跨行上限：一张浮动插图在版心上最多横跨的行数；超出即落 [FloatWrapRejectReason.SPAN_EXCEEDS_MAX] 拒绝。
     *
     * 兜底理由：规格切片无图文绕排条目；参照同域先例 [DropCapThresholds.DROP_CAP_MAX_LINES]
     * 三行上沿——四行以上图块会压垮版心、挤掉后续正文，故取三行为上限。
     */
    const val MAX_SPAN_LINES: Int = 3

    /**
     * 图文之间最小留白（抽象布局单位，格 / px 由接线层口径统一）：绕排后某行剩余可用文字宽
     * 小于本值即判挤压并显式标记，不静默归零宽。
     *
     * 兜底理由：规格未给图文间隙档；取半字身为安全间隙下沿，半格以下正文与图块相贴、可读性失守。
     */
    const val MIN_SIDE_GAP: Float = 0.5f
}

/** 浮动插图贴边侧：决定正文从哪一侧绕排。 */
enum class FloatAnchorSide {
    /** 图片贴版心左边：正文在右侧绕排，左侧被图块占位。 */
    LEFT,

    /** 图片贴版心右边：正文在左侧绕排，右侧被图块占位。 */
    RIGHT,
}

/** 拒绝原因码：图块无法参与绕排规划，不补默认缩进、不做比例压缩。 */
enum class FloatWrapRejectReason {
    /** 图片宽超行宽：整块放不下一行，携带超出量；压缩归 sizing 件，本件不做比例缩放。 */
    IMAGE_WIDTH_EXCEEDS_LINE_WIDTH,

    /** 图片高为 0（或负高）：无占位体量，绕排无从落位。 */
    IMAGE_HEIGHT_ZERO,

    /** 起始行号为负：行号口径倒挂，属规格非法。 */
    LINE_NUMBER_NEGATIVE,

    /** 占位行区间超页界：末行号 ≥ 本页总行数，图块溢出本页版心。 */
    RANGE_EXCEEDS_PAGE_BOUND,

    /** 占位跨行超上限：跨度行 > [FloatWrapThresholds.MAX_SPAN_LINES]。 */
    SPAN_EXCEEDS_MAX,

    /** 左右各留白之和超行宽：两侧留白相加已占满整行，图块无落位空间。 */
    SIDE_GAP_SUM_EXCEEDS_LINE_WIDTH,
}

/**
 * 图片占位框输入模型：左上坐标、宽高、起始行与跨行跨度、贴边侧、左右留白。
 *
 * @property x 占位框左上横坐标（抽象布局单位；本件只做几何排布，不绘像素）。
 * @property y 占位框左上纵坐标（抽象布局单位）。
 * @property width 占位框宽；与行宽比较走纯几何判定，不做等比压缩。
 * @property height 占位框高；零或负高走拒绝分支。
 * @property startLine 占位起始行号（从 0 起）。
 * @property spanLines 占位行跨度（占用几行）。
 * @property anchor 贴边侧；LEFT 时正文右绕，RIGHT 时正文左绕。
 * @property gapLeft 图片左侧留白（贴 RIGHT 时为图与正文之间的间隙）。
 * @property gapRight 图片右侧留白（贴 LEFT 时为图与正文之间的间隙）。
 */
data class FloatImageBox(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val startLine: Int,
    val spanLines: Int,
    val anchor: FloatAnchorSide,
    val gapLeft: Float,
    val gapRight: Float,
)

/**
 * 行盒输入模型：行号与本行可用行宽；行宽口径由接线层按版心统一注入。
 *
 * @property lineNo 行号（从 0 起）。
 * @property lineWidth 本行整行可用宽（抽象布局单位）。
 */
data class FloatLineBox(
    val lineNo: Int,
    val lineWidth: Float,
)

/**
 * 可供正文文字使用的单行区间：行号、整行宽、左右缩进；可用宽由三者派生。
 *
 * @property lineNo 行号。
 * @property lineWidth 本行整行宽。
 * @property leftIndent 正文左侧缩进（贴 LEFT 时等于图宽 + 右侧间隙）。
 * @property rightIndent 正文右侧缩进（贴 RIGHT 时等于图宽 + 左侧间隙）。
 */
data class FloatTextBand(
    val lineNo: Int,
    val lineWidth: Float,
    val leftIndent: Float,
    val rightIndent: Float,
) {
    /** 本行可用文字宽 = 整行宽 − 左缩进 − 右缩进；本件不静默归零，挤压由规划器显式标记。 */
    val usableWidth: Float get() = lineWidth - leftIndent - rightIndent
}

/**
 * 图文绕排规划的封闭状态集：已排布 / 拒绝两态互斥，覆盖全部出口。
 */
sealed class FloatWrapState {

    /**
     * 已排布：携带每行可用区间（含图下恢复整行宽的行）与挤压标记。
     *
     * @property bands 按行号升序排列的每行文字区间；图块跨度之外的行左右缩进为 0。
     * @property squeezed 是否存在某行可用宽小于 [FloatWrapThresholds.MIN_SIDE_GAP]。
     * @property squeezedLines 发生挤压的行号列表（无挤压时为空），供接线层回溯。
     */
    data class Placed(
        val bands: List<FloatTextBand>,
        val squeezed: Boolean,
        val squeezedLines: List<Int>,
    ) : FloatWrapState()

    /**
     * 拒绝：图块无法参与绕排规划，携带拒绝原因；不补默认缩进、不补默认占位。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     * @property excessWidth 图片宽超行宽时的超出量（仅 [FloatWrapRejectReason.IMAGE_WIDTH_EXCEEDS_LINE_WIDTH] 携带）；其余分支为 0。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: FloatWrapRejectReason,
        val excessWidth: Float,
    ) : FloatWrapState()
}

/**
 * 状态机事件序列：按规划顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。
 */
sealed class FloatWrapEvent {

    /** 收到图片占位框输入。 */
    data class ImageBoxReceived(val box: FloatImageBox) : FloatWrapEvent()

    /** 收到行盒列表输入。 */
    data class LineBoxesReceived(val lines: List<FloatLineBox>) : FloatWrapEvent()

    /** 一行文字区间已算出。 */
    data class BandComputed(val band: FloatTextBand) : FloatWrapEvent()

    /** 某行可用宽小于最小留白阈值，挤压被显式标记。 */
    data class SqueezeFlagged(val lineNo: Int, val usableWidth: Float) : FloatWrapEvent()

    /** 规划结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: FloatWrapState) : FloatWrapEvent()
}
