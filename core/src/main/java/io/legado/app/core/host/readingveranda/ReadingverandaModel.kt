package io.legado.app.core.host.readingveranda

/**
 * 阅读游廊纯数据模型（为什么这样做：把廊深与栏杆高收口成不可变快照，挡风度折算与避风
 * 判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 阅读游廊规格（不可变，外部只读）。
 *
 * @property verandaDepthDp 廊深（dp），钳到 [400,1600]，越界计 clamped（判据①）。
 * @property railHeightDp 栏杆高（dp），钳到 [80,400]，越界计 clamped（判据②）。
 */
data class VerandaSpec(
    val verandaDepthDp: Float,
    val railHeightDp: Float,
)

/**
 * 阅读游廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前廊深与栏杆高；未设廊深时为 Empty（判据⑥）。
 * @property breezeBlock 挡风度 = min(1, 栏杆高 / 廊深 × 1.2)，钳到 [0,1]（判据③）。
 * @property sheltered 是否足以避风；breezeBlock > 0.6 时为 true（判据④）。
 */
data class VerandaState(
    val spec: VerandaSpec,
    val breezeBlock: Float,
    val sheltered: Boolean,
)

/** 事件封闭集合：设廊深 / 设栏杆高 / 复位；钳制、避风与幂等规则收口在 [ReadingverandaHost]。 */
sealed interface ReadingverandaEvent {

    /** 设廊深（dp）；越界钳到 [400,1600]，计 clamped（判据①）。 */
    data class SetDepth(val d: Float) : ReadingverandaEvent

    /** 设栏杆高（dp）；越界钳到 [80,400]，计 clamped（判据②）。 */
    data class SetRail(val h: Float) : ReadingverandaEvent

    /** 复位到未设廊深态；累计统计不清零。 */
    data object Reset : ReadingverandaEvent
}

/** 本包内收口标记：常规接受 / 廊深或栏杆高钳制 / 避风触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingverandaMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊深或栏杆高越界被钳回。 */
    CLAMPED,

    /** 触发避风判定（breezeBlock > 0.6）。 */
    SHELTERED,

    /** 连续相同 (verandaDepthDp, railHeightDp)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / sheltered）/ Empty（未设廊深）/ Failed。 */
enum class ReadingverandaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
