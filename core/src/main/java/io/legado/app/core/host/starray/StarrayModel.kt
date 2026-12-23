package io.legado.app.core.host.starray

/**
 * 星纹压印·射线纯 JVM 整数模型（为什么这样做：只收口射线数 / 半径 / 笔宽到每射步长与
 * 糊角判定整数表，不渲染、不取随机、不碰平台类型；适用条件：纯调度层，本包与其他
 * host 子包互不 import）。
 */

/**
 * 射线规格（不可变，外部只读）。
 *
 * @property rays 射线数（整数，软区间 [RAY_MIN, RAY_MAX]，越界钳位）。
 * @property radius 半径（整数，软区间 [RADIUS_MIN, RADIUS_MAX]，越界钳位）。
 * @property penWidth 笔宽（整数，软区间 [PEN_MIN, PEN_MAX]，越界钳位）。
 */
data class RaySpec(
    val rays: Int,
    val radius: Int,
    val penWidth: Int,
)

/**
 * 单条射线描边记录（不可变）。
 *
 * @property index 射线序号（0 起）。
 * @property angleDeg 均分角（整数度，0–359）。
 * @property stepLen 沿射线步长（整数，半径 / 射线数，整除）。
 * @property penWidth 本条笔宽（整数，钳位后值）。
 * @property blurred 笔宽是否超过半径四分之一，糊角。
 */
data class RayStroke(
    val index: Int,
    val angleDeg: Int,
    val stepLen: Int,
    val penWidth: Int,
    val blurred: Boolean,
)

/**
 * 射线状态快照（不可变，外部只读）。
 *
 * @property spec 钳位后的规格。
 * @property strokes 射线描边表；未提交时为空表。
 * @property stepLen 每射步长（整数，半径 / 射线数）。
 * @property blurred 整体是否糊角。
 * @property suggestedPen 建议笔宽（不超过半径四分之一，至少 1）。
 * @property clamped 本次是否发生过软区间钳位。
 * @property idempotent 本次是否与上一条原始输入完全相同。
 * @property lastMs 最近一次被接受事件的时间戳（调用方入参，不取系统时钟）。
 */
data class RayState(
    val spec: RaySpec,
    val strokes: List<RayStroke>,
    val stepLen: Int,
    val blurred: Boolean,
    val suggestedPen: Int,
    val clamped: Boolean,
    val idempotent: Boolean,
    val lastMs: Long,
)

/** 事件封闭集合：接线侧发动作，步长 / 糊角与钳位规则收口在 [StarrayHost]。 */
sealed interface StarrayEvent {

    /** 提交一组射线：射线数 rays、半径 radius、笔宽 penWidth、时间戳 nowMs。 */
    data class SetRay(val rays: Int, val radius: Int, val penWidth: Int, val nowMs: Long) : StarrayEvent

    /** 复位到未提交态；累计统计不清零。 */
    data object Reset : StarrayEvent
}

/** 本包内收口标记：常规接受 / 区间钳位 / 空态或 Failed 拒入 / 重复幂等。 */
enum class StarrayMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 射线数 / 半径 / 笔宽越软区间被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（发生过钳位）/ Empty（未提交射线）/ Failed（硬边界非法）。 */
enum class StarrayStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
