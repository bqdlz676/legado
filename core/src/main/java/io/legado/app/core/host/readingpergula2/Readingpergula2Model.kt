package io.legado.app.core.host.readingpergula2

/**
 * 凉棚（pergula）纯数据模型（为什么这样做：把间数与帆布覆盖率折算的遮阴度 / 是否下坠收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 *
 * 注：旧 `readingpergula` 包已被历史契约占用，本包类型名一律带 2 后缀，并存不合并。
 */

/**
 * 凉棚规格（不可变，外部只读）。
 *
 * @property bays 间数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property canvasPct 帆布覆盖率（百分比），钳到 [0, 100]，越界计 clamped（判据②）。
 */
data class Pergula2Spec(
    val bays: Int,
    val canvasPct: Int,
)

/**
 * 凉棚状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property shade 遮阴度 = 帆布/100×0.7 + 间数/8×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property sagging 是否下坠；间数 > 6 时 sagging=true，计 sagging（判据④）。
 */
data class Pergula2State(
    val spec: Pergula2Spec,
    val shade: Float,
    val sagging: Boolean,
)

/** 事件封闭集合：凉棚侧发动作，钳制、下坠与幂等校验规则收口在 [Readingpergula2Host]。 */
sealed interface Readingpergula2Event {

    /** 设间数；钳到 [1, 8]，越界计 clamped（判据①）。 */
    data class SetBays(val n: Int) : Readingpergula2Event

    /** 设帆布覆盖率（百分比）；钳到 [0, 100]，越界计 clamped（判据②）。 */
    data class SetCanvas(val pct: Int) : Readingpergula2Event

    /** 复位到未设间数态；累计统计不清零。 */
    data object Reset : Readingpergula2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 下坠 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingpergula2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 间数或覆盖率越界被钳回区间。 */
    CLAMPED,

    /** 间数 > 6，凉棚下坠。 */
    SAGGING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设间数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sagging）/ Empty（未设间数）/ Failed。 */
enum class Readingpergula2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
