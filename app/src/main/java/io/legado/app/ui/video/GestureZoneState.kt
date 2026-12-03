package io.legado.app.ui.video

/**
 * 播放器播放区竖滑手势分区与亮度 / 音量调节的纯状态集合（不接播放器实例、不碰 Activity / Window / 平台类型）。
 *
 * 〔为什么需要本文件〕接线层把触摸按下与抬起点翻译成 [GestureZoneEvent]，「起点落左半屏判亮度手势、
 * 右半屏判音量手势、纵向滑动幅度映射增量并夹取 0..1、横向滑动或短距滑动不认」的裁决全部收口在
 * [GestureZoneMachine]；本文件只登记落点模型、手势通道枚举、状态语义、未识别 / 拒绝原因码、事件集合与
 * 集中阈值，视觉层与播放器层不得自改状态。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读系统时钟、不做 IO；几何单位为原始像素（Double），dp → px 换算由接线层
 * 在事件入参处完成。本件只管播放区竖滑分区与调节量裁决：悬浮窗拖拽吸附归 WB75 [PipPositionState]，
 * 缓冲卡顿提示归 WB101 [BufferingState]，全屏 / 横竖屏归 WB53 [FullscreenState]，互不重叠。
 */

/**
 * 播放区手势分区与调节裁决的集中阈值表；规格 `docs/规格-功能与交互底层-统一.md` §4.4
 * （`:122`–`:127`）只登记阅读页「点 / 长按 / 滑翻页」三分手势与时间闸，无播放器左右半屏竖滑调亮度 /
 * 音量的条文，规格切片 01～27 与落文-原文 03/04/05 亦无对应条目，下列数值为兜底档位（理由写在各项
 * KDoc），B 段可用真机样本复核后回改本表。
 */
object GestureZonePolicy {

    /**
     * 最小纵向滑动距离（像素）：起点与终点的纵向位移绝对值大于本阈值才认定为调节手势；等于阈值按
     * 短距滑动不认（`>` 口径，边界判定写死在机器裁决里，不随调用方改动）。
     *
     * 兜底取值理由：规格无播放器竖滑阈值条文；阅读页翻页滑动阈值取 64px（见
     * `core/src/main/java/io/legado/app/core/gesture/PageTurnGestureClassifier.kt:38`），那是整页翻页的
     * 大位移；播放区调亮度 / 音量属跟手微调，取 24px 一档，介于轻点容差 16px 与翻页阈值 64px 之间，
     * 既不把点击抖动误判成调节，也不会让明显的竖滑被吞掉。
     */
    const val MIN_VERTICAL_SWIPE_PX: Double = 24.0

    /**
     * 每像素纵向位移对应的调节增量（量程 0..1 内的比例值）：目标值 = 基线值 + 纵向位移（像素）× 本增量。
     *
     * 兜底取值理由：规格无手势增量条文；取 0.01 / px，即竖滑约 100px 走完一档量程 0→1，跟手节奏与
     * 常见播放器亮度 / 音量竖滑档位一致；增量不随屏幕尺寸缩放，屏宽只用于左右半屏分界。
     */
    const val INCREMENT_PER_PIXEL: Double = 0.01

    /** 调节量夹取下界（含）：亮度 / 音量归一化下限 0.0。 */
    const val VALUE_MIN: Double = 0.0

    /** 调节量夹取上界（含）：亮度 / 音量归一化上限 1.0。 */
    const val VALUE_MAX: Double = 1.0

    /**
     * 兜底说明登记位：规格无播放器手势分区 / 增量条文，上述阈值为派单规则下的兜底口径，非产品规格
     * 原值；调参只改本对象一处。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无播放区竖滑调亮度音量条文，纵滑阈值 24px、增量 0.01/px 为常用跟手档，B 段按真机样本复核"
}

/** 手势通道封闭集合：左半屏亮度、右半屏音量；[UNRECOGNIZED] 仅用于未识别结果的标记位，不参与分区裁决。 */
enum class GestureChannel {
    /** 亮度通道：起点落在屏幕左半屏，竖滑调节亮度。 */
    BRIGHTNESS,

    /** 音量通道：起点落在屏幕右半屏，竖滑调节音量。 */
    VOLUME,

    /** 未识别：横向或短距滑动，不归属任何调节通道；仅作结果标记，禁止作为调节目标。 */
    UNRECOGNIZED,
}

/**
 * 触摸落点模型：横坐标 `x`、纵坐标 `y`，几何量一律 Double，便于显式拦截 NaN / ±Inf；
 * 屏宽 / 屏高由事件入参注入，本模型不读平台显示度量。
 */
data class GesturePoint(
    /** 距屏幕左边的距离（像素）。 */
    val x: Double,
    /** 距屏幕上边的距离（像素）；屏幕坐标向下为正，上滑时终点纵坐标小于起点。 */
    val y: Double,
) {
    /** 两个坐标是否全部有限（非 NaN、非 ±Inf）；任一不满足即为非法落点。 */
    val isFinite: Boolean
        get() = x.isFinite() && y.isFinite()
}

/**
 * 手势分区裁决的封闭状态集合；三个分支覆盖派单要求的「已调节 / 未识别（横向或短距）/ 拒绝」。
 *
 * 〔共同口径〕已调节态同时携带通道与夹取后的目标值；未识别态不显式产生调节量；拒绝态不产生可落地的
 * 目标值，原因码分支保留可读细节，禁止用 null / 默认值兜底。
 */
sealed class GestureZoneState {

