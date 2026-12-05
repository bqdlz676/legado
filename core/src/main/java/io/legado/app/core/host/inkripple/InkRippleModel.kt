package io.legado.app.core.host.inkripple

/**
 * 墨滴涟漪状态契约（东方美学·墨爆粒子；涟漪如绢帛军图上一圈暖色洇开的墨环，
 * 坐标归一到 [0,1]，时间戳由事件携带，Host 不取系统时钟）。
 *
 * 本包与其他 host 子目录互不 import：涟漪模型、状态快照、事件封闭集合、处置标记与
 * 四态枚举各自在此声明；不持有 UI / 平台类型，可纯 JVM 单测。
 */

/**
 * 单圈涟漪快照（不可变，外部只读）。
 *
 * @property id 涟漪序号，由 Host 自增派发，便于同帧比对与回源。
 * @property x 圆心归一化横坐标，钳到 [0,1]（判据③）。
 * @property y 圆心归一化纵坐标，钳到 [0,1]（判据③）。
 * @property bornMs 出生时刻（毫秒，事件携带），不与系统时钟挂钩。
 */
data class Ripple(
    val id: Int,
    val x: Float,
    val y: Float,
    val bornMs: Long,
)

/**
 * 涟漪墙状态快照（不可变，外部只读）。
 *
 * @property active 当前存活涟漪，按出生先后排列。
 * @property maxActive 同时存活上限，默认 4（判据①）。
 * @property lifeMs 单圈寿命毫秒，默认 900（判据②）。
 */
data class RippleState(
    val active: List<Ripple>,
    val maxActive: Int,
    val lifeMs: Long,
)

/** 事件封闭集合：触点落点、时钟推进、容量调整、复位；迁移规则收口在 [InkRippleHost]。 */
sealed interface RippleEvent {
    /** 落点成圈；x/y 归一化钳制，同毫秒重复只留最后一个（判据③④）。 */
    data class Drop(val x: Float, val y: Float, val atMs: Long) : RippleEvent

    /** 推进时钟；超寿回收，时间回退不移除任何涟漪（判据②⑤）。 */
    data class Tick(val nowMs: Long) : RippleEvent

    /** 调整同时存活上限；n < 1 拒入。 */
    data class SetMax(val n: Int) : RippleEvent

    /** 复位到空态。 */
    data object Reset : RippleEvent
}

/** 处置标记：常规接受 / 越界钳制 / 最早下岗让位 / 到寿回收 / 同毫秒防抖 / 非法时间 / 拒入。 */
enum class RippleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** x/y 越界被钳回 [0,1]。 */
    CLAMPED,

    /** 超容量上限，最早出生者下岗让位。 */
    DISPLACED,

    /** 存活超过 lifeMs，在 Tick 时被回收。 */
    EXPIRED,

    /** 同毫秒重复落点，既有涟漪被最后一次顶替。 */
    DEBOUNCED,

    /** Tick 时间回退，未移除任何涟漪。 */
    INVALID,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(有 displaced/expired/clamped) / Empty(无活跃涟漪) / Failed(携带 reason)。 */
enum class RippleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
