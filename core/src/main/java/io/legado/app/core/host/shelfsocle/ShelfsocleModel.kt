package io.legado.app.core.host.shelfsocle

/**
 * 书架底座线脚纯数据模型（为什么这样做：把线脚高与凸出量折算成稳重视感与是否绊脚的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 线脚规格（不可变，外部只读）。
 *
 * @property mouldingHeightMm 线脚高（毫米），钳到 [0, 180]，越界计 clamped（判据①）。
 * @property projectionMm 凸出量（毫米），钳到 [0, 60]，越界计 clamped（判据②）。
 */
data class SocleSpec(
    val mouldingHeightMm: Float,
    val projectionMm: Float,
)

/**
 * 线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前线脚规格；未设线脚高时高与凸出量恒 0（判据⑥ Empty 口径）。
 * @property presence 稳重视感 = min(1, 线脚高/180 × 0.7 + 凸出量/60 × 0.3)，钳到 [0, 1]（判据③）。
 * @property tripHazard 凸出量 > 40mm 时为 true，计 tripHazard（判据④）。
 */
data class SocleState(
    val spec: SocleSpec,
    val presence: Float,
    val tripHazard: Boolean,
)

/** 事件封闭集合：排版侧发动作，线脚高 / 凸出量钳制与绊脚判定规则收口在 [ShelfsocleHost]。 */
sealed interface ShelfsocleEvent {

    /** 设线脚高（毫米）；越界钳到 [0, 180]，连续同高同凸出幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ShelfsocleEvent

    /** 设凸出量（毫米）；越界钳到 [0, 60]，连续同高同凸出幂等（判据②⑤）。 */
    data class SetProjection(val p: Float) : ShelfsocleEvent

    /** 复位到未设线脚高态；累计统计不清零。 */
    data object Reset : ShelfsocleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 绊脚 / 重复幂等 / 空态或 Failed 拒入 / 非有限输入进 Failed。 */
enum class ShelfsocleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 线脚高或凸出量越界被钳回区间。 */
    CLAMPED,

    /** 凸出量超闸门，底座线脚绊脚。 */
    TRIPHAZARD,

    /** 连续同高同凸出，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tripHazard）/ Empty（未设线脚高）/ Failed。 */
enum class ShelfsocleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
