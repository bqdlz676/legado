package io.legado.app.core.host.longpress

/**
 * 长按判定模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明裁决、快照与事件封闭集合，不引用其他 host 包。
 * 主题：按下时长与触点位移 → 命中长按 / 拖选 / 取消；时长与位移阈值入参。
 * 位移一律 Int；时长与时刻由事件入参携带，Host 不取系统钟。
 */

/** 裁决结果：命中长按 / 转入拖选 / 短按取消。 */
enum class LongpressVerdict {
    LONG_HIT,
    DRAG_SELECT,
    CANCEL,
}

/** 一次按压裁决的不可变快照（外部只读）。 */
data class LongpressSnapshot(
    val verdict: LongpressVerdict,
    val holdMs: Long,
    val driftPx: Int,
    val settled: Boolean,
)

/** 事件封闭集合：壳层把触点换算成事件，迁移收口在 [LongpressHost]。 */
sealed interface LongpressEvent {

    /** 按下：锚点坐标，nowMs 入参代替系统钟。 */
    data class Down(val x: Int, val y: Int, val nowMs: Long) : LongpressEvent

    /** 移动：当前触点坐标，nowMs 入参。 */
    data class Move(val x: Int, val y: Int, val nowMs: Long) : LongpressEvent

    /** 抬起：nowMs 入参；与按下时刻之差即按住时长。 */
    data class Release(val nowMs: Long) : LongpressEvent

    /** 重设阈值：长按所需时长 ms；允许漂移 px。 */
    data class Configure(val holdMs: Long, val driftPx: Int) : LongpressEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : LongpressEvent
}

/** 最近一条事件处置标记。 */
enum class LongpressMark {
    PLAIN,
    LONG,
    DRAG,
    CANCEL,
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 收口过长按命中；
 * - [Degraded] 出现过拖选或短按取消；
 * - [Empty] 尚无按压样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class LongpressStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
