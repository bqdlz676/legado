package io.legado.app.core.host.readingbibliotheca2

/**
 * 阅览室藏书阁纯数据模型（为什么这样做：把架位容量与目录深度折算成架上充盈度与可达览度的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 藏书阁规格（不可变，外部只读）。
 *
 * @property shelfCap 架位容量（册），钳到 [1, 500]（判据①）。
 * @property catalogDepth 目录深度归一值，钳到 [0, 1]（判据②）。
 */
data class BibliothecaSpec(
    val shelfCap: Int,
    val catalogDepth: Float,
)

/**
 * 藏书阁状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property shelved 当前在架册数，恒落在 [0, shelfCap]（判据③）。
 * @property reach 可达览度，按架上充盈度与目录深度折算并钳到 [0, 1]。
 */
data class BibliothecaState(
    val spec: BibliothecaSpec,
    val shelved: Int,
    val reach: Float,
)

/** 事件封闭集合：藏书阁发动作，上架 / 下架 / 编目规则收口在 [Readingbibliotheca2Host]。 */
sealed interface Readingbibliotheca2Event {

    /** 上架 n 册；n 负值按 0 处理，在架册数封顶 shelfCap（判据③）。 */
    data class Shelve(val n: Int) : Readingbibliotheca2Event

    /** 下架 n 册；n 负值按 0 处理，在架册数落地 0（判据③）。 */
    data class Withdraw(val n: Int) : Readingbibliotheca2Event

    /** 设目录深度；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class Catalog(val d: Float) : Readingbibliotheca2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Readingbibliotheca2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 满架 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class BibliothecaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 目录深度越界被钳回区间。 */
    CLAMPED,

    /** 在架册数达到容量，判为满架。 */
    FULL,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Empty（空架）/ Shelving（在架未满）/ Full（满架）/ Sealed（已复位）。 */
enum class BibliothecaStage {
    Empty,
    Shelving,
    Full,
    Sealed,
}
