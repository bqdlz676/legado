package io.legado.app.core.host.shelfrelic

/**
 * 书架遗珍纯数据模型（为什么这样做：把架上孤本珍本的册数与总册数折算的珍稀度、上锁状态
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 遗珍规格（不可变，外部只读）。
 *
 * @property relicCount 珍本册数，钳到 [0, totalCount]，超出总数钳回（判据②）。
 * @property totalCount 架上总册数，钳到 [1, 9999]，越界计 clamped（判据①）。
 */
data class RelicSpec(
    val relicCount: Int,
    val totalCount: Int,
)

/**
 * 遗珍状态快照（不可变，外部只读）。
 *
 * @property spec 当前遗珍规格。
 * @property rarity 珍稀度 = relicCount / totalCount，钳到 [0, 1]（判据③）。
 * @property locked 珍稀度 > 0.3 时为 true，计 locked（判据④）。
 */
data class RelicState(
    val spec: RelicSpec,
    val rarity: Float,
    val locked: Boolean,
)

/** 事件封闭集合：书架侧发动作，册数 / 总数钳制与上锁判定规则收口在 [ShelfrelicHost]。 */
sealed interface ShelfrelicEvent {

    /** 设珍本册数；钳到 [0, totalCount]，超出总数钳回，计 clamped（判据②⑤）。 */
    data class SetRelic(val n: Int) : ShelfrelicEvent

    /** 设架上总册数；钳到 [1, 9999]，越界计 clamped（判据①⑤）。 */
    data class SetTotal(val n: Int) : ShelfrelicEvent

    /** 复位到未设总数态；累计统计不清零。 */
    data object Reset : ShelfrelicEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 珍稀上锁 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ShelfrelicMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 册数或总数越界被钳回区间。 */
    CLAMPED,

    /** 珍稀度超阈值，珍本上锁。 */
    LOCKED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / locked）/ Empty（未设总数）/ Failed。 */
enum class ShelfrelicStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
