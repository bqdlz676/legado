package io.legado.app.core.host.inkstippling

/**
 * 墨点皴纯数据模型（为什么这样做：把点数与疏密折算成皴面覆盖度与是否过密的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 点法规格（不可变，外部只读）。
 *
 * @property dotCount 墨点数，钳到 [0, 5000]（判据①）。
 * @property density 疏密（0 疏 ~ 1 密），钳到 [0, 1]（判据②）。
 */
data class StippleSpec(
    val dotCount: Int,
    val density: Float,
)

/**
 * 点法状态快照（不可变，外部只读）。
 *
 * @property spec 当前点法规格；未设点数时点数恒 0、疏密 0（判据⑥ Empty 口径）。
 * @property coverage 皴面覆盖度归一值，钳到 [0, 1]（判据③）。
 * @property overDense 覆盖度 > 0.9 判为过密（判据④）。
 */
data class StippleState(
    val spec: StippleSpec,
    val coverage: Float,
    val overDense: Boolean,
)

/** 事件封闭集合：点法发动作，点数 / 疏密钳制、覆盖与过密判定收口在 [InkstipplingHost]。 */
sealed interface InkstipplingEvent {

    /** 上报点数；越界钳到 [0, 5000]，连续同点数同疏密幂等（判据①⑤）。 */
    data class DataReady(val n: Int) : InkstipplingEvent

    /** 设疏密；越界钳到 [0, 1]，连续同疏密同点数幂等（判据②⑤）。 */
    data class SetDensity(val v: Float) : InkstipplingEvent

    /** 复位到未设点数态；累计统计不清零。 */
    data object Reset : InkstipplingEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过密 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkstipplingMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 点数或疏密越界被钳回。 */
    CLAMPED,

    /** 覆盖度大于 0.9，点法过密。 */
    OVER_DENSE,

    /** 连续同点数同疏密，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overDense）/ Empty（未设点数）/ Failed。 */
enum class InkstipplingStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
