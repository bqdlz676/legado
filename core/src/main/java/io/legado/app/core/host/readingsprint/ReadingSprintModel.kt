package io.legado.app.core.host.readingsprint

/**
 * 阅读冲刺目标：总轮数、每轮专注分钟、轮间休息分钟。
 *
 * @param rounds 专注轮数；入参越界由 Host 钳到 [1, 12]
 * @param minutesPerRound 每轮专注分钟；入参越界由 Host 钳到 [5, 90]
 * @param breakMinutes 轮间休息分钟；不作钳制，负值按零休息处理
 */
data class SprintGoal(
    val rounds: Int,
    val minutesPerRound: Int,
    val breakMinutes: Int,
)

/**
 * 阅读冲刺只读快照：当前目标、所处阶段、当前轮次、阶段内已耗毫秒。
 *
 * @param goal 当前目标；null 表示尚未开始
 * @param phase 阶段名，只允许 "IDLE" / "FOCUS" / "BREAK" / "DONE"
 * @param round 当前轮次（1 起）；未开始为 0
 * @param elapsedMs 当前阶段内累计已耗毫秒
 */
data class SprintState(
    val goal: SprintGoal?,
    val phase: String,
    val round: Int,
    val elapsedMs: Long,
)

/**
 * 阅读冲刺状态机输入事件封闭集合。
 *
 * 视觉层只把计时与操作翻译成这些事件；阶段推进全部收口在
 * [ReadingSprintHost]，外部不得就地改快照。
 */
sealed interface ReadingSprintEvent {

    /** 开始一轮冲刺；携带目标，越界字段由 Host 钳制。 */
    data class Start(
        val goal: SprintGoal,
    ) : ReadingSprintEvent

    /** 推进阶段计时；只在 FOCUS / BREAK 累加。 */
    data class Tick(
        val deltaMs: Long,
    ) : ReadingSprintEvent

    /** 跳过当前休息，直接进入下一轮专注；只在 BREAK 生效。 */
    data object SkipBreak : ReadingSprintEvent

    /** 结束本次冲刺，回到未开始态。 */
    data object Stop : ReadingSprintEvent

    /** 复位到未开始快照；累计统计不清零。 */
    data object Reset : ReadingSprintEvent
}

/** 事件处置标记：OK 正常通过；REJECTED 被规则拦截；NOOP 事件被忽略；CLAMPED 字段被钳制；ADVANCED 阶段推进。 */
enum class ReadingSprintMark {

    OK,
    REJECTED,
    NOOP,
    CLAMPED,
    ADVANCED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ReadingSprintStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
