package io.legado.app.core.host.readingbibliotheca

/**
 * 阅读书库纯数据模型（为什么这样做：把廊架总长与目录册数折算成索书效率与是否混乱的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读书库规格（不可变，外部只读）。
 *
 * @property shelfRunM 廊架总长（米），钳到 [10, 300]（判据①）。
 * @property catalogVolumeCount 目录册数，钳到 [100, 20000]（判据②）。
 */
data class BibliothecaSpec(
    val shelfRunM: Int,
    val catalogVolumeCount: Int,
)

/**
 * 阅读书库状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设廊架时廊架恒取下限、册数恒取下限（判据⑥ Empty 口径）。
 * @property efficiency 索书效率归一值，按判据③折算并钳到 [0, 1]。
 * @property disordered 目录册数 > 15000 时判为混乱（判据④）。
 */
data class BibliothecaState(
    val spec: BibliothecaSpec,
    val efficiency: Float,
    val disordered: Boolean,
)

/** 事件封闭集合：阅读书库发动作，廊架 / 册数规则收口在 [ReadingbibliothecaHost]。 */
sealed interface ReadingbibliothecaEvent {

    /** 设廊架总长（米）；越界钳到 [10, 300]，连续同架同册幂等（判据①⑤）。 */
    data class SetRun(val n: Int) : ReadingbibliothecaEvent

    /** 设目录册数；越界钳到 [100, 20000]，连续同册同架幂等（判据②⑤）。 */
    data class SetVolumes(val n: Int) : ReadingbibliothecaEvent

    /** 复位到未设廊架态；累计统计不清零。 */
    data object Reset : ReadingbibliothecaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 混乱 / 同参幂等 / 空态拒入 / 预留非法收口。 */
enum class ReadingbibliothecaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊架总长或册数越界被钳回区间。 */
    CLAMPED,

    /** 目录册数 > 15000，判为混乱。 */
    DISORDERED,

    /** 连续同架同册，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 预留：非有限输入进 Failed（本包输入恒 Int，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / disordered）/ Empty（未设廊架）/ Failed。 */
enum class ReadingbibliothecaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
