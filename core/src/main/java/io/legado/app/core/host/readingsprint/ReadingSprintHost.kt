package io.legado.app.core.host.readingsprint

import io.legado.app.core.host.readingsprint.ReadingSprintEvent
import io.legado.app.core.host.readingsprint.ReadingSprintMark
import io.legado.app.core.host.readingsprint.ReadingSprintStage
import io.legado.app.core.host.readingsprint.ReadingSprintStats
import io.legado.app.core.host.readingsprint.ReadingSprintStatsRecorder
import io.legado.app.core.host.readingsprint.SprintGoal
import io.legado.app.core.host.readingsprint.SprintState

/** 阶段名：未开始。 */
private const val PHASE_IDLE = "IDLE"

/** 阶段名：专注中。 */
private const val PHASE_FOCUS = "FOCUS"

/** 阶段名：休息中。 */
private const val PHASE_BREAK = "BREAK"

/** 阶段名：已完成。 */
private const val PHASE_DONE = "DONE"

/** 轮数合法下界。 */
private const val ROUNDS_MIN = 1

/** 轮数合法上界。 */
private const val ROUNDS_MAX = 12

/** 每轮专注分钟合法下界。 */
private const val MINUTES_MIN = 5

/** 每轮专注分钟合法上界。 */
private const val MINUTES_MAX = 90

/** 一分钟的毫秒数。 */
private const val MS_PER_MINUTE = 60_000L

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的冲刺快照
 * @param mark 判定标记；REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class ReadingSprintResult(
    val state: SprintState,
    val mark: ReadingSprintMark,
    val reason: String?,
)

/**
 * 阅读冲刺状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径（对应派单判据）：
 * - 判据①：phase 只允许 IDLE / FOCUS / BREAK / DONE 四个字面量；
 * - 判据②：Tick 只在 FOCUS / BREAK 累加 elapsedMs，其他态 noop；
 * - 判据③：FOCUS 满 minutesPerRound×60_000 转 BREAK，BREAK 满
 *   breakMinutes×60_000 转下一轮 FOCUS，最后一轮结束转 DONE，计 advanced；
 * - 判据④：deltaMs ≤ 0 被拒，计 rejected；
 * - 判据⑤：SkipBreak 只在 BREAK 生效，其他态被拒，计 rejected；
 * - 判据⑥：rounds 钳到 [1,12]、minutesPerRound 钳到 [5,90]，越界计 clamped；
 * - 判据⑦：四态 Ready / Degraded(有 clamped) / Empty(未开始) / Failed。
 */
class ReadingSprintHost {

    /** 当前目标；null 表示未开始。 */
    private var goal: SprintGoal? = null

    /** 当前阶段名。 */
    private var phase: String = PHASE_IDLE

    /** 当前轮次（1 起）。 */
    private var round: Int = 0

    /** 当前阶段内已耗毫秒。 */
    private var elapsedMs: Long = 0L

    /** 降级标记位：发生过钳制则进 Degraded。 */
    private var hasClamped: Boolean = false

    private val recorder = ReadingSprintStatsRecorder()

