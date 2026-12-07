package io.legado.app.core.host.readingbasilica2

/**
 * 巴西利卡（basilica）纯数据模型（为什么这样做：把殿身数、跨度与折算出的恢宏感 / 是否低矮收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 巴西利卡规格（不可变，外部只读）。
 *
 * @property naves 殿身数，钳到 [1, 5]，越界计 clamped（判据①）。
 * @property spanMm 跨度 mm，钳到 [6000, 24000]，越界计 clamped（判据②）。
 */
data class Basilica2Spec(
    val naves: Int,
    val spanMm: Int,
)

/**
 * 巴西利卡状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property grandeur 恢宏感 = 殿身/5×0.35 + 跨度/24000×0.65，取 min(1) 后钳到 [0,1]（判据③）。
 * @property squat 是否低矮；跨度严格小于 9000mm 时 squat=true，计 squat（判据④）。
 */
data class Basilica2State(
    val spec: Basilica2Spec,
    val grandeur: Float,
    val squat: Boolean,
)

/** 事件封闭集合：殿宇侧发动作，钳制、低矮与幂等校验规则收口在 [ReadingBasilica2Host]。 */
sealed interface Readingbasilica2Event {

    /** 设殿身数；钳到 [1, 5]，越界计 clamped（判据①）。 */
    data class SetNaves(val n: Int) : Readingbasilica2Event

    /** 设跨度 mm；钳到 [6000, 24000]，未设殿身前被拒（判据②⑥）。 */
    data class SetSpan(val mm: Int) : Readingbasilica2Event

    /** 复位到未设殿身态；累计统计不清零。 */
    data object Reset : Readingbasilica2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 低矮 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingbasilica2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 殿身数或跨度越界被钳回区间。 */
    CLAMPED,

    /** 跨度 < 9000mm，殿身低矮。 */
    SQUAT,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设殿身 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包 Int 入参，契约保留不可达分支）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / squat）/ Empty（未设殿身）/ Failed。 */
enum class Readingbasilica2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
