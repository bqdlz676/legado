package io.legado.app.ui.card

import kotlin.math.hypot

/**
 * WB58 · 卡片点击与长按交互状态机（ui/card 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「按下 → 抬起判点击 / 超时长按 / 滑出取消 / 双击判定」的
 * 生命周期快照与事件；不挂 Compose 手势识别、不取系统时钟、不持有 MotionEvent
 * （画面层采集后转成本件事件注入）；不做按压视觉态（阴影 / 前倾归 CardBase 与
 * InkExploreMotion），不筛书目、不排骨架（归 WB04 / WB50 既有件）。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，普通 JVM
 * 单测可直接构造与断言；时间戳一律由宿主注入，本件不取系统时钟。
 */

/**
 * 触点坐标：归一到本层的平面 x/y；NaN / 无穷为非法坐标，归约器显式拒绝，不静默兜底。
 */
data class PressPoint(
    val x: Float,
    val y: Float,
) {

    /** 坐标是否合法：x/y 均为有限值（非 NaN、非正负无穷）。 */
    val isValid: Boolean
        get() = x.isFinite() && y.isFinite()

    /** 到另一触点的欧氏距离（像素口径）；两点合法性由归约器先校验再调用。 */
    fun distanceTo(other: PressPoint): Float = hypot(x - other.x, y - other.y)
}

/**
 * 按压轨迹：按下时刻、初始坐标、当前坐标与已移动距离；距离随当前坐标相对初始坐标实时折算。
 *
 * @property pressedAtMillis 按下时刻毫秒时间戳（宿主注入时钟）
 * @property origin 按下初始坐标
 * @property current 最近一次上报坐标（按下 / 移动 / 抬起）
 */
data class PressTrack(
    val pressedAtMillis: Long,
    val origin: PressPoint,
    val current: PressPoint,
) {

    /** 当前坐标相对初始坐标的已移动距离（像素）。 */
    val movedDistance: Float
        get() = origin.distanceTo(current)
}

/**
 * 拒绝原因：每条边界分支显式登记，禁 null 兜底、禁静默吞事件；被拒事件不写入按压快照。
 */
enum class PressRejectReason {

    /** 坐标非法：x/y 为 NaN 或正负无穷。 */
    ILLEGAL_COORDINATE,

    /** 时长非法：时刻为负，或按压间隔为负（时钟回拨）。 */
    NEGATIVE_DURATION,
}

/**
 * 卡片按压快照（sealed 六态）。
 *
 * 态族：空闲 [Idle] → 按压中 [Pressing] → 点击完成 [TapCompleted] / 长按触发
 * [LongPressTriggered] / 滑出取消 [SlipCancelled]；非法输入落 [Rejected] 并携带
 * 原因码与拒绝前快照。长按与点击互斥：触发长按后抬起只收口回空闲，不再产生点击。
 */
sealed class CardPressState {

    /**
     * 空闲：无在途按压；[lastTapAtMillis] 为上一次被接受点击的时刻，供双击窗口比对，
     * 0 表示没有可比对的上一次点击。
     */
    data class Idle(val lastTapAtMillis: Long = 0L) : CardPressState()

    /**
     * 按压中：手指已落下、尚未抬起或超时长按；轨迹随 Move 事件更新当前坐标。
     *
     * @property lastTapAtMillis 进入本次按压前上一次被接受点击的时刻；供抬起时双击窗口比对，
     * 0 表示没有可比对的上一次点击。
     */
    data class Pressing(
        val track: PressTrack,
        val lastTapAtMillis: Long = 0L,
    ) : CardPressState()

    /**
     * 长按触发：按住时长达到长按阈值；触发后不再判点击，抬起只收口回空闲。
     *
     * @property track 触发时刻的按压轨迹
     * @property heldMillis 从按下到触发长按的持有时长毫秒
     */
    data class LongPressTriggered(
        val track: PressTrack,
        val heldMillis: Long,
    ) : CardPressState()