    /** 投递一个冲刺事件，返回迁移回执。 */
    fun accept(event: ReadingSprintEvent): ReadingSprintResult {
        recorder.recordEvent()
        return when (event) {
            is ReadingSprintEvent.Start -> onStart(event.goal)
            is ReadingSprintEvent.Tick -> onTick(event.deltaMs)
            ReadingSprintEvent.SkipBreak -> onSkipBreak()
            ReadingSprintEvent.Stop -> onStop()
            ReadingSprintEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReadingSprintStats = recorder.snapshot()

    /** 当前冲刺只读快照。 */
    fun state(): SprintState = SprintState(goal, phase, round, elapsedMs)

    /** 当前宿主显式状态。 */
    fun stage(): ReadingSprintStage = refreshStage()

    private fun onStart(goal: SprintGoal): ReadingSprintResult {
        if (phase != PHASE_IDLE) {
            recorder.recordRejected()
            return ReadingSprintResult(state(), ReadingSprintMark.REJECTED, "already-running")
        }
        // 判据⑥：双字段钳制，越界计 clamped。
        val rounds = goal.rounds.coerceIn(ROUNDS_MIN, ROUNDS_MAX)
        val minutes = goal.minutesPerRound.coerceIn(MINUTES_MIN, MINUTES_MAX)
        if (rounds != goal.rounds || minutes != goal.minutesPerRound) {
            recorder.recordClamped()
            hasClamped = true
        }
        this.goal = SprintGoal(rounds, minutes, goal.breakMinutes)
        phase = PHASE_FOCUS
        round = 1
        elapsedMs = 0L
        return ReadingSprintResult(state(), ReadingSprintMark.OK, null)
    }

    private fun onTick(deltaMs: Long): ReadingSprintResult {
        // 判据②：IDLE / DONE 态的 Tick 被忽略，计 noop。
        if (phase != PHASE_FOCUS && phase != PHASE_BREAK) {
            recorder.recordNoop()
            return ReadingSprintResult(state(), ReadingSprintMark.NOOP, "tick-ignored")
        }
        // 判据④：非正计时被拒。
        if (deltaMs <= 0L) {
            recorder.recordRejected()
            return ReadingSprintResult(state(), ReadingSprintMark.REJECTED, "non-positive-delta")
        }
        elapsedMs += deltaMs
        val advanced = advance()
        val mark = if (advanced > 0L) ReadingSprintMark.ADVANCED else ReadingSprintMark.OK
        return ReadingSprintResult(state(), mark, null)
    }

    private fun onSkipBreak(): ReadingSprintResult {
        // 判据⑤：只在 BREAK 生效。
        if (phase != PHASE_BREAK) {
            recorder.recordRejected()
            return ReadingSprintResult(state(), ReadingSprintMark.REJECTED, "skip-break-allowed-in-break")
        }
        val current = goal
        if (current == null) {
            recorder.recordRejected()
            return ReadingSprintResult(state(), ReadingSprintMark.REJECTED, "goal-missing")
        }
        if (round >= current.rounds) {
            phase = PHASE_DONE
        } else {
            round += 1
            phase = PHASE_FOCUS
        }
        elapsedMs = 0L
        // Recorder 只暴露 addAdvanced(count)：recordAdvanced 不存在（实测打死编译）。
        recorder.addAdvanced(1L)
        return ReadingSprintResult(state(), ReadingSprintMark.ADVANCED, null)
    }

    private fun onStop(): ReadingSprintResult {
        goal = null
        phase = PHASE_IDLE
        round = 0
        elapsedMs = 0L
        return ReadingSprintResult(state(), ReadingSprintMark.OK, null)
    }

    private fun onReset(): ReadingSprintResult {
        goal = null
        phase = PHASE_IDLE
        round = 0
        elapsedMs = 0L
        hasClamped = false
        return ReadingSprintResult(state(), ReadingSprintMark.OK, null)
    }

    /** 按阶段时长推进；返回本次推进的阶段数。 */
    private fun advance(): Long {
        val current = goal ?: return 0L
        var advanced = 0L
        while (phase == PHASE_FOCUS) {
            val duration = current.minutesPerRound.toLong() * MS_PER_MINUTE
            if (elapsedMs < duration) break
            elapsedMs -= duration
            advanced += 1L
            if (round >= current.rounds) {
                phase = PHASE_DONE
                round = current.rounds
                elapsedMs = 0L
                break
            }
            phase = PHASE_BREAK
        }
        while (phase == PHASE_BREAK) {
            val breakMinutes = current.breakMinutes.coerceAtLeast(0)
            val breakDuration = breakMinutes.toLong() * MS_PER_MINUTE
            if (breakDuration <= 0L) {
                // 零休息：本拍直接进下一轮，避免负时长造成死循环。
                advanced += 1L
                if (round >= current.rounds) {
                    phase = PHASE_DONE
                } else {
                    round += 1
                    phase = PHASE_FOCUS
                }
                elapsedMs = 0L
                break
            }
            if (elapsedMs < breakDuration) break
            elapsedMs -= breakDuration
            advanced += 1L
            if (round >= current.rounds) {
                phase = PHASE_DONE
                elapsedMs = 0L
                break
            }
            round += 1
            phase = PHASE_FOCUS
        }
        if (advanced > 0L) {
            recorder.addAdvanced(advanced)
        }
        return advanced
    }

    private fun refreshStage(): ReadingSprintStage = when {
        goal == null -> ReadingSprintStage.Empty
        hasClamped -> ReadingSprintStage.Degraded
        else -> ReadingSprintStage.Ready
    }
}
