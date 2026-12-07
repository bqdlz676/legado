package io.legado.app.core.host.readingcharta

/**
 * 纸卷（charta）纯数据模型（为什么这样做：把纸张数、架宽与折算出的整齐度 /
 * 是否缠结收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 纸卷规格（不可变，外部只读）。
 *
 * @property sheets 纸张数，钳到 [1, 40]，越界计 clamped（判据①）。
 * @property rackMm 架宽（毫米），钳到 [300, 1200]，越界计 clamped（判据②）。
 */
data class ChartaSpec(
    val sheets: Int,
    val rackMm: Int,
)

/**
 * 纸卷状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property tidy 整齐度 = 架宽/1200×0.6 + (40 − 纸张数)/39×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property tangled 是否缠结；架宽 < 450 时 tangled=true，计 tangled（判据④）。
 */
data class ChartaState(
    val spec: ChartaSpec,
    val tidy: Float,
    val tangled: Boolean,
)

/** 事件封闭集合：纸卷侧发动作，钳制、缠结与幂等校验规则收口在 [ReadingchartaHost]。 */
sealed interface ReadingchartaEvent {

    /** 设纸张数；钳到 [1, 40]，越界计 clamped（判据①）。 */
    data class SetSheets(val n: Int) : ReadingchartaEvent

    /** 设架宽（毫米）；钳到 [300, 1200]，越界计 clamped（判据②）。 */
    data class SetRack(val mm: Int) : ReadingchartaEvent

    /** 复位到未设纸张数态；累计统计不清零。 */
    data object Reset : ReadingchartaEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 缠结 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingchartaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纸张数或架宽越界被钳回区间。 */
    CLAMPED,

    /** 架宽 < 450，纸卷缠结。 */
    TANGLED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设纸张数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，留口不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tangled）/ Empty（未设纸张数）/ Failed。 */
enum class ReadingchartaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
