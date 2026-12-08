package io.legado.app.core.host.sandboxturn

import io.legado.app.core.host.sandboxturn.Faction
import io.legado.app.core.host.sandboxturn.SandboxTurnEvent
import io.legado.app.core.host.sandboxturn.SandboxTurnStats
import io.legado.app.core.host.sandboxturn.TurnMark
import io.legado.app.core.host.sandboxturn.TurnStage
import io.legado.app.core.host.sandboxturn.TurnState
import kotlin.math.abs

/**
 * 沙盘回合阵营对峙迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - [SandboxTurnEvent.Advance] 只把 pending 置 true，不直接改强度；[SandboxTurnEvent.Resolve]
 *   校验通过后应用 delta、round +1、pending=false；
 * - 强度恒钳在 [0,100]，越界计 clamped；
 * - 敌对阵营（stance ≤ -1）在同一次结算中的增量必须反向且同量，失衡则整次结算拒绝并计 rejected；
 * - [SandboxTurnEvent.Rollback] 回上一回合快照；栈深上限 3，超限丢最旧计 evicted；
 * - 空阵营表 Resolve 拒绝并进 Empty；
 * - Ready / Degraded（有钳制）/ Empty / Failed 显式落态，不用 null 代替。
 */
class SandboxTurnHost {

    /** 当前回合状态（不可变，外部只读）。 */
    var state: TurnState = TurnState(0, emptyList(), false, emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: TurnStage = TurnStage.Empty
        private set

    /** Failed / 拒绝携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TurnMark = TurnMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SandboxTurnStats = SandboxTurnStats.Empty
        private set

    /** 回合快照栈：保存结算前的状态，供 Rollback 回退；深 [MAX_HISTORY]。 */
    private val history: MutableList<TurnState> = mutableListOf()

    /** 事件入口。 */
    fun dispatch(event: SandboxTurnEvent): TurnState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SandboxTurnEvent.Setup -> onSetup(event.factions)
            SandboxTurnEvent.Advance -> onAdvance()
            is SandboxTurnEvent.Resolve -> onResolve(event.delta)
            SandboxTurnEvent.Rollback -> onRollback()
            SandboxTurnEvent.Reset -> onReset()
        }
    }

    private fun onSetup(input: List<Faction>): TurnState {
        history.clear()
        if (input.isEmpty()) {
            state = TurnState(0, emptyList(), false, listOf("setup-empty"))
            stage = TurnStage.Empty
            reason = null
            lastMark = TurnMark.PLAIN
            lastHint = null
            return state
        }
        var clamped = 0
        val normalized = input.map { f ->
            val clampedStrength = clampStrength(f.strength)
            if (clampedStrength != f.strength) clamped += 1
            f.copy(strength = clampedStrength)
        }
        val badStance = normalized.any { it.stance < MIN_STANCE || it.stance > MAX_STANCE }
        state = TurnState(
            round = 0,
            factions = normalized,
            pending = false,
            log = listOf("setup ${normalized.size} factions"),
        )
        if (badStance) {
            stage = TurnStage.Failed
            reason = "stance out of range"
            lastMark = TurnMark.INVALID
        } else {
            stage = if (clamped > 0) TurnStage.Degraded else TurnStage.Ready
            reason = null
            lastMark = TurnMark.PLAIN
        }
        lastHint = null
        if (clamped > 0) stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        return state
    }

    private fun onAdvance(): TurnState {
        if (state.factions.isEmpty()) {
            reject("EMPTY_TABLE", "advance on empty table")
            return state
        }
        state = state.copy(
            pending = true,
            log = state.log + "advance round ${state.round + 1}",
        )
        lastMark = TurnMark.PLAIN
        lastHint = null
        return state
    }

    private fun onResolve(delta: Map<String, Int>): TurnState {
        if (state.factions.isEmpty()) {
            reject("EMPTY_TABLE", "resolve on empty table")
            stage = TurnStage.Empty
            return state
        }
        val knownIds = state.factions.map { it.id }.toSet()
        if (delta.keys.any { it !in knownIds }) {
            reject("UNKNOWN_FACTION", "delta references unknown faction")
            return state
        }
        // 敌对对称校验：stance ≤ -1 的参与方两两之间增量必须反向且同量。
        val hostile = state.factions.filter {
            it.stance <= HOSTILE_THRESHOLD && delta.containsKey(it.id)
        }
        for (i in hostile.indices) {
            for (j in i + 1 until hostile.size) {
                val a = delta[hostile[i].id] ?: 0
                val b = delta[hostile[j].id] ?: 0
                if (!isOppositeEqual(a, b)) {
                    reject("HOSTILE_UNBALANCED", "hostile delta not opposite-equal")
                    return state
                }
            }
        }
        // 校验通过：先存上一回合快照（栈深上限，超限丢最旧）。
        pushHistory(state)
        var clamped = 0
        val next = state.factions.map { f ->
            val raw = f.strength + (delta[f.id] ?: 0)
            val clampedStrength = clampStrength(raw)
            if (clampedStrength != raw) clamped += 1
            f.copy(strength = clampedStrength)
        }
        state = state.copy(
            round = state.round + 1,
            factions = next,
            pending = false,
            log = state.log + "resolve round ${state.round + 1}",
        )
        stats = stats.copy(
            resolvedCount = stats.resolvedCount + 1,
            clampedCount = stats.clampedCount + clamped,
        )
        lastMark = if (clamped > 0) TurnMark.CLAMPED else TurnMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onRollback(): TurnState {
        if (history.isEmpty()) {
            reject("NO_SNAPSHOT", "rollback without snapshot")
            return state
        }
        state = history.removeAt(history.size - 1).copy(pending = false)
        lastMark = TurnMark.PLAIN
        lastHint = null
        reason = null
        refreshStage()
        return state
    }

    private fun onReset(): TurnState {
        history.clear()
        state = TurnState(0, emptyList(), false, listOf("reset"))
        stage = TurnStage.Empty
        reason = null
        lastMark = TurnMark.PLAIN
        lastHint = null
        return state
    }

    private fun reject(hint: String, why: String) {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = TurnMark.REJECTED
        lastHint = hint
        reason = why
    }

    private fun pushHistory(snapshot: TurnState) {
        if (history.size >= MAX_HISTORY) {
            history.removeAt(0)
            stats = stats.copy(evictedCount = stats.evictedCount + 1)
        }
        history.add(snapshot)
    }

    private fun refreshStage() {
        if (stage == TurnStage.Failed) return
        stage = when {
            state.factions.isEmpty() -> TurnStage.Empty
            stats.clampedCount > 0 -> TurnStage.Degraded
            else -> TurnStage.Ready
        }
    }

    private fun clampStrength(v: Int): Int = when {
        v < MIN_STRENGTH -> MIN_STRENGTH
        v > MAX_STRENGTH -> MAX_STRENGTH
        else -> v
    }

    private fun isOppositeEqual(a: Int, b: Int): Boolean =
        (a > 0 && b < 0 || a < 0 && b > 0) && abs(a) == abs(b)

    companion object {
        /** 强度下限。 */
        const val MIN_STRENGTH: Int = 0

        /** 强度上限。 */
        const val MAX_STRENGTH: Int = 100

        /** 敌对度下限。 */
        const val MIN_STANCE: Int = -2

        /** 敌对度上限。 */
        const val MAX_STANCE: Int = 2

        /** ≤ 此值视为敌对阵营。 */
        const val HOSTILE_THRESHOLD: Int = -1

        /** 快照栈深上限。 */
        const val MAX_HISTORY: Int = 3
    }
}
