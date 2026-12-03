package io.legado.app.core.shelf

/**
 * 书架封面「裁剪焦点偏移」状态机 · 模型层与常量表（WB259，纯 Kotlin，平台无关）。
 *
 * 为什么存在：封面裁成卡片槽比例时，除了「裁哪一块」，还要定「沿被裁方向贴哪一头 / 按哪份偏移
 * 落窗」——居中、顶（左）对齐、底（右）对齐、自定义份额四档焦点。本件只产出焦点窗口在原图坐标
 * 系的起点与长度；不解码位图、不碰圆角、不算装填分页、不排条目。几何是零平台依赖纯算术，可纯 JVM
 * 单测逐边核对。
 *
 * 〔分域对照〕
 * - 等比裁切矩形与圆角收窄归 [ShelfCoverCropper]；本件只给焦点窗口的起点 / 长度与对齐口径，
 *   不回写它的源矩形与生效圆角；
 * - 条目分页 / 分行装填归 [ShelfRowPacker]；排序键与方向归 `core/sort/ShelfSortPlanner.kt`；
 *   网格内边距归未落库的 ShelfGridInsetFitter（待裁，见报告冲突矩阵）。本件不碰装填、排序与边距。
 *
 * 〔边界口径〕sealed 结果态，禁 `null`、禁抛异常、禁静默降级、禁空白态。六类非法输入各落封闭原因码：
 * ① 封面宽 / 高非正；② 目标宽高比非正；③ 偏移份额为负；④ 偏移份额越出 [0,1] 可裁区间；
 * ⑤ 源比或目标比超 16:1 极端档；⑥ 焦点模式标识无法识别。涉案数值写进 [Rejected.detail]，
 *   原因码本身不散落魔法字符串。
 *
 * 〔纯函数承诺〕本件全部为不可变数据；计算器不读时钟、不联网、不持有可变状态，同输入两次裁决
 * 逐字段一致，输出不依赖集合哈希序。
 */
object CoverFocusLimits {

    /**
     * 极端宽高比阈值：源比或目标比 ≥ 此值、或 ≤ 1 / 此值，判极端档拒绝。
     *
     * 兜底理由（W21）：任务书语义边界口径「比例超 16:1」；规格切片未给封面极端比条文。同仓
     * `core/src/main/java/io/legado/app/core/cover/CoverPlaceholderPlanner.kt:95` 的
     * `EXTREME_ASPECT = 10.0` 属占位域瘦长格竖排判定，域不同、阈值不同，本件不引用其数值。
     * 规格补极端比条文后以规格为准并回填本锚行。
     */
    const val EXTREME_RATIO: Double = 16.0

    /** 自定义偏移份额下限（含）：0.0 = 贴被裁方向起点。 */
    const val OFFSET_MIN: Double = 0.0

    /** 自定义偏移份额上限（含）：1.0 = 贴被裁方向终点。 */
    const val OFFSET_MAX: Double = 1.0
}

/**
 * 裁剪焦点模式封闭集合：居中 / 顶（左）对齐 / 底（右）对齐 / 自定义份额。
 *
 * 为什么用枚举而不是自由文案：焦点档位要被接入层逐字对账 / 埋点 / 单测断言，文案可改，模式码必须
 * 稳定；外部传入的字符串标识先经 [fromToken] 解析，解析不出来走 [CoverFocusRejectReason.UNKNOWN_FOCUS_MODE]。
 */
enum class CoverFocusMode {

    /** 居中：被裁方向上窗口居中，等效份额 0.5。 */
    CENTER,

    /** 顶对齐：纵向裁贴顶，横向裁贴左，等效份额 0.0。 */
    TOP,

    /** 底对齐：纵向裁贴底，横向裁贴右，等效份额 1.0。 */
    BOTTOM,

    /** 自定义：按 [CoverFocusInput.focusOffset] 份额落窗。 */
    CUSTOM;

    companion object {

        /**
         * 标识解析：识别小写 / 带空白的 token；无法识别返回 `null`，由计算器落
         * [CoverFocusRejectReason.UNKNOWN_FOCUS_MODE]，不静默兜底成居中。
         */
        fun fromToken(token: String?): CoverFocusMode? = when (token?.trim()?.lowercase()) {
            "center" -> CENTER
            "top" -> TOP
            "bottom" -> BOTTOM
            "custom" -> CUSTOM
            else -> null
        }
    }
}

/**
 * 裁剪焦点拒绝原因码封闭集合：合法边界输入被挡回，记忆仍可信；明细文案进 [Rejected.detail]。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，原因码
 * 必须稳定；码本身不散落魔法字符串。
 */
enum class CoverFocusRejectReason {

    /** 封面原图宽 ≤ 0；不静默按零宽裁窗。 */
    SOURCE_WIDTH_NOT_POSITIVE,

    /** 封面原图高 ≤ 0；不静默按零高裁窗。 */
    SOURCE_HEIGHT_NOT_POSITIVE,

    /** 目标宽高比 ≤ 0；比例几何不可为非正，不兜底成 1:1。 */
    TARGET_RATIO_NOT_POSITIVE,

    /** 偏移份额 < 0；份额几何不可为负，不兜底成 0。 */
    FOCUS_OFFSET_NEGATIVE,

