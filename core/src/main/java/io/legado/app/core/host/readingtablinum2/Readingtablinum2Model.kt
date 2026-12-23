package io.legado.app.core.host.readingtablinum2

/**
 * 阅览室书斋纯数据模型（为什么这样做：把架格档数与采光档折算成上架册数与温煦度的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有书房 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书斋规格（不可变，外部只读）。
 *
 * @property shelfSlots 架格档数，钳到 [1, 120]（判据①）。
 * @property lightLevel 采光档，钳到 [0, 1]（判据②）。
 */
data class TablinumSpec(
    val shelfSlots: Int,
    val lightLevel: Float,
)

/**
 * 书斋状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property volumes 当前上架册数，钳到 [0, 架格档数]，Place 封顶、Remove 落地 0（判据③）。
 * @property warmth 温煦度：随采光档快照回读，钳到 [0, 1]，不参与 Full 判定。
 */
data class TablinumState(
    val spec: TablinumSpec,
    val volumes: Int,
    val warmth: Float,
)

/** 事件封闭集合：书斋发动作，上架 / 下架 / 采光规则收口在 [Readingtablinum2Host]。 */
sealed interface TablinumEvent {

    /** 上架 n 册；volumes 封顶到架格档数；n ≤ 0 被拒（判据③）。 */
    data class Place(val n: Int) : TablinumEvent

    /** 下架 n 册；volumes 落地 0；n ≤ 0 被拒（判据③）。 */
    data class Remove(val n: Int) : TablinumEvent

    /** 设采光档；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetLight(val l: Float) : TablinumEvent

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : TablinumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 满架 / 同参幂等 / 非正册数拒入 / 非有限输入进 INVALID。 */
enum class TablinumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 采光档越界被钳回区间，或上架触顶被钳到档数。 */
    CLAMPED,

    /** 册数达到架格档数，判为满架。 */
    FULL,

    /** 连续同采光档，状态未改。 */
    IDEMPOTENT,

    /** 册数 n ≤ 0 的上架 / 下架被挡回。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Bare（空架）/ Filling（上架未满）/ Full（满架）/ Shut（已复位）。 */
enum class TablinumStage {
    Bare,
    Filling,
    Full,
    Shut,
}
