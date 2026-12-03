package io.legado.app.ui.main

/**
 * 键盘避让气口（抽象像素）：焦点控件底边与键盘顶边之间保留的最小空隙。
 *
 * 规格锚点：`docs/落文-规格切片/切片-25-卡片设计规格.md:16`（卡片之间 12dp）、
 * `:30`（满宽卡片左右各 12dp 边距）；键盘避让无独立规格条目，沿用 12dp 同口径气口。
 * 本件只给抽象像素口径，dp / px 密度换算归视觉层，状态机不读平台窗口。
 */
const val KEYBOARD_AVOID_MARGIN_PX: Int = 12

/**
 * 内容上移上限（抽象像素）：兜底值，规格无条目。
 *
 * 兜底理由：`docs/落文-规格切片/切片-25-卡片设计规格.md` 与
 * `docs/落文-规格切片/切片-15-全局动效铁律.md` 均未给键盘避让的上移上限；
 * 取 320 抽象像素，覆盖常见贴底输入框被遮场景，同时避免长表单整体上移出可视窗。
 * 宿主可按屏高 / 表单高度在 [KeyboardAvoider.adjust] 入参覆写，本常量只作默认档。
 */
const val KEYBOARD_AVOID_MAX_SHIFT_PX: Int = 320

/**
 * 键盘避让几何输入：全部为抽象像素，y 轴向下为正；不依赖 Android WindowInsets 类型。
 *
 * @property visibleWindowHeightPx 当前可视窗高度（不含已被键盘遮去的部分）
 * @property keyboardHeightPx 弹出键盘的高度；0 表示键盘未弹出，负值为非法输入
 * @property focusBottomYPx 当前获焦控件底边的 y 坐标（自可视窗顶边起算）
 * @property contentTopYPx 可平移内容区顶边的 y 坐标；与 [focusBottomYPx] 构成内容区间
 */
data class KeyboardAvoidInput(
    val visibleWindowHeightPx: Int,
    val keyboardHeightPx: Int,
    val focusBottomYPx: Int,
    val contentTopYPx: Int,
)

/**
 * 避让计算结果摘要：供宿主落日志与驱动视觉层；详尽分支见 [KeyboardAvoidState]。
 *
 * @property shiftPx 建议上移像素（恒非负；拒绝分支为 0 或已触顶的上限值）
 * @property reachedMaxShift 是否已触及最大平移上限并被夹取
 * @property focusStillOccluded 触顶夹取后焦点是否仍被键盘遮挡
 */
data class KeyboardAvoidOutcome(
    val shiftPx: Int,
    val reachedMaxShift: Boolean,
    val focusStillOccluded: Boolean,
)

/**
 * 键盘避让拒绝原因：每条边界分支显式登记，禁 null 兜底、禁静默截断。
 *
 * 被拒绝的输入不产生平移；触顶仍遮挡分支随 [KeyboardAvoidState.Rejected] 携带残余遮挡量。
 */
enum class KeyboardAvoidRejectReason {

    /** 键盘高度为负：几何输入不自洽，无法推算键盘顶边。 */
    NEGATIVE_KEYBOARD_HEIGHT,

    /** 可视窗高度非正：没有可避让的可视区域。 */
    NON_POSITIVE_VISIBLE_HEIGHT,

    /** 焦点控件底边为负：坐标越出可视窗顶边之上。 */
    NEGATIVE_FOCUS_BOTTOM,

    /** 内容区间不可表示：内容顶边为负，或焦点底边低于内容顶边（区间倒置）。 */
    CONTENT_RANGE_UNREPRESENTABLE,

    /** 已触最大平移上限后焦点仍被遮挡：携带残余遮挡量，交宿主决定降级展示。 */
    STILL_OCCLUDED_AFTER_MAX,
}

/**
 * 键盘避让事件：焦点 / 键盘状态变化触发重算；键盘收起或退出输入触发回落。
 */
sealed class KeyboardAvoidEvent {

    /** 几何输入更新，请求按最新可见窗、键盘与焦点位置重算平移量。 */
    data class Recompute(val input: KeyboardAvoidInput) : KeyboardAvoidEvent()

    /** 键盘收起 / 退出输入：平移回落 0，连续触发幂等。 */
    object Reset : KeyboardAvoidEvent()
}

/**
 * 键盘避让状态（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只做「键盘遮挡 → 内容上移量」的纯几何裁决，不管状态栏沉浸（归
 * [ImmersiveBarState] / `ImmersiveBarMachine`）、不管滚动锚点保存恢复（归
 * [ScrollAnchorState] / `ScrollAnchorKeeper`），也不持有 View / Compose 状态。
 * 接入层把 [Shifted.shiftPx] 映射成视觉位移，本件不碰平台窗口。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.book.*，普通 JVM
 * 单测可直接构造与断言。
 */
sealed class KeyboardAvoidState {

    /** 无需平移：键盘未弹出，或焦点底边加边距本就在键盘顶边之上。 */
    object NoShiftRequired : KeyboardAvoidState()

    /**
     * 已平移：内容需上移 [shiftPx] 像素。
     *
     * @property shiftPx 上移像素（恒非负）
     * @property clamped 是否触及最大平移上限并被夹取；未触顶为 false
     */
    data class Shifted(
        val shiftPx: Int,
        val clamped: Boolean,
    ) : KeyboardAvoidState()

    /**
     * 显式拒绝：输入非法或触顶后仍遮挡，状态不做静默降级。
     *
     * @property reason 拒绝原因
     * @property residualOcclusionPx 触顶夹取后仍残留的遮挡像素；仅
     * [KeyboardAvoidRejectReason.STILL_OCCLUDED_AFTER_MAX] 分支非负，其余分支恒为 0
     */
    data class Rejected(
        val reason: KeyboardAvoidRejectReason,
        val residualOcclusionPx: Int = 0,
    ) : KeyboardAvoidState()
}
