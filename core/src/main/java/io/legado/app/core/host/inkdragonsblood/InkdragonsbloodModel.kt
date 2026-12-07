package io.legado.app.core.host.inkdragonsblood

/**
 * 龙血竭（dragon's blood）纯数据模型（为什么这样做：把树脂纯度、研乳细度与折算出的
 * 殷红稠度 / 是否结粒收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 龙血竭规格（不可变，外部只读）。
 *
 * @property resinPurity 树脂纯度，钳到 [0, 1]，越界计 clamped（判据①）。
 * @property grinding 研乳细度，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class DragonsbloodSpec(
    val resinPurity: Float,
    val grinding: Float,
)

/**
 * 龙血竭状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property crimson 殷红稠度 = min(1f, resinPurity × 0.8f + grinding × 0.2f)，钳到 [0, 1]（判据③）。
 * @property grainy 是否结粒；研乳细度 < 0.2f 判结粒，计 grainy（判据④）。
 */
data class DragonsbloodState(
    val spec: DragonsbloodSpec,
    val crimson: Float,
    val grainy: Boolean,
)

/** 事件封闭集合：血竭侧发动作，钳制、结粒与幂等规则收口在 [InkdragonsbloodHost]。 */
sealed interface InkdragonsbloodEvent {

    /** 设树脂纯度；钳到 [0, 1]，越界计 clamped（判据①）。 */
    data class SetResin(val v: Float) : InkdragonsbloodEvent

    /** 设研乳细度；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetGrind(val v: Float) : InkdragonsbloodEvent

    /** 复位到未设树脂态；累计统计不清零。 */
    data object Reset : InkdragonsbloodEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 研乳不足结粒 / 被拒 / 非法输入。 */
enum class InkdragonsbloodMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 树脂纯度或研乳细度越界被钳回区间。 */
    CLAMPED,

    /** 研乳细度 < 0.2f，血竭结粒不匀。 */
    GRAINY,

    /** 未设树脂 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / grainy）/ Empty（未设树脂）/ Failed。 */
enum class InkdragonsbloodStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
