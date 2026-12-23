package io.legado.app.core.host.inkthatch

/**
 * 屋檐墨瓦排布纯数据模型（为什么这样做：把檐宽与瓦数折算成覆盖密度与漏雨标志的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 茅檐规格（不可变，外部只读）。
 *
 * @property eaveWidthDp 屋檐宽度（dp），钳到 [120, 900]（判据①）。
 * @property tileCount 墨瓦数；< 0 钳到 0（判据②）。
 */
data class ThatchSpec(
    val eaveWidthDp: Float,
    val tileCount: Int,
)

/**
 * 茅檐状态快照（不可变，外部只读）。
 *
 * @property spec 当前茅檐规格；未设檐宽时宽度恒 0、瓦数 0（判据⑥ Empty 口径）。
 * @property coverage 覆盖密度，钳到 [0, 1]（判据③）。
 * @property leaking 密度 < 0.7 判为漏雨（判据④）。
 */
data class ThatchState(
    val spec: ThatchSpec,
    val coverage: Float,
    val leaking: Boolean,
)

/** 事件封闭集合：屋檐侧发动作，覆盖规则收口在 [InkthatchHost]。 */
sealed interface InkthatchEvent {

    /** 设檐宽；越界钳到 [120, 900]，连续同檐宽同瓦数幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : InkthatchEvent

    /** 上报墨瓦数；< 0 钳到 0，连续同瓦数同檐宽幂等（判据②⑤）。 */
    data class DataReady(val n: Int) : InkthatchEvent

    /** 复位到未设檐宽态；累计统计不清零。 */
    data object Reset : InkthatchEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 漏雨 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkthatchMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 檐宽或瓦数越界被钳回。 */
    CLAMPED,

    /** 覆盖不足，漏雨置位。 */
    LEAKING,

    /** 连续同檐宽同瓦数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / leaking）/ Empty（未设檐宽）/ Failed。 */
enum class InkthatchStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
