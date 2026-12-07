package io.legado.app.core.host.inkwell2

/**
 * 墨池边界纯 JVM 整数模型（为什么这样做：只收口画布尺寸 / 安全区到可用矩形、到边距离
 * 与越界回收标记，不渲染、不取平台类型；适用条件：纯调度层，本包与其他 host 子包互不
 * import。包名避让既有 host/inkwell，故后缀 2 并存，不删不改既有件）。
 */

/**
 * 画布规格（不可变，外部只读）。
 *
 * @property width 画布宽（整数 px，钳到 [SIZE_MIN, SIZE_MAX]）。
 * @property height 画布高（整数 px，钳到 [SIZE_MIN, SIZE_MAX]）。
 * @property safePad 安全区内边距（整数 px，钳到 [0, min(width, height) / 2]）。
 */
data class Well2Spec(
    val width: Int,
    val height: Int,
    val safePad: Int,
)

/**
 * 可用矩形（不可变，外部只读）。
 *
 * @property x 矩形左边界。
 * @property y 矩形上边界。
 * @property w 矩形宽。
 * @property h 矩形高。
 */
data class Well2Rect(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
)

/**
 * 墨池边界状态快照（不可变，外部只读）。
 *
 * @property spec 钳位后的画布规格。
 * @property rect 安全区内侧的可用矩形。
 * @property edgeDist 最近一次落点到矩形边的距离；界内为非负，越界为负。
 * @property lastRecycled 最近一次落点是否越界被回收。
 * @property retainedCount 落在可用矩形内的粒子数。
 * @property recycledCount 越界被回收的粒子数。
 */
data class Well2State(
    val spec: Well2Spec,
    val rect: Well2Rect,
    val edgeDist: Int,
    val lastRecycled: Boolean,
    val retainedCount: Int,
    val recycledCount: Int,
)

/** 事件封闭集合：书案侧发动作，矩形折算 / 到边距离与回收判定收口在 [Inkwell2Host]。 */
sealed interface Well2Event {

    /** 设置画布：宽 width、高 height、安全区内边距 safePad。 */
    data class SetCanvas(val width: Int, val height: Int, val safePad: Int) : Well2Event

    /** 投放一颗粒子到坐标 (x, y)；越界可用矩形即打回收标记。 */
    data class PlaceParticle(val x: Int, val y: Int) : Well2Event

    /** 复位到未设画布态；累计统计不清零。 */
    data object Reset : Well2Event
}

/** 本包内收口标记：常规接受 / 区间钳位 / 空态或 Failed 拒入 / 重复幂等。 */
enum class Well2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 画布尺寸或安全边距越软区间被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（clamped）/ Empty（未设画布）/ Failed（硬边界非法）。 */
enum class Well2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
