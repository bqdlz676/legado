package io.legado.app.core.host.inkvine

/**
 * 墨藤纯数据模型（为什么这样做：把藤蔓圈数与墨干度归一后的生气、枯断判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨藤规格（不可变，外部只读）。
 *
 * @property tendrilTurns 藤蔓圈数，钳到 [2, 10]（判据①）。
 * @property inkDryness 墨干度，钳到 [0, 1]（判据②）。
 */
data class VineSpec(
    val tendrilTurns: Int,
    val inkDryness: Float,
)

/**
 * 墨藤状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨藤规格；未设圈数时圈数取下限、干度取下限（判据⑥ Empty）。
 * @property vitality 生气归一值，钳到 [0, 1]（判据③）。
 * @property brittle 是否枯断；生气 < 0.3 为 true（判据④）。
 */
data class VineState(
    val spec: VineSpec,
    val vitality: Float,
    val brittle: Boolean,
)

/** 事件封闭集合：排版侧发动作，墨藤规则收口在 [InkvineHost]。 */
sealed interface InkvineEvent {

    /** 设藤蔓圈数；越界钳到 [2, 10]，同圈同干幂等（判据①⑤）。 */
    data class SetTurns(val n: Int) : InkvineEvent

    /** 设墨干度；越界钳到 [0, 1]，同圈同干幂等（判据②⑤）。 */
    data class SetDryness(val d: Float) : InkvineEvent

    /** 复位到无圈数态；累计统计不清零。 */
    data object Reset : InkvineEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 枯断 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class VineMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈数或干度越界被钳回。 */
    CLAMPED,

    /** 生气低于阈值，墨藤枯断。 */
    BRITTLE,

    /** 连续同圈同干，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / brittle）/ Empty（未设圈数）/ Failed。 */
enum class VineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
