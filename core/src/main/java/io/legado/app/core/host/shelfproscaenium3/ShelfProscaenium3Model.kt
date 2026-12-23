package io.legado.app.core.host.shelfproscaenium3

/**
 * 台口（proscaenium）纯数据模型。
 * 为什么这样做：把台口柱数与台深折算成台前宽感与是否逼仄的不可变快照，宽感折算与
 * 逼仄判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 3 以避让已占用的 shelfproscaenium 名位。
 */

/**
 * 台口规格（不可变，外部只读）。
 *
 * @property columns 台口柱数，钳到 [3, 15]，越界计 clamped（判据①）。
 * @property stageMm 台深（毫米），钳到 [1500, 6000]，越界计 clamped（判据②）。
 */
data class Proscaenium3Spec(
    val columns: Int,
    val stageMm: Int,
)

/**
 * 台口状态快照（不可变，外部只读）。
 *
 * @property spec 当前台口规格；未设柱数时为 Empty（判据⑥）。
 * @property frontage 台前宽感 = min(1, 柱数/15×0.45 + 台深/6000×0.55)，钳到 [0,1]（判据③）。
 * @property narrow 是否逼仄；台深严格小于 2200mm 时为 true（判据④）。
 */
data class Proscaenium3State(
    val spec: Proscaenium3Spec,
    val frontage: Float,
    val narrow: Boolean,
)

/** 事件封闭集合：设柱数 / 设台深 / 复位；钳制、逼仄与幂等规则收口在 [ShelfProscaenium3Host]。 */
sealed interface Shelfproscaenium3Event {

    /** 设台口柱数；钳到 [3, 15]，越界计 clamped（判据①）。 */
    data class SetColumns(val n: Int) : Shelfproscaenium3Event

    /** 设台深（毫米）；钳到 [1500, 6000]，越界计 clamped（判据②）。 */
    data class SetStage(val mm: Int) : Shelfproscaenium3Event

    /** 复位到未设柱数态；累计统计不清零。 */
    data object Reset : Shelfproscaenium3Event
}

/** 本包内收口标记：常规接受 / 柱数或台深钳制 / 逼仄触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Shelfproscaenium3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数或台深越界被钳回区间。 */
    CLAMPED,

    /** 台深严格小于 2200mm，判为逼仄。 */
    NARROW,

    /** 连续相同 (columns, stageMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / narrow）/ Empty（未设柱数）/ Failed。 */
enum class Shelfproscaenium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
