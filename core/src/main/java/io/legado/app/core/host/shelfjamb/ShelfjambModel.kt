package io.legado.app.core.host.shelfjamb

/**
 * 书架侧柱纯数据模型（为什么这样做：把柱宽与嵌入深折算成承重冗余度与是否偏薄的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 侧柱规格（不可变，外部只读）。
 *
 * @property jambWidthMm 柱宽（mm），钳到 [40, 160]（判据①）。
 * @property embedDepthMm 嵌入深（mm），钳到 [20, 120]（判据②）。
 */
data class JambSpec(
    val jambWidthMm: Float,
    val embedDepthMm: Float,
)

/**
 * 侧柱状态快照（不可变，外部只读）。
 *
 * @property spec 当前侧柱规格；未设柱宽时柱宽恒 0、嵌入深恒 0（判据⑥ Empty 口径）。
 * @property redundancy 承重冗余度，钳到 [0, 1]（判据③）。
 * @property brittle 柱宽 < 60mm 判为偏薄（判据④）。
 */
data class JambState(
    val spec: JambSpec,
    val redundancy: Float,
    val brittle: Boolean,
)

/** 事件封闭集合：侧柱发动作，柱宽 / 嵌入深规则收口在 [ShelfjambHost]。 */
sealed interface ShelfjambEvent {

    /** 设柱宽；越界钳到 [40, 160]，连续同宽同深幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : ShelfjambEvent

    /** 设嵌入深；越界钳到 [20, 120]，连续同深同宽幂等（判据②⑤）。 */
    data class SetDepth(val d: Float) : ShelfjambEvent

    /** 复位到未设柱宽态；累计统计不清零。 */
    data object Reset : ShelfjambEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 偏薄 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfjambMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱宽或嵌入深越界被钳回区间。 */
    CLAMPED,

    /** 柱宽 < 60mm，判为偏薄。 */
    BRITTLE,

    /** 连续同宽同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / brittle）/ Empty（未设柱宽）/ Failed。 */
enum class ShelfjambStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
