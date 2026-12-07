package io.legado.app.core.host.readingbasilica3

/**
 * 巴西利卡（basilica）纯数据模型（为什么这样做：把后殿数、中殿宽与折算出的行进感 / 是否低矮收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 巴西利卡规格（不可变，外部只读）。
 *
 * @property apses 后殿数，钳到 [0, 3]，越界计 clamped（判据①）。
 * @property naveMm 中殿宽（毫米），钳到 [8000, 26000]，越界计 clamped（判据②）。
 */
data class Basilica3Spec(
    val apses: Int,
    val naveMm: Int,
)

/**
 * 巴西利卡状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property processional 行进感 = 后殿/3×0.3 + 中殿宽/26000×0.7，取 min(1) 后钳到 [0,1]（判据③）。
 * @property low 是否低矮；中殿宽严格小于 11000mm 时 low=true，计 low（判据④）。
 */
data class Basilica3State(
    val spec: Basilica3Spec,
    val processional: Float,
    val low: Boolean,
)

/** 事件封闭集合：殿宇侧发动作，钳制、低矮与幂等校验规则收口在 [ReadingBasilica3Host]。 */
sealed interface Readingbasilica3Event {

    /** 设后殿数；钳到 [0, 3]，越界计 clamped（判据①）。 */
    data class SetApses(val n: Int) : Readingbasilica3Event

    /** 设中殿宽 mm；钳到 [8000, 26000]，未设后殿数前被拒（判据②⑥）。 */
    data class SetNave(val mm: Int) : Readingbasilica3Event

    /** 复位到未设后殿数态；累计统计不清零。 */
    data object Reset : Readingbasilica3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 低矮 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingBasilica3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 后殿数或中殿宽越界被钳回区间。 */
    CLAMPED,

    /** 中殿宽 < 11000mm，殿身低矮。 */
    LOW,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设后殿数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此标记仅为枚举收口保留，不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / low）/ Empty（未设后殿数）/ Failed。 */
enum class ReadingBasilica3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
