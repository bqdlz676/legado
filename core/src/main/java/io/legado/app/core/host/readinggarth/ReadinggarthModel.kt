package io.legado.app.core.host.readinggarth

/**
 * 阅读庭院纯数据模型（为什么这样做：把庭院围合比与树荫盖度折算成围静度与是否暴露的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 庭院规格（不可变，外部只读）。
 *
 * @property enclosureRatio 围合比，钳到 [0, 1]，0 为敞开、1 为全围合（判据①）。
 * @property canopyCover 树荫盖度，钳到 [0, 1]（判据②）。
 */
data class GarthSpec(
    val enclosureRatio: Float,
    val canopyCover: Float,
)

/**
 * 庭院状态快照（不可变，外部只读）。
 *
 * @property spec 当前庭院规格；未设围合比时围合比恒 0、盖度 0（判据⑥ Empty 口径）。
 * @property calm 围静度，按判据③折算并钳到 [0, 1]。
 * @property exposed 围静度 < 0.3 判为暴露（判据④）。
 */
data class GarthState(
    val spec: GarthSpec,
    val calm: Float,
    val exposed: Boolean,
)

/** 事件封闭集合：阅读庭院发动作，围合比 / 盖度规则收口在 [ReadinggarthHost]。 */
sealed interface ReadinggarthEvent {

    /** 设围合比；越界钳到 [0, 1]，连续同围合同盖度幂等（判据①⑤）。 */
    data class SetEnclosure(val e: Float) : ReadinggarthEvent

    /** 设树荫盖度；越界钳到 [0, 1]，连续同盖度同围合幂等（判据②⑤）。 */
    data class SetCanopy(val c: Float) : ReadinggarthEvent

    /** 复位到未设围合比态；累计统计不清零。 */
    data object Reset : ReadinggarthEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 暴露 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinggarthMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 围合比或盖度越界被钳回。 */
    CLAMPED,

    /** 围静度低于阈值，判为暴露。 */
    EXPOSED,

    /** 连续同围合同盖度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / exposed）/ Empty（未设围合比）/ Failed。 */
enum class ReadinggarthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