    /** 偏移份额 > 1.0；越出可裁区间，不静默夹到边界值。 */
    FOCUS_OFFSET_OUT_OF_RANGE,

    /** 源比或目标比超 16:1 极端档；极端比下焦点窗几何失真，交调用方换图或换槽。 */
    EXTREME_RATIO,

    /** 焦点模式标识无法识别；不静默按居中处理。 */
    UNKNOWN_FOCUS_MODE,
}

/**
 * 裁窗方向：源更宽裁左右 / 源更高裁上下 / 两比相等不裁。
 */
enum class CoverFocusAxis {

    /** 源更宽：裁左右，纵向保留全高。 */
    HORIZONTAL_CROP,

    /** 源更高：裁上下，横向保留全宽。 */
    VERTICAL_CROP,

    /** 两比相等：整图即目标比，不裁。 */
    NO_CROP,
}

/**
 * 焦点起点几何夹取方向：计算值落入 [0, 余量] 闭区间记 [NONE]；防御性夹到起点记 [TO_START]，
 * 夹到终点记 [TO_END]。份额本身越界先走拒绝态，不在此夹取。
 */
enum class CoverFocusClampDirection {

    /** 起点未被夹取。 */
    NONE,

    /** 起点被夹到被裁方向起点。 */
    TO_START,

    /** 起点被夹到被裁方向终点。 */
    TO_END,
}

/**
 * 焦点计算输入模型（不可变快照）：原图宽高、目标宽高比、焦点模式与偏移份额。
 *
 * 宽 / 高为同一整数单位（通常 px 折算后的设计像素）；单位换算由接线层负责，本件不做 dp ↔ px 折算。
 *
 * @property sourceWidth 封面原图宽（像素），≤0 走 [CoverFocusRejectReason.SOURCE_WIDTH_NOT_POSITIVE]
 * @property sourceHeight 封面原图高（像素），≤0 走 [CoverFocusRejectReason.SOURCE_HEIGHT_NOT_POSITIVE]
 * @property targetRatio 目标宽高比（宽 / 高），≤0 走 [CoverFocusRejectReason.TARGET_RATIO_NOT_POSITIVE]
 * @property mode 焦点模式；外部字符串标识先经 [CoverFocusMode.fromToken] 解析
 * @property focusOffset 偏移份额（0.0..1.0）；仅 [CoverFocusMode.CUSTOM] 消费，其余模式仍做边界校验
 */
data class CoverFocusInput(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val targetRatio: Double,
    val mode: CoverFocusMode,
    val focusOffset: Double,
)

/**
 * 裁剪焦点封闭结果族：已落焦点 / 拒绝两态互斥；每个分支携带载荷或非空原因，
 * 禁 `null` 字段、禁抛异常、禁静默降级、禁空白态。
 */
sealed interface CoverFocusState {

    /**
     * 已落焦点：输入合法，焦点窗口在原图坐标系的起点、长度与对齐口径已定。
     *
     * @property sourceWidth 封面原图宽（像素，原样回传留痕）
     * @property sourceHeight 封面原图高（像素，原样回传留痕）
     * @property targetRatio 目标宽高比（宽 / 高，原样回传留痕）
     * @property mode 本次生效的焦点模式
     * @property axis 裁窗方向（横向裁 / 纵向裁 / 不裁）
     * @property offsetFraction 生效份额：CENTER=0.5、TOP=0.0、BOTTOM=1.0、CUSTOM=入参份额
     * @property cropStart 焦点窗口沿被裁方向的起点（原图坐标系，含）
     * @property cropLength 焦点窗口沿被裁方向的长度（像素）
     * @property fullLength 被裁方向原图全长（像素）
     * @property clampDirection 起点防御性夹取方向；份额越界不在此夹取
     */
    data class Focused(
        val sourceWidth: Int,
        val sourceHeight: Int,
        val targetRatio: Double,
        val mode: CoverFocusMode,
        val axis: CoverFocusAxis,
        val offsetFraction: Double,
        val cropStart: Int,
        val cropLength: Int,
        val fullLength: Int,
        val clampDirection: CoverFocusClampDirection,
    ) : CoverFocusState

    /**
     * 拒绝：输入畸形，整段不落窗、不降级出半成品；[reason] 为封闭原因码，[detail] 为人话留痕，
     * 待补齐后可重试。
     */
    data class Rejected(
        val reason: CoverFocusRejectReason,
        val detail: String,
    ) : CoverFocusState
}

/**
 * 焦点计算事件封闭集合；计算器只认本集合，视觉 / 接入层不得就地改状态。
 *
 * 事件携带不可变输入，不持有平台类型；同请求两次裁决结果确定，不依赖任何集合遍历序。
 */
sealed interface CoverFocusEvent {

    /** 提交一次类型安全的焦点请求；计算器校验后出 [CoverFocusState] 两态之一。 */
    data class FocusRequested(val input: CoverFocusInput) : CoverFocusEvent

    /** 提交一次字符串标识的焦点请求；标识解析失败走 [CoverFocusRejectReason.UNKNOWN_FOCUS_MODE]。 */
    data class FocusTokenRequested(
        val modeToken: String,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val targetRatio: Double,
        val focusOffset: Double,
    ) : CoverFocusEvent
}
