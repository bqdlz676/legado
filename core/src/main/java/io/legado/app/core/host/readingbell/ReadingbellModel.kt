package io.legado.app.core.host.readingbell

/**
 * 阅读铃纯数据模型（为什么这样做：把提醒间隔、静音态与敲铃时刻的折算收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 单铃规格（不可变，外部只读）。
 *
 * @property intervalMin 提醒间隔分钟，钳到 [5, 120]，越界计 clamped（判据①）。
 * @property muted 静音态；静音时 Ring 被拒计 rejected（判据②）。
 */
data class BellSpec(
    val intervalMin: Int,
    val muted: Boolean,
)

/**
 * 阅读铃状态快照（不可变，外部只读）。
 *
 * @property spec 当前铃规格。
 * @property rings 累计成功敲铃次数（判据③）。
 * @property nextAtMin 下一铃时刻（分钟）= rings × intervalMin，超 24×60 回绕（判据③）。
 */
data class BellState(
    val spec: BellSpec,
    val rings: Int,
    val nextAtMin: Int,
)

/** 事件封闭集合：阅读侧发动作，间隔钳制、敲铃与回绕规则收口在 [ReadingbellHost]。 */
sealed interface ReadingbellEvent {

    /** 设提醒间隔；钳到 [5, 120]，越界计 clamped；有铃次时按比例重算下一铃时刻（判据①④）。 */
    data class SetInterval(val minutes: Int) : ReadingbellEvent

    /** 设静音态；静音期间 Ring 被拒（判据②）。 */
    data class SetMuted(val muted: Boolean) : ReadingbellEvent

    /** 敲铃；成功后 rings+1 并折算下一铃时刻（判据③⑤）。 */
    data object Ring : ReadingbellEvent

    /** 复位到未设间隔态；累计统计不清零。 */
    data object Reset : ReadingbellEvent
}

/** 本包内收口标记：常规接受 / 间隔钳制 / 拒入 / 跨日回绕 / 间隔重映射 / 重复幂等。 */
enum class ReadingbellMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 间隔越界被钳回 [5, 120]。 */
    CLAMPED,

    /** 静音 / 未设间隔 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 下一铃时刻超过 24×60 分钟，按日回绕。 */
    WRAPPED,

    /** 间隔变化，下一铃时刻按比例重算。 */
    REMAPPED,

    /** 同一时刻重复敲铃，rings 未变，幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / wrapped / remapped）/ Empty（未设间隔）/ Failed。 */
enum class ReadingbellStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
