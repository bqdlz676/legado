package io.legado.app.core.host.readingcrypta

/**
 * 阅读地窖纯数据模型（为什么这样做：把拱跨与柱距折算成静读幽深度与是否渗水的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 地窖规格（不可变，外部只读）。
 *
 * @property vaultSpanMm 拱跨（毫米），钳到 [1200, 8000]（判据①）。
 * @property columnPitchMm 柱距（毫米），钳到 [800, 6000]（判据②）。
 */
data class CryptaSpec(
    val vaultSpanMm: Int,
    val columnPitchMm: Int,
)

/**
 * 地窖状态快照（不可变，外部只读）。
 *
 * @property spec 当前地窖规格；未设拱跨时拱跨恒下限、柱距恒下限（判据⑥ Empty 口径）。
 * @property seclusion 静读幽深度，钳到 [0, 1]（判据③）。
 * @property seepage 柱距 > 5000mm 判为渗水（判据④）。
 */
data class CryptaState(
    val spec: CryptaSpec,
    val seclusion: Float,
    val seepage: Boolean,
)

/** 事件封闭集合：地窖发动作，拱跨 / 柱距规则收口在 [ReadingcryptaHost]。 */
sealed interface ReadingcryptaEvent {

    /** 设拱跨；越界钳到 [1200, 8000]，连续同拱跨同柱距幂等（判据①⑤）。 */
    data class SetSpan(val n: Int) : ReadingcryptaEvent

    /** 设柱距；越界钳到 [800, 6000]，连续同柱距同拱跨幂等（判据②⑤）。 */
    data class SetPitch(val n: Int) : ReadingcryptaEvent

    /** 复位到未设拱跨态；累计统计不清零。 */
    data object Reset : ReadingcryptaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 渗水 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcryptaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 拱跨或柱距越界被钳回区间。 */
    CLAMPED,

    /** 柱距 > 5000mm，判为渗水。 */
    SEEPAGE,

    /** 连续同拱跨同柱距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / seepage）/ Empty（未设拱跨）/ Failed。 */
enum class ReadingcryptaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
