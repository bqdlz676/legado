package io.legado.app.core.host.goalchain

import io.legado.app.core.host.goalchain.ChainDay
import io.legado.app.core.host.goalchain.ChainState
import io.legado.app.core.host.goalchain.GoalchainEvent
import io.legado.app.core.host.goalchain.GoalchainMark
import io.legado.app.core.host.goalchain.GoalchainStage
import io.legado.app.core.host.goalchain.GoalchainStats
import io.legado.app.core.host.goalchain.GoalchainStatsRecorder

/** 天序号合法上界，避开 Int 边界留余量。 */
private const val MAX_DAY_INDEX = 2_000_000_000

/** 相邻记录间隔超过该天数视为大段断层。 */
private const val LONG_GAP = 30

/** 无记录时最近天序号占位。 */
private const val NO_DAY = -1

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的连读链快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class ChainResult(
    val state: ChainState,
    val mark: GoalchainMark,
    val reason: String?,
)

/**
 * 连读链状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径：
 * - dayIndex 必须严格递增；负数、重复、回退按非法输入驳回，不进快照。
 * - 相邻记录间隔 > 30 天计一次大段断层，进入 Failed。
 * - 连读段只承认相邻天：漏读日或跳空都会截断当前段。
 * - broken 只要链上出现过未读日即为 true；Reset 清空全部记录，统计不清零。
 */
class GoalchainHost {

    private val days = mutableListOf<ChainDay>()
    private var currentStreak: Int = 0
    private var longestStreak: Int = 0
    private var broken: Boolean = false
    private var hasInvalid: Boolean = false
    private var hasLongAbsence: Boolean = false
    private val recorder = GoalchainStatsRecorder()

    /**
     * 投递一个连读事件，返回迁移回执。
     * 为什么事件收口在这一个入口：序号校验、相邻性截断与最长段折算只此一处改内部链，
     * 外部不就地追加记录，保证 Ready/Degraded/Empty/Failed 四态迁移与连读口径一致。
     */
    fun accept(event: GoalchainEvent): ChainResult {
        recorder.recordEvent()
        return when (event) {
            is GoalchainEvent.RecordDay -> onRecord(event.dayIndex, event.read)
            is GoalchainEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): GoalchainStats = recorder.snapshot()

    /** 当前连读链只读快照。 */
    fun state(): ChainState = ChainState(
        currentStreak,
        longestStreak,
        broken,
        days.size,
        if (days.isEmpty()) NO_DAY else days.last().dayIndex,
    )

    /** 当前宿主显式状态。 */
    fun stage(): GoalchainStage = refreshStage()

    private fun onRecord(dayIndex: Int, read: Boolean): ChainResult {
        if (dayIndex < 0 || dayIndex > MAX_DAY_INDEX) {
            recorder.recordInvalid()
            hasInvalid = true
            return ChainResult(state(), GoalchainMark.INVALID, "天序号越界，记录未采纳")
        }
        if (days.isNotEmpty() && dayIndex <= days.last().dayIndex) {
            recorder.recordInvalid()
            hasInvalid = true
            return ChainResult(state(), GoalchainMark.INVALID, "天序号未严格递增，记录未采纳")
        }
        val previous = days.lastOrNull()
        val prevStreak = currentStreak
        days.add(ChainDay(dayIndex, read))
        if (!read) {
            recorder.recordMissDay()
        }
        if (previous != null && dayIndex - previous.dayIndex > LONG_GAP) {
            recorder.recordLongAbsence()
            hasLongAbsence = true
        }
        recompute()
        if (currentStreak > prevStreak) {
            recorder.recordStreakGrown()
        }
        return ChainResult(state(), GoalchainMark.OK, null)
    }

    private fun onReset(): ChainResult {
        days.clear()
        currentStreak = 0
        longestStreak = 0
        broken = false
        hasInvalid = false
        hasLongAbsence = false
        return ChainResult(state(), GoalchainMark.OK, null)
    }

    private fun recompute() {
        var run = 0
        longestStreak = 0
        var prev: ChainDay? = null
        for (day in days) {
            val gap = if (prev == null) 1 else day.dayIndex - prev.dayIndex
            run = if (day.read && gap <= 1) run + 1 else 0
            if (run > longestStreak) {
                longestStreak = run
            }
            prev = day
        }
        currentStreak = 0
        for (i in days.indices.reversed()) {
            val day = days[i]
            if (!day.read) {
                break
            }
            if (i < days.size - 1) {
                val gap = days[i + 1].dayIndex - day.dayIndex
                if (gap > 1) {
                    break
                }
            }
            currentStreak += 1
        }
        broken = days.any { !it.read }
    }

    private fun refreshStage(): GoalchainStage = when {
        days.isEmpty() -> GoalchainStage.Empty
        hasLongAbsence -> GoalchainStage.Failed
        hasInvalid -> GoalchainStage.Degraded
        else -> GoalchainStage.Ready
    }
}
