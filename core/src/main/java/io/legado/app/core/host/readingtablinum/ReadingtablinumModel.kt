package io.legado.app.core.host.readingtablinum

/**
 * 阅读档案书房纯数据模型（为什么这样做：把架阁层数与卷轴数折算成取阅可达与是否拥挤的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有书房 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书房规格（不可变，外部只读）。
 *
 * @property shelfTiers 架阁层数，钳到 [1, 6]（判据①）。
 * @property scrollCount 卷轴数，钳到 [10, 400]（判据②）。
 */
data class TablinumSpec(
    val shelfTiers: Int,
    val scrollCount: Int,
)

/**
 * 书房状态快照（不可变，外部只读）。
 *
 * @property spec 当前书房规格；未设层数时层数恒 1、卷轴数恒 10（判据⑥ Empty 口径）。
 * @property reach 取阅可达归一值，按判据③折算并钳到 [0, 1]。
 * @property crowded 卷轴数严格大于 300 时判为拥挤（判据④）。
 */
data class TablinumState(
    val spec: TablinumSpec,
    val reach: Float,
    val crowded: Boolean,
)

/** 事件封闭集合：书房侧发动作，层数 / 卷轴数规则收口在 [ReadingtablinumHost]。 */
sealed interface ReadingtablinumEvent {

    /** 设架阁层数；越界钳到 [1, 6]，连续同层同卷幂等（判据①⑤）。 */
    data class SetTiers(val n: Int) : ReadingtablinumEvent

    /** 设卷轴数；越界钳到 [10, 400]，连续同卷同层幂等（判据②⑤）。 */
    data class SetScrolls(val n: Int) : ReadingtablinumEvent

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : ReadingtablinumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥挤 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingtablinumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或卷轴数越界被钳回区间。 */
    CLAMPED,

    /** 卷轴数 > 300，判为拥挤。 */
    CROWDED,

    /** 连续同层同卷，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包两字段恒为 Int，当前预留不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crowded）/ Empty（未设层数）/ Failed。 */
enum class ReadingtablinumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
