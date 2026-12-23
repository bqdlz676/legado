package io.legado.app.core.host.inkburst

/**
 * 墨点爆发纯 JVM 整数模型（为什么这样做：只收口中心点 / 强度 / 粒子数到每颗粒子的
 * 角度与初速整数表，不渲染、不取随机、不碰平台类型；适用条件：纯调度层，本包与其他
 * host 子包互不 import）。
 */

/**
 * 爆发规格（不可变，外部只读）。
 *
 * @property cx 中心点 x（整数，软区间 [COORD_MIN, COORD_MAX]，越界钳位）。
 * @property cy 中心点 y（整数，软区间 [COORD_MIN, COORD_MAX]，越界钳位）。
 * @property strength 强度（整数，钳到 [STRENGTH_MIN, STRENGTH_MAX]）。
 * @property count 粒子数（整数，钳到 [COUNT_MIN, COUNT_MAX]）。
 */
data class BurstSpec(
    val cx: Int,
    val cy: Int,
    val strength: Int,
    val count: Int,
)

/**
 * 单颗粒子的初速整数记录（不可变）。
 *
 * @property index 粒子序号（0 起）。
 * @property angleDeg 发射角（整数度，0–359，等分角表）。
 * @property speed 初速大小（整数，由强度与环带因子折算）。
 * @property vx 初速 x 分量（整数，整数三角函数表折算）。
 * @property vy 初速 y 分量（整数，整数三角函数表折算）。
 */
data class BurstParticle(
    val index: Int,
    val angleDeg: Int,
    val speed: Int,
    val vx: Int,
    val vy: Int,
)

/**
 * 爆发状态快照（不可变，外部只读）。
 *
 * @property spec 钳位后的规格。
 * @property particles 初速表；未爆发时为空表。
 * @property clamped 本次是否发生过软区间钳位。
 * @property idempotent 本次是否与上一条原始输入完全相同。
 */
data class BurstState(
    val spec: BurstSpec,
    val particles: List<BurstParticle>,
    val clamped: Boolean,
    val idempotent: Boolean,
)

/** 事件封闭集合：书案侧发动作，角度 / 初速表与钳位规则收口在 [InkburstHost]。 */
sealed interface InkburstEvent {

    /** 提交一次爆发：中心点 (cx, cy)、强度 strength、粒子数 count。 */
    data class SetBurst(val cx: Int, val cy: Int, val strength: Int, val count: Int) : InkburstEvent

    /** 复位到未爆发态；累计统计不清零。 */
    data object Reset : InkburstEvent
}

/** 本包内收口标记：常规接受 / 区间钳位 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkburstMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 中心坐标 / 强度 / 粒子数越软区间被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（发生过钳位）/ Empty（未提交爆发）/ Failed（硬边界非法）。 */
enum class InkburstStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
