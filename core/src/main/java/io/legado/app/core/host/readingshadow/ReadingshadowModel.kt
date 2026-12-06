package io.legado.app.core.host.readingshadow

/**
 * 阅读阴影纯数据模型（为什么这样做：把投影长度与光高角折算成遮蔽阴影深度与过暗标记的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阴影规格（不可变，外部只读）。
 *
 * @property castLengthDp 投影长度（dp），钳到 [0, 800]（判据①）。
 * @property lightElevationDeg 光源高角（度），钳到 [10, 90]（判据②）。
 */
data class ShadowSpec(
    val castLengthDp: Float,
    val lightElevationDeg: Float,
)

/**
 * 阴影状态快照（不可变，外部只读）。
 *
 * @property spec 当前阴影规格；未设投影时投影恒 0、高角恒 90（判据⑥ Empty 口径）。
 * @property shadeDepth 遮蔽阴影深度，钳到 [0,1]（判据③）。
 * @property tooDark 阴影深度 > 0.75 判为过暗（判据④）。
 */
data class ShadowState(
    val spec: ShadowSpec,
    val shadeDepth: Float,
    val tooDark: Boolean,
)

/** 事件封闭集合：阅读侧发动作，阴影规则收口在 [ReadingshadowHost]。 */
sealed interface ReadingshadowEvent {

    /** 设投影长度；越界钳到 [0,800]，连续同投影同高角幂等（判据①⑤）。 */
    data class SetCast(val l: Float) : ReadingshadowEvent

    /** 设光高角；越界钳到 [10,90]，连续同高角同投影幂等（判据②⑤）。 */
    data class SetElevation(val e: Float) : ReadingshadowEvent

    /** 复位到未设投影态；累计统计不清零。 */
    data object Reset : ReadingshadowEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingshadowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 投影或高角越界被钳回。 */
    CLAMPED,

    /** 阴影过深，过暗置位。 */
    TOO_DARK,

    /** 连续同投影同高角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tooDark）/ Empty（未设投影）/ Failed。 */
enum class ReadingshadowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
