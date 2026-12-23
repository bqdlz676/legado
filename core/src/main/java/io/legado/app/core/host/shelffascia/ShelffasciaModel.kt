package io.legado.app.core.host.shelffascia

/**
 * 束带线脚纯数据模型（为什么这样做：把带高与出挑量折算成横向拉伸感与是否收头断裂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 束带线脚规格（不可变，外部只读）。
 *
 * @property bandHeightMm 带高（毫米），钳到 [6, 120]（判据①）。
 * @property projectionMm 出挑量（毫米），钳到 [2, 50]（判据②）。
 */
data class FasciaSpec(
    val bandHeightMm: Float,
    val projectionMm: Float,
)

/**
 * 束带线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前线脚规格；未设带高时带高恒 6mm、出挑恒 2mm（判据⑥ Empty 口径）。
 * @property stretch 横向拉伸感归一值，按判据③折算并钳到 [0, 1]。
 * @property cutShort 出挑量严格大于带高时判为收头断裂（判据④）。
 */
data class FasciaState(
    val spec: FasciaSpec,
    val stretch: Float,
    val cutShort: Boolean,
)

/** 事件封闭集合：束带线脚侧发动作，带高 / 出挑规则收口在 [ShelffasciaHost]。 */
sealed interface ShelffasciaEvent {

    /** 设带高（毫米）；越界钳到 [6, 120]，连续同带高同出挑幂等（判据①⑤）。 */
    data class SetHeight(val v: Float) : ShelffasciaEvent

    /** 设出挑量（毫米）；越界钳到 [2, 50]，连续同出挑同带高幂等（判据②⑤）。 */
    data class SetProjection(val v: Float) : ShelffasciaEvent

    /** 复位到未设带高态；累计统计不清零。 */
    data object Reset : ShelffasciaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 收头断裂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelffasciaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 带高或出挑越界被钳回区间。 */
    CLAMPED,

    /** 出挑量 > 带高，判为收头断裂。 */
    CUTSHORT,

    /** 连续同带高同出挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cutShort）/ Empty（未设带高）/ Failed。 */
enum class ShelffasciaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
