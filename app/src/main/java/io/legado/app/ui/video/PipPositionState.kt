package io.legado.app.ui.video

/**
 * 画中画（悬浮小窗）窗口位置与吸附的纯状态集合（不接播放器实例、不碰 Activity / Window / 平台类型）。
 *
 * 〔为什么需要本文件〕接线层把拖拽手势与松手回调翻译成 [PipPositionEvent]，「矩形 × 屏幕尺寸 →
 * 钳回 / 吸附 / 原位 / 拒绝」的几何裁决全部收口在 [PipPositionMachine]；本文件只登记窗口矩形模型、
 * 吸附边枚举、状态语义、拒绝原因码、事件集合与集中阈值，视觉层与播放器层不得自行改状态。
 * 纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读系统时钟、不做 IO；几何单位为原始像素（Double），dp → px 换算
 * 由接线层在事件入参处完成。本件只管悬浮窗矩形的定位、钳回与吸附：全屏 / 横竖屏归 WB53
 * [FullscreenState]，悬浮窗入口路由归 A 线契约 [DefaultFloatingVideoEntryContractTest]，续播位置归
 * WB12 [PlaybackResumeState]，互不重叠。
 */

/**
 * 画中画位置与吸附裁决的集中阈值表；规格切片 01～27、落文-原文 03/04/05/06/07/08/09、
 * `docs/落文-规矩总纲.md` 与 `docs/规格-功能与交互底层-统一.md` 均无画中画 / 悬浮窗几何条文，
 * 下列数值为兜底档位（理由见各项 KDoc），B 段可用真机样本复核后回改本表。
 */
object PipPositionPolicy {

    /**
     * 吸附判定距离（像素）：窗口任一边与屏幕对应边的间隙 ≤ 本阈值即触发吸附；等于阈值按
     * 「吸附」处理（`<=` 口径，边界判定写死在机器裁决里，不随调用方改动）。
     *
     * 兜底取值理由：规格无悬浮窗吸附条文；常用悬浮窗吸附手感在 20–32px 之间，取 24px 一档，
     * 既不会把手腕微调误判成吸附，也不会让明显贴边的窗口回弹游离。
     */
    const val SNAP_THRESHOLD_PX: Double = 24.0

    /**
     * 钳回屏内后窗口与屏幕四边保留的最小可见边距（像素）：窗口任何时候都不得把整面贴出屏幕，
     * 至少留出本边距的可见面积；钳回是平移窗口、不缩放、不静默丢弃窗口。
     *
     * 兜底取值理由：规格无悬浮窗安全边距条文；8px 为可辨识的最小贴边余量，避免窗口被手势推到
     * 完全不可见 / 不可拖回的位置。
     */
    const val MIN_VISIBLE_MARGIN_PX: Double = 8.0

    /**
     * 可接受的最小窗口宽度（像素）：宽小于本值按超小窗口拒绝，不进入钳回 / 吸附流程。
     *
     * 兜底取值理由：规格无悬浮窗最小尺寸条文；64px 宽是保留播放画面与可点按区域的下界，
     * 低于此尺寸视为非法几何输入。
     */
    const val MIN_WINDOW_WIDTH_PX: Double = 64.0

    /**
     * 可接受的最小窗口高度（像素）：高小于本值按超小窗口拒绝。
     *
     * 兜底取值理由：与 [MIN_WINDOW_WIDTH_PX] 同档，48px 高为保留一行可辨识画面的下界。
     */
    const val MIN_WINDOW_HEIGHT_PX: Double = 48.0

    /**
     * 兜底说明登记位：规格无画中画位置 / 吸附条文，上述阈值为派单规则下的兜底口径，非产品规格
     * 原值；调参只改本对象一处。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无画中画位置吸附条文，阈值为常用悬浮窗手感档，B 段按真机样本复核"
}

/** 窗口矩形模型：左上角 + 宽高，几何量一律 Double，便于显式拦截 NaN / Inf。 */
data class PipRect(
    /** 左边缘距屏幕左边的距离（像素）。 */
    val left: Double,
    /** 上边缘距屏幕上边的距离（像素）。 */
    val top: Double,
    /** 窗口宽度（像素）。 */
    val width: Double,
    /** 窗口高度（像素）。 */
    val height: Double,
) {
    /** 右边缘横坐标（`left + width`）。 */
    val right: Double get() = left + width

    /** 下边缘纵坐标（`top + height`）。 */
    val bottom: Double get() = top + height

    /** 四个量是否全部有限（非 NaN、非 ±Inf）；任一不满足即为非法矩形。 */
    val isFinite: Boolean
        get() = left.isFinite() && top.isFinite() && width.isFinite() && height.isFinite()

    /** 宽高是否均为正数；非正宽高在裁决入口先于尺寸下限被拒绝。 */
    val hasPositiveSize: Boolean
        get() = width > 0.0 && height > 0.0
}

/** 吸附边枚举：左 / 右 / 上 / 下；[NONE] 表示未吸附，仅用于无吸附结果的标记位。 */
enum class SnapEdge {
    /** 吸附到屏幕左边。 */
    LEFT,

