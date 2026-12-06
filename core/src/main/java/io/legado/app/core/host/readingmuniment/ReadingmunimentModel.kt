package io.legado.app.core.host.readingmuniment

/**
 * 阅读契券库纯数据模型（为什么这样做：把契箱数与保险等级归一后的防护严密、锈蚀判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 契券库规格（不可变，外部只读）。
 *
 * @property chestCount 契箱数，钳到 [1, 80]（判据①）。
 * @property securityGrade 保险等级，钳到 [0, 5]（判据②）。
 */
data class MunimentSpec(
    val chestCount: Int,
    val securityGrade: Int,
)

/**
 * 契券库状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设契箱时契箱取下限、等级取下限（判据⑥ Empty）。
 * @property protection 防护严密归一值，钳到 [0, 1]（判据③）。
 * @property corroded 是否锈蚀；等级 ≤ 1 且契箱 > 40 为 true（判据④）。
 */
data class MunimentState(
    val spec: MunimentSpec,
    val protection: Float,
    val corroded: Boolean,
)

/** 事件封闭集合：排版侧发动作，契券规则收口在 [ReadingmunimentHost]。 */
sealed interface ReadingmunimentEvent {

    /** 设契箱数；越界钳到 [1, 80]，同箱同级幂等（判据①⑤）。 */
    data class SetChests(val n: Int) : ReadingmunimentEvent

    /** 设保险等级；越界钳到 [0, 5]，同箱同级幂等（判据②⑤）。 */
    data class SetGrade(val g: Int) : ReadingmunimentEvent

    /** 复位到无契箱态；累计统计不清零。 */
    data object Reset : ReadingmunimentEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 锈蚀 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ReadingmunimentMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 契箱数或等级越界被钳回。 */
    CLAMPED,

    /** 低等级配大箱量触发锈蚀。 */
    CORRODED,

    /** 连续同箱同级，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / corroded）/ Empty（未设契箱）/ Failed。 */
enum class ReadingmunimentStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
