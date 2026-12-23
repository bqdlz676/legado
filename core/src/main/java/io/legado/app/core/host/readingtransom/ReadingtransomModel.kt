package io.legado.app.core.host.readingtransom

/**
 * 阅读气窗纯数据模型（为什么这样做：把窗高与风力折算成通风量与是否吹动书页的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 气窗规格（不可变，外部只读）。
 *
 * @property ventHeightDp 窗高 dp，钳到 [80, 320]，越界计 clamped（判据①）。
 * @property windLevel 风力等级，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class TransomSpec(
    val ventHeightDp: Float,
    val windLevel: Float,
)

/**
 * 气窗状态快照（不可变，外部只读）。
 *
 * @property spec 当前气窗规格；未设窗高时窗高 0、风力 0（判据⑥ Empty 口径）。
 * @property draft 通风量 = min(1, 窗高/320 × 风力)，钳到 [0, 1]（判据③）。
 * @property pageFlutter 通风量 > 0.6 判为吹动书页（判据④）。
 */
data class TransomState(
    val spec: TransomSpec,
    val draft: Float,
    val pageFlutter: Boolean,
)

/** 事件封闭集合：读书位侧发动作，通风量与吹动规则收口在 [ReadingtransomHost]。 */
sealed interface ReadingtransomEvent {

    /** 上报窗高 dp；越界钳到 [80, 320]，同窗高同风力幂等（判据①⑤）。 */
    data class SetVent(val h: Float) : ReadingtransomEvent

    /** 上报风力等级；越界钳到 [0, 1]，同风力同窗高幂等（判据②⑤）。 */
    data class SetWind(val v: Float) : ReadingtransomEvent

    /** 复位到未设窗高态；累计统计不清零。 */
    data object Reset : ReadingtransomEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 吹动书页 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingtransomMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 窗高或风力越界被钳回。 */
    CLAMPED,

    /** 通风量过大，吹动书页置位。 */
    FLUTTER,

    /** 同窗高同风力，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pageFlutter）/ Empty（未设窗高）/ Failed。 */
enum class ReadingtransomStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