    /**
     * 已调节：手势被认定为 [channel] 通道的竖滑调节；[targetValue] 为累加增量并夹取到
     * 0..1 后的目标值，[delta] 为本段滑动算出的未夹取增量（上滑为正、下滑为负），便于接线层复核手感。
     */
    data class Adjusted(
        val channel: GestureChannel,
        val targetValue: Double,
        val delta: Double,
    ) : GestureZoneState()

    /** 未识别：横向滑动或短距滑动，不归属亮度 / 音量通道；[reason] 说明不认的具体形态。 */
    data class Unrecognized(val reason: UnrecognizedReason) : GestureZoneState()

    /** 拒绝：输入非法（屏宽非正、起终点越界、目标值非有限），不产生调节目标；[reason] 说明拒绝原因。 */
    data class Rejected(val reason: GestureRejectReason) : GestureZoneState()
}

/**
 * 未识别原因封闭集合；横向主导与短距竖滑分别立分支，接线层可据原因决定是否把事件放行给其余监听入口。
 */
sealed class UnrecognizedReason {

    /**
     * 横向主导：横向位移绝对值大于纵向位移，判为横向滑动（翻页 / 拖拽一类），不认作亮度 / 音量调节。
     *
     * @param horizontalDx 横向位移（终点 x − 起点 x，像素，带符号）
     * @param verticalDy 纵向位移（起点 y − 终点 y，像素，上滑为正）
     */
    data class HorizontalDominant(val horizontalDx: Double, val verticalDy: Double) : UnrecognizedReason()

    /**
     * 短距竖滑：纵向位移未超过最小纵滑距离阈值，视为点击 / 抖动，不认作调节手势。
     *
     * @param verticalDy 纵向位移（起点 y − 终点 y，像素，上滑为正）
     * @param minThresholdPx 最小纵滑距离阈值（取自 [GestureZonePolicy.MIN_VERTICAL_SWIPE_PX]）
     */
    data class ShortVerticalSwipe(val verticalDy: Double, val minThresholdPx: Double) : UnrecognizedReason()
}

/**
 * 拒绝原因封闭集合；边界用显式分支带可读细节，不用 null / 默认值兜底。
 */
sealed class GestureRejectReason {

    /** 屏幕尺寸非正（宽或高 ≤ 0，或非有限）；`detail` 记录可读细节。 */
    data class NonPositiveScreenSize(val detail: String) : GestureRejectReason()

    /** 起点或终点落在屏幕几何范围之外（x ∉ [0, 屏宽] 或 y ∉ [0, 屏高]）；`detail` 记录越界落点。 */
    data class PointOutOfBounds(val detail: String) : GestureRejectReason()

    /** 调节目标值非有限（NaN / ±Inf，兜底分支：有限校验通过后理论上不会出现，保留作显式边界）；`detail` 记录可读细节。 */
    data class NonFiniteValue(val detail: String) : GestureRejectReason()
}

/**
 * 状态迁移事件封闭集合；接线层只能把触摸回调翻译成这里的对象，裁决规则全部归 [GestureZoneMachine]。
 */
sealed class GestureZoneEvent {

    /**
     * 一次竖滑调节手势：按下点 [start] 到抬起点 [end]，在给定屏幕尺寸下对照基线值 [baseline] 裁决通道与目标值。
     *
     * @param start 按下落点（触摸层上报，未做边界钳制）
     * @param end 抬起落点（触摸层上报，未做边界钳制）
     * @param screenWidth 屏幕可用宽度（像素，接线层注入，本状态机不读平台显示度量）
     * @param screenHeight 屏幕可用高度（像素，越界校验用；本状态机不读平台显示度量）
     * @param baseline 调节前的当前归一化值（0..1），增量在其上累加后再夹取
     */
    data class SwipeGesture(
        val start: GesturePoint,
        val end: GesturePoint,
        val screenWidth: Double,
        val screenHeight: Double,
        val baseline: Double,
    ) : GestureZoneEvent()
}

/**
 * 归并裁决出的动作；状态机只出决策，真正改亮度 / 音量由接线层执行。
 */
sealed class GestureZoneAction {

    /** 应把 [channel] 通道的调节量落到 [targetValue]（已夹取到 0..1）。 */
    data class ApplyAdjustment(
        val channel: GestureChannel,
        val targetValue: Double,
    ) : GestureZoneAction()

    /** 状态推进但不产生调节动作（未识别事件保留给其余监听入口）。 */
    data object Keep : GestureZoneAction()

    /** 事件被拒绝：非法输入，调节量原样；`reason` 说明拒绝原因。 */
    data class Rejected(val reason: GestureRejectReason) : GestureZoneAction()
}

/**
 * 归并结果：裁决状态 + 接线层应执行的动作。
 *
 * @param state 裁决后的状态（已调节 / 未识别 / 拒绝）
 * @param action 接线层应执行的动作（落地调节 / 保持 / 拒绝）
 */
data class GestureZoneResult(
    val state: GestureZoneState,
    val action: GestureZoneAction,
)
