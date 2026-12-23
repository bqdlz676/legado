package io.legado.app.core.host.readingsolarium

/**
 * 晒台（solarium）纯数据模型（为什么这样做：把晒台宽、遮篷数与折算出的光感强度 / 是否刺眼
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 晒台规格（不可变，外部只读）。
 *
 * @property terraceMm 晒台宽（毫米），钳到 [1200, 6000]，越界计 clamped（判据①）。
 * @property awnings 遮篷数，钳到 [0, 8]，越界计 clamped（判据②）。
 */
data class SolariumSpec(
    val terraceMm: Int,
    val awnings: Int,
)

/**
 * 晒台状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property glare 光感强度 = 晒台宽/6000×0.6 + (8 − 遮篷数)/8×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property harsh 是否刺眼；光感强度 > 0.8 时 harsh=true，计 harsh（判据④）。
 */
data class SolariumState(
    val spec: SolariumSpec,
    val glare: Float,
    val harsh: Boolean,
)

/** 事件封闭集合：晒台侧发动作，钳制、刺眼与幂等校验规则收口在 [ReadingsolariumHost]。 */
sealed interface ReadingsolariumEvent {

    /** 设晒台宽（毫米）；钳到 [1200, 6000]，越界计 clamped（判据①）。 */
    data class SetTerrace(val mm: Int) : ReadingsolariumEvent

    /** 设遮篷数；钳到 [0, 8]，越界计 clamped（判据②）。 */
    data class SetAwnings(val n: Int) : ReadingsolariumEvent

    /** 复位到未设晒台宽态；累计统计不清零。 */
    data object Reset : ReadingsolariumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 刺眼 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingsolariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 晒台宽或遮篷数越界被钳回区间。 */
    CLAMPED,

    /** 光感强度 > 0.8，晒台反光刺眼。 */
    HARSH,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设晒台宽 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此标记仅为枚举收口保留，不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / harsh）/ Empty（未设晒台宽）/ Failed。 */
enum class ReadingsolariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