    /** 吸附到屏幕右边。 */
    RIGHT,

    /** 吸附到屏幕上边。 */
    TOP,

    /** 吸附到屏幕下边。 */
    BOTTOM,

    /** 未吸附：标记位，不承载具体对齐目标。 */
    NONE,
}

/**
 * 画中画位置裁决的封闭状态集合；四个分支覆盖派单要求的「已定位 / 已吸附 / 已钳回屏内 / 拒绝」。
 *
 * 〔共同口径〕所有几何量均为裁决后的最终矩形；钳回态同时保留越界原矩形与钳后矩形，便于复核
 * 钳回位移，禁止静默丢弃原窗口。
 */
sealed class PipPositionState {

    /** 已定位：窗口完整落在屏内且未落入任何吸附阈值；[rect] 为屏内原位矩形。 */
    data class Located(val rect: PipRect) : PipPositionState()

    /** 已吸附：窗口对齐到 [edge] 对应屏幕边；[rect] 为对齐后的矩形（保留另一个轴向的位置）。 */
    data class Snapped(
        val edge: SnapEdge,
        val rect: PipRect,
    ) : PipPositionState()

    /**
     * 已钳回屏内：原矩形越出屏幕，被平移回屏内并保留最小可见边距；[original] 为越界原矩形，
     * [clamped] 为钳后矩形；钳回不缩放窗口、不静默丢弃。
     */
    data class ClampedBack(
        val original: PipRect,
        val clamped: PipRect,
    ) : PipPositionState()

    /** 拒绝：几何输入非法，携带原因码；拒绝态不产生可落地的窗口矩形。 */
    data class Rejected(val reason: PipRejectReason) : PipPositionState()
}

/**
 * 拒绝原因封闭集合；边界用显式分支带可读细节，不用 null / 默认值兜底。
 */
sealed class PipRejectReason {

    /** 窗口宽度非正（≤ 0）；`detail` 记录可读细节。 */
    data class NonPositiveWidth(val detail: String) : PipRejectReason()

    /** 窗口高度非正（≤ 0）；`detail` 记录可读细节。 */
    data class NonPositiveHeight(val detail: String) : PipRejectReason()

    /** 矩形坐标含 NaN / ±Inf；`detail` 记录可读细节。 */
    data class NonFiniteRect(val detail: String) : PipRejectReason()

    /** 屏幕尺寸非法（宽 / 高非有限或非正）；`detail` 记录可读细节。 */
    data class IllegalScreenSize(val detail: String) : PipRejectReason()

    /** 窗口宽 / 高小于最小窗口尺寸；`detail` 记录可读细节。 */
    data class WindowTooSmall(val detail: String) : PipRejectReason()
}

/**
 * 状态迁移事件封闭集合；接线层只能把拖拽 / 松手回调翻译成这里的对象，
 * 迁移规则全部归 [PipPositionMachine]。
 */
sealed class PipPositionEvent {

    /**
     * 拖拽松手：请求按当前矩形在给定屏幕尺寸下裁决位置 / 钳回 / 吸附。
     *
     * @param rect 松手时刻的窗口矩形（拖拽层上报，未做钳制）
     * @param screenWidth 屏幕可用宽度（像素，接线层注入，本状态机不读平台显示度量）
     * @param screenHeight 屏幕可用高度（像素，接线层注入）
     */
    data class DragEnded(
        val rect: PipRect,
        val screenWidth: Double,
        val screenHeight: Double,
    ) : PipPositionEvent()
}

/**
 * 归并裁决出的动作；状态机只出决策，真正改窗口位置由接线层执行。
 */
sealed class PipPositionAction {

    /** 应把窗口定位到 [rect]（屏内原位）。 */
    data class ApplyRect(val rect: PipRect) : PipPositionAction()

    /** 应把窗口吸附对齐到 [edge]，落点矩形为 [rect]。 */
    data class SnapTo(
        val edge: SnapEdge,
        val rect: PipRect,
    ) : PipPositionAction()

    /** 应把越界窗口从 [original] 钳回为 [clamped]；钳回平移不缩放。 */
    data class ClampTo(
        val original: PipRect,
        val clamped: PipRect,
    ) : PipPositionAction()

    /** 状态推进但不改变窗口位置。 */
    data object Keep : PipPositionAction()

    /** 事件被拒绝：非法几何输入，窗口位置原样；`reason` 说明拒绝原因。 */
    data class Rejected(val reason: PipRejectReason) : PipPositionAction()
}

/**
 * 归并结果：下一态 + 接线层应执行的动作。
 *
 * @param next 迁移后的状态；非法输入被拒绝时保留入参原态
 * @param action 接线层应执行的动作（定位 / 吸附 / 钳回 / 保持 / 拒绝）
 */
data class PipPositionResult(
    val next: PipPositionState,
    val action: PipPositionAction,
)
