package io.legado.app.core.host.starburst

/**
 * 星纹压印·角芒纯 JVM 整数模型（为什么这样做：只收口角数 / 半径到顶点坐标与角宽整数表，
 * 不渲染、不取随机、不碰平台类型；适用条件：纯调度层，本包与其他 host 子包互不 import）。
 */

/**
 * 角芒规格（不可变，外部只读）。
 *
 * @property spikes 角数（整数，软区间 [SPIKE_MIN, SPIKE_MAX]，越界钳位）。
 * @property radius 半径（整数，软区间 [RADIUS_MIN, RADIUS_MAX]，越界钳位）。
 */
data class BurstSpec(
    val spikes: Int,
    val radius: Int,
)

/**
 * 单个顶点坐标整数记录（不可变）。
 *
 * @property index 顶点序号（0 起）。
 * @property angleDeg 均分角（整数度，0–359）。
 * @property x 顶点 x 坐标（整数，整数三角函数表折算）。
 * @property y 顶点 y 坐标（整数，整数三角函数表折算）。
 */
data class BurstVertex(
    val index: Int,
    val angleDeg: Int,
    val x: Int,
    val y: Int,
)

/**
 * 角芒状态快照（不可变，外部只读）。
 *
 * @property spec 钳位后的规格。
 * @property vertices 顶点表；未提交时为空表。
 * @property spikeWidthDeg 尖角角宽（整数度，360 / 角数，整除）。
 * @property trimNeeded 角数是否超过 24，需要减角。
 * @property clamped 本次是否发生过软区间钳位。
 * @property idempotent 本次是否与上一条原始输入完全相同。
 * @property lastMs 最近一次被接受事件的时间戳（调用方入参，不取系统时钟）。
 */
data class BurstState(
    val spec: BurstSpec,
    val vertices: List<BurstVertex>,
    val spikeWidthDeg: Int,
    val trimNeeded: Boolean,
    val clamped: Boolean,
    val idempotent: Boolean,
    val lastMs: Long,
)

/** 事件封闭集合：接线侧发动作，顶点表与钳位规则收口在 [StarburstHost]。 */
sealed interface StarburstEvent {

    /** 提交一次角芒：角数 spikes、半径 radius、时间戳 nowMs（调用方入参）。 */
    data class SetBurst(val spikes: Int, val radius: Int, val nowMs: Long) : StarburstEvent

    /** 复位到未提交态；累计统计不清零。 */
    data object Reset : StarburstEvent
}

/** 本包内收口标记：常规接受 / 区间钳位 / 空态或 Failed 拒入 / 重复幂等。 */
enum class StarburstMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 角数 / 半径越软区间被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（发生过钳位）/ Empty（未提交角芒）/ Failed（硬边界非法）。 */
enum class StarburstStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
