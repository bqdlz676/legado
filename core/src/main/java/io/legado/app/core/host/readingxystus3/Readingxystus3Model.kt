package io.legado.app.core.host.readingxystus3

/**
 * 园径柱廊纯数据模型（为什么这样做：把花坛数、步道宽与折算出的游廊感 / 是否狭窄收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 园径规格（不可变，外部只读）。
 *
 * @property beds 花坛数，钳到 [1, 12]，越界计 clamped（判据①）。
 * @property walkMm 步道宽 mm，钳到 [800, 3200]，越界计 clamped（判据②）。
 */
data class Xystus3Spec(
    val beds: Int,
    val walkMm: Int,
)

/**
 * 园径状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property promenade 游廊感 = 花坛/12×0.4 + 步道/3200×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property narrow 是否狭窄；步道宽严格小于 1200mm 时 narrow=true，计 narrow（判据④）。
 */
data class Xystus3State(
    val spec: Xystus3Spec,
    val promenade: Float,
    val narrow: Boolean,
)

/** 事件封闭集合：园径侧发动作，钳制、狭窄与幂等校验规则收口在 [ReadingXystus3Host]。 */
sealed interface Readingxystus3Event {

    /** 设花坛数；钳到 [1, 12]，越界计 clamped（判据①）。 */
    data class SetBeds(val n: Int) : Readingxystus3Event

    /** 设步道宽 mm；钳到 [800, 3200]，未设花坛前被拒（判据②⑥）。 */
    data class SetWalk(val mm: Int) : Readingxystus3Event

    /** 复位到未设花坛态；累计统计不清零。 */
    data object Reset : Readingxystus3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 狭窄 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingxystus3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 花坛数或步道宽越界被钳回区间。 */
    CLAMPED,

    /** 步道宽 < 1200mm，游廊狭窄。 */
    NARROW,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设花坛 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包 Int 入参，契约保留不可达分支）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / narrow）/ Empty（未设花坛）/ Failed。 */
enum class Readingxystus3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