    /**
     * 点击完成：抬起时位移在滑动容差内，判为一次点击；[isDoubleTap] 表示与上一次
     * 点击间隔落在双击窗口内。双击判定后计时基准清零，第三次点击不沿双击链连判。
     *
     * @property track 抬起时刻的按压轨迹
     * @property completedAtMillis 点击完成时刻毫秒时间戳
     * @property isDoubleTap 是否与上一次点击构成双击
     */
    data class TapCompleted(
        val track: PressTrack,
        val completedAtMillis: Long,
        val isDoubleTap: Boolean,
    ) : CardPressState()

    /**
     * 滑出取消：位移超过滑动容差，判为滑动 / 拖出，不计点击也不计长按；一旦取消，
     * 手指回位仍保持取消态，不恢复按压中。
     *
     * @property track 取消时刻的按压轨迹
     * @property movedDistance 取消时已移动距离（像素）
     */
    data class SlipCancelled(
        val track: PressTrack,
        val movedDistance: Float,
    ) : CardPressState()

    /**
     * 拒绝：事件未通过校验，未写入按压快照；拒绝前状态原样保留，改输入后可直接重试。
     *
     * @property reason 拒绝原因码
     * @property stateBefore 拒绝前快照
     */
    data class Rejected(
        val reason: PressRejectReason,
        val stateBefore: CardPressState,
    ) : CardPressState()

    companion object {

        /**
         * 长按阈值：按住达到该时长（含边界，`held >= 阈值`）触发长按，且不再判点击。
         *
         * 兜底取值：规格切片未给长按超时常量；500ms 对齐框架手势默认长按超时
         * （ViewConfiguration.longPressTimeout 同量级）。依据：切片-25:20 书架卡
         * 「长按菜单＝置顶/导出批注/删除」需与系统长按手势同档，避免长按先被滚动竞争吞掉。
         */
        const val LONG_PRESS_TIMEOUT_MILLIS: Long = 500L

        /**
         * 滑动容差：抬起 / 移动时位移超过该值（严格大于）判滑出取消，等于容差仍算点击。
         *
         * 锚点：docs/落文-规格切片/切片-25-卡片设计规格.md:16 卡片间距 12dp；规格未给
         * 手势滑出容差条目，兜底取 12px（1x 密度像素口径），与卡片间距同量级，防止
         * 指尖自然抖动误判滑动。
         */
        const val SLIP_TOLERANCE_PX: Float = 12f

        /**
         * 双击窗口：两次被接受点击间隔严格小于该值判双击，等于窗口不算双击。
         *
         * 兜底取值：规格切片未给双击窗口条目；300ms 对齐框架双击判定默认窗口
         * （ViewConfiguration.doubleTapTimeout 同量级），保证双击判定节奏与系统手势一致。
         */
        const val DOUBLE_TAP_WINDOW_MILLIS: Long = 300L

        /** 初始态：空闲，无可比对的上一次点击。 */
        val Initial: CardPressState = Idle()
    }
}

/**
 * 按压事件：状态机唯一入口；宿主只发事件、不直接改 [CardPressState]。
 * 归约规则见 `CardPressMachine`，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface CardPressEvent {

    /**
     * 按下：手指落到卡片上；坐标与时刻先校验，非法落拒绝态。
     *
     * @param point 按下坐标
     * @param now 按下时刻毫秒时间戳（宿主注入时钟）
     */
    data class PressDown(
        val point: PressPoint,
        val now: Long,
    ) : CardPressEvent

    /**
     * 移动：按住期间指尖位移；位移超容差判滑出取消，未超则更新轨迹当前坐标。
     */
    data class Move(
        val point: PressPoint,
        val now: Long,
    ) : CardPressEvent

    /**
     * 抬起：手指离开卡片；按压中按位移与时长判点击 / 滑出取消，长按触发后抬起只收口空闲。
     */
    data class PressUp(
        val point: PressPoint,
        val now: Long,
    ) : CardPressEvent

    /**
     * 时钟复核：宿主按注入时钟回喂一次当前时刻，按压中据此判定是否达到长按阈值；
     * 不依赖本件取系统时钟。
     */
    data class Tick(val now: Long) : CardPressEvent
}
