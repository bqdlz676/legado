package io.legado.app.core.host.readingcrypt

/**
 * 阅读地窖书库纯数据模型（为什么这样做：把窖深与藏书密度折算成阴凉度与是否回潮的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有书库 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 地窖书库规格（不可变，外部只读）。
 *
 * @property cellarDepthM 窖深（米），钳到 [1, 12]（判据①）。
 * @property bookDensity 藏书密度（册 / 空间），钳到 [0, 1]（判据②）。
 */
data class CryptSpec(
    val cellarDepthM: Float,
    val bookDensity: Float,
)

/**
 * 地窖书库状态快照（不可变，外部只读）。
 *
 * @property spec 当前书库规格；未设窖深时窖深恒下限 1、密度恒下限 0（判据⑥ Empty 口径）。
 * @property coolness 阴凉度，按判据③折算并钳到 [0, 1]。
 * @property damp 窖深 > 8 且密度 > 0.8 判为回潮（判据④）。
 */
data class CryptState(
    val spec: CryptSpec,
    val coolness: Float,
    val damp: Boolean,
)

/** 事件封闭集合：地窖书库发动作，窖深 / 密度规则收口在 [ReadingcryptHost]。 */
sealed interface ReadingcryptEvent {

    /** 设窖深（米）；越界钳到 [1, 12]，连续同深同密度幂等（判据①⑤）。 */
    data class SetDepth(val d: Float) : ReadingcryptEvent

    /** 设藏书密度；越界钳到 [0, 1]，连续同比同深幂等（判据②⑤）。 */
    data class SetDensity(val v: Float) : ReadingcryptEvent

    /** 复位到未设窖深态；累计统计不清零。 */
    data object Reset : ReadingcryptEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 回潮 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcryptMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 窖深或藏书密度越界被钳回区间。 */
    CLAMPED,

    /** 窖深 > 8 且密度 > 0.8，判为回潮。 */
    DAMP,

    /** 连续同深同密度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / damp）/ Empty（未设窖深）/ Failed。 */
enum class ReadingcryptStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
