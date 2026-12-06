package io.legado.app.core.host.readingcryptoporticus

/**
 * 阅读地下廊（cryptoporticus）纯数据模型（为什么这样做：把廊长与天窗数折算成阴凉静读与是否潮湿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 地下廊规格（不可变，外部只读）。
 *
 * @property corridorLengthM 廊长（米），钳到 [10, 200]（判据①）。
 * @property skylightCount 天窗数，钳到 [0, 20]（判据②）。
 */
data class CryptoporticusSpec(
    val corridorLengthM: Int,
    val skylightCount: Int,
)

/**
 * 地下廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设廊长时廊长恒下限 10、天窗数恒下限 0（判据⑥ Empty 口径）。
 * @property coolness 阴凉静读归一值，按判据③折算并钳到 [0, 1]。
 * @property damp 天窗数 < 2 时判为潮湿（判据④）。
 */
data class CryptoporticusState(
    val spec: CryptoporticusSpec,
    val coolness: Float,
    val damp: Boolean,
)

/** 事件封闭集合：地下廊发动作，廊长 / 天窗规则收口在 [ReadingcryptoporticusHost]。 */
sealed interface ReadingcryptoporticusEvent {

    /** 设廊长（米）；越界钳到 [10, 200]，连续同长同窗幂等（判据①⑤）。 */
    data class SetLength(val n: Int) : ReadingcryptoporticusEvent

    /** 设天窗数；越界钳到 [0, 20]，连续同窗同长幂等（判据②⑤）。 */
    data class SetSkylights(val n: Int) : ReadingcryptoporticusEvent

    /** 复位到未设廊长态；累计统计不清零。 */
    data object Reset : ReadingcryptoporticusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 潮湿 / 同参幂等 / 空态拒入 / 预留非有限输入进 Failed。 */
enum class ReadingcryptoporticusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊长或天窗数越界被钳回区间。 */
    CLAMPED,

    /** 天窗数 < 2，判为潮湿。 */
    DAMP,

    /** 连续同长同窗，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / damp）/ Empty（未设廊长）/ Failed。 */
enum class ReadingcryptoporticusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
