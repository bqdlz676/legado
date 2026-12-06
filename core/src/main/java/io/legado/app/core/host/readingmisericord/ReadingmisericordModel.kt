package io.legado.app.core.host.readingmisericord

/**
 * 怜座（misericord）纯数据模型（为什么这样做：把翻座宽度与倚靠角折算成久坐耐受与是否麻木的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 怜座规格（不可变，外部只读）。
 *
 * @property seatWidthMm 翻座宽度（毫米），钳到 [120, 520]（判据①）。
 * @property reclineDeg 倚靠角（度），钳到 [0, 45]（判据②）。
 */
data class MisericordSpec(
    val seatWidthMm: Float,
    val reclineDeg: Int,
)

/**
 * 怜座状态快照（不可变，外部只读）。
 *
 * @property spec 当前怜座规格；未设座宽时座宽恒 120、倚靠角恒 0（判据⑥ Empty 口径）。
 * @property endurance 久坐耐受，按判据③折算并钳到 [0, 1]。
 * @property numbed 座宽 < 200mm 判为麻木（判据④）。
 */
data class MisericordState(
    val spec: MisericordSpec,
    val endurance: Float,
    val numbed: Boolean,
)

/** 事件封闭集合：怜座发动作，座宽 / 倚靠角规则收口在 [ReadingmisericordHost]。 */
sealed interface ReadingmisericordEvent {

    /** 设翻座宽度（毫米）；越界钳到 [120, 520]，连续同参幂等（判据①⑤）。 */
    data class SetWidth(val v: Float) : ReadingmisericordEvent

    /** 设倚靠角（度）；越界钳到 [0, 45]，连续同参幂等（判据②⑤）。 */
    data class SetRecline(val n: Int) : ReadingmisericordEvent

    /** 复位到未设座宽态；累计统计不清零。 */
    data object Reset : ReadingmisericordEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 麻木 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingmisericordMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座宽或倚靠角越界被钳回区间。 */
    CLAMPED,

    /** 座宽 < 200mm，判为麻木。 */
    NUMBED,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / numbed）/ Empty（未设座宽）/ Failed。 */
enum class ReadingmisericordStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
