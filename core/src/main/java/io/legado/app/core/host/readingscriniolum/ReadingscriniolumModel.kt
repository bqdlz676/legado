package io.legado.app.core.host.readingscriniolum

/**
 * 卷册小架（scriniolum）纯数据模型（为什么这样做：把层数、积尘与折算出的整洁度 /
 * 是否霉味收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 卷册小架规格（不可变，外部只读）。
 *
 * @property shelves 层数，钳到 [1, 10]，越界计 clamped（判据①）。
 * @property dust 积尘（0–100），钳到 [0, 100]，越界计 clamped（判据②）。
 */
data class ScriniolumSpec(
    val shelves: Int,
    val dust: Int,
)

/**
 * 卷册小架状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property order 整洁度 = 层数/10×0.4 + (100 − 积尘)/100×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property musty 是否霉味；积尘 > 60 时 musty=true，计 musty（判据④）。
 */
data class ScriniolumState(
    val spec: ScriniolumSpec,
    val order: Float,
    val musty: Boolean,
)

/** 事件封闭集合：小架侧发动作，钳制、霉味与幂等校验规则收口在 [ReadingscriniolumHost]。 */
sealed interface ReadingscriniolumEvent {

    /** 设层数；钳到 [1, 10]，越界计 clamped（判据①）。 */
    data class SetShelves(val n: Int) : ReadingscriniolumEvent

    /** 设积尘；钳到 [0, 100]，越界计 clamped（判据②）。 */
    data class SetDust(val v: Int) : ReadingscriniolumEvent

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : ReadingscriniolumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 霉味 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingscriniolumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或积尘越界被钳回区间。 */
    CLAMPED,

    /** 积尘 > 60，架上沾霉味。 */
    MUSTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设层数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，留口不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / musty）/ Empty（未设层数）/ Failed。 */
enum class ReadingscriniolumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
