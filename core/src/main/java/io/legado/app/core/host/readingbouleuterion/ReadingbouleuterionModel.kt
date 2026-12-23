package io.legado.app.core.host.readingbouleuterion

/**
 * 阅读议事厅纯数据模型（为什么这样做：把席位圈数与讲台高折算成声场辐射与是否遮挡视线的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 议事厅规格（不可变，外部只读）。
 *
 * @property seatRings 席位圈数，钳到 [2, 16]（判据①）。
 * @property daisHeightMm 讲台高（毫米），钳到 [200, 2000]（判据②）。
 */
data class BouleuterionSpec(
    val seatRings: Int,
    val daisHeightMm: Int,
)

/**
 * 议事厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前厅座规格；未设圈数时圈数恒 2、讲台恒 200mm（判据⑥ Empty 口径）。
 * @property projection 声场辐射归一值，按判据③折算并钳到 [0, 1]。
 * @property sightBlocked 讲台高严格大于 1200mm 时判为遮挡视线（判据④）。
 */
data class BouleuterionState(
    val spec: BouleuterionSpec,
    val projection: Float,
    val sightBlocked: Boolean,
)

/** 事件封闭集合：议事厅侧发动作，圈数 / 讲台规则收口在 [ReadingbouleuterionHost]。 */
sealed interface ReadingbouleuterionEvent {

    /** 设席位圈数；越界钳到 [2, 16]，连续同圈数同讲台幂等（判据①⑤）。 */
    data class SetRings(val n: Int) : ReadingbouleuterionEvent

    /** 设讲台高（毫米）；越界钳到 [200, 2000]，连续同讲台同圈数幂等（判据②⑤）。 */
    data class SetDais(val v: Int) : ReadingbouleuterionEvent

    /** 复位到未设圈数态；累计统计不清零。 */
    data object Reset : ReadingbouleuterionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 遮挡视线 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingbouleuterionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈数或讲台越界被钳回区间。 */
    CLAMPED,

    /** 讲台高 > 1200mm，判为遮挡视线。 */
    SIGHTBLOCKED,

    /** 连续同圈数同讲台，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包字段恒为 Int，当前无公共输入可达，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sightBlocked）/ Empty（未设圈数）/ Failed。 */
enum class ReadingbouleuterionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
