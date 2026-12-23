package io.legado.app.core.host.ribbonblank3

/**
 * 绸带空态纯数据模型（为什么这样做：把深度为零、页厚非法、开口为零三种空态的文案键、建议与原因码
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/** 空态类别：正常 / 夹入深度为零 / 页厚非法 / 夹子开口为零。 */
enum class Blank3Kind {
    /** 深度、页厚、开口均合法且非零，非空态。 */
    None,

    /** 夹入深度为零，书签尚未入书。 */
    DepthZero,

    /** 页厚读数非正，无法估算夹持。 */
    ThicknessIllegal,

    /** 夹子开口为零，夹口尚未松开。 */
    OpeningZero,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 空态类别（判据①）。
 * @property copyKey 文案键，交壳层做本地化取值（判据①）。
 * @property suggestion 建议文案，交壳层给出下一步引导（判据②）。
 * @property reasonCode 原因码：0 正常 / 1 深度为零 / 2 页厚非法 / 3 开口为零（判据③）。
 * @property depth 归一后的夹入深度。
 * @property thickness 归一后的页厚。
 * @property opening 归一后的夹子开口。
 */
data class Blank3State(
    val kind: Blank3Kind,
    val copyKey: String,
    val suggestion: String,
    val reasonCode: Int,
    val depth: Int,
    val thickness: Int,
    val opening: Int,
)

/** 事件封闭集合：评估一次空态 / 复位；回落与幂等规则收口在 [Ribbonblank3Host]。 */
sealed interface Ribbonblank3Event {

    /** 评估当前空态：depth 夹入深度，thickness 页厚，opening 夹子开口，nowMs 为注入时间戳。 */
    data class Assess(val depth: Int, val thickness: Int, val opening: Int, val nowMs: Long) : Ribbonblank3Event

    /** 复位到未评估态；累计统计不清零。 */
    data object Reset : Ribbonblank3Event
}

/** 本包内收口标记：常规接受 / 评估非法回落 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class Ribbonblank3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 输入越界被钳回并触发降级分支。 */
    INVALID,

    /** 归一后评估结果完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 负值等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded / Empty / Failed。 */
enum class Ribbonblank3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
