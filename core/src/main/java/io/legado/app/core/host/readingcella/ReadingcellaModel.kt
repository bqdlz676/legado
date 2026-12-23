package io.legado.app.core.host.readingcella

/**
 * 阅读内室纯数据模型（为什么这样做：把墙厚与神龛数折算成专注隔离与是否回音的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读内室规格（不可变，外部只读）。
 *
 * @property wallThicknessMm 墙厚（毫米），钳到 [200, 2000]（判据①）。
 * @property nicheCount 神龛数，钳到 [0, 6]（判据②）。
 */
data class CellaSpec(
    val wallThicknessMm: Int,
    val nicheCount: Int,
)

/**
 * 阅读内室状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设墙厚时墙厚恒取下限、神龛恒 0（判据⑥ Empty 口径）。
 * @property seclusion 专注隔离归一值，按判据③折算并钳到 [0, 1]。
 * @property echoing 神龛数 > 4 时判为回音（判据④）。
 */
data class CellaState(
    val spec: CellaSpec,
    val seclusion: Float,
    val echoing: Boolean,
)

/** 事件封闭集合：阅读内室发动作，墙厚 / 神龛规则收口在 [ReadingcellaHost]。 */
sealed interface ReadingcellaEvent {

    /** 设墙厚（毫米）；越界钳到 [200, 2000]，连续同墙同龛幂等（判据①⑤）。 */
    data class SetWall(val n: Int) : ReadingcellaEvent

    /** 设神龛数；越界钳到 [0, 6]，连续同龛同墙幂等（判据②⑤）。 */
    data class SetNiches(val n: Int) : ReadingcellaEvent

    /** 复位到未设墙厚态；累计统计不清零。 */
    data object Reset : ReadingcellaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 回音 / 同参幂等 / 空态拒入 / 预留非法收口。 */
enum class ReadingcellaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 墙厚或神龛数越界被钳回区间。 */
    CLAMPED,

    /** 神龛数 > 4，判为回音。 */
    ECHOING,

    /** 连续同墙同龛，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 预留：非有限输入进 Failed（本包输入恒 Int，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / echoing）/ Empty（未设墙厚）/ Failed。 */
enum class ReadingcellaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
