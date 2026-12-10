package io.legado.app.core.host.relativitylab

import io.legado.app.core.host.relativitylab.LabMark
import io.legado.app.core.host.relativitylab.LabStage
import io.legado.app.core.host.relativitylab.LabState
import io.legado.app.core.host.relativitylab.LabStep
import io.legado.app.core.host.relativitylab.LabTerminal
import io.legado.app.core.host.relativitylab.RelativityLabEvent
import io.legado.app.core.host.relativitylab.RelativityLabStats

/**
 * 实验步骤依赖拓扑迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 前置未完成时 [RelativityLabEvent.Run] 拒绝并计 blocked，提示码回传缺失前置 id；
 * - 步骤按拓扑序可执行；依赖链成环时整包进 Degraded 并计 cycle，DFS 三色标记不会死循环；
 * - [RelativityLabEvent.Skip] 允许，但被跳过步骤记入 skipped，其后继视为前置未满足，不可 Run；
 * - current = 最近一个可执行且未完成的步骤；
 * - 全部完成或跳过时单列终态 [LabTerminal.Done]，不占三态；
 * - Ready / Degraded（成环或阻塞）/ Empty（未加载）/ Failed 显式落态。
 *
 * 收口取舍：成环用 DFS 三色标记在栈上识别，回边遇 GRAY 即成环，不改步骤表、不死循环；被跳过步骤与已完成步骤同列落定集合，后继按前置未满足拒绝，不把跳过误当完成；终态与三态并行单列，全部落定才置 Done，空表或阻塞不退化成 Done；current 只取首个可执行未完成步，不做顺序以外的推断。
 */
class RelativityLabHost {

    /** 当前实验台状态（不可变，外部只读）。 */
    var state: LabState = LabState(emptyList(), emptySet(), null)
        private set

    /** 宿主显式状态。 */
    var stage: LabStage = LabStage.Empty
        private set

    /** 单列终态：全部完成 / 跳过时为 [LabTerminal.Done]，否则 null。 */
    var terminal: LabTerminal? = null
        private set

    /** 拒绝 / 异常携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LabMark = LabMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RelativityLabStats = RelativityLabStats.Empty
        private set

    private val done: MutableSet<String> = mutableSetOf()
    private val skipped: MutableSet<String> = mutableSetOf()
    private var loaded: Boolean = false
    private var hasCycle: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: RelativityLabEvent): LabState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RelativityLabEvent.Load -> onLoad(event.steps)
            is RelativityLabEvent.Run -> onRun(event.id)
            is RelativityLabEvent.Skip -> onSkip(event.id)
            RelativityLabEvent.Reset -> onReset()
        }
    }

    private fun onLoad(steps: List<LabStep>): LabState {
        done.clear()
        skipped.clear()
        terminal = null
        reason = null
        if (steps.isEmpty()) {
            loaded = false
            hasCycle = false
            state = LabState(emptyList(), emptySet(), null)
            stage = LabStage.Empty
            lastMark = LabMark.PLAIN
            lastHint = null
            return state
        }
        loaded = true
        hasCycle = hasCycle(steps)
        state = LabState(steps = steps, done = done.toSet(), current = resolveCurrent(steps))
        if (hasCycle) {
            stage = LabStage.Degraded
            stats = stats.copy(cycleCount = stats.cycleCount + 1)
            lastMark = LabMark.CYCLE
            lastHint = "DEPENDENCY_CYCLE"
        } else {
            stage = LabStage.Ready
            lastMark = LabMark.PLAIN
            lastHint = null
        }
        return state
    }

    private fun onRun(id: String): LabState {
        if (!loaded) {
            reject("NOT_LOADED")
            stage = LabStage.Empty
            return state
        }
        val step = state.steps.firstOrNull { it.id == id }
        if (step == null) {
            reject("UNKNOWN_STEP")
            return state
        }
        if (skipped.contains(id)) {
            stats = stats.copy(blockedCount = stats.blockedCount + 1)
            stage = LabStage.Degraded
            lastMark = LabMark.BLOCKED
            lastHint = "SKIPPED_STEP"
            reason = "cannot run a skipped step"
            return state
        }
        val prev = step.requiredPrev
        if (prev != null && !done.contains(prev)) {
            stats = stats.copy(blockedCount = stats.blockedCount + 1)
            stage = LabStage.Degraded
            lastMark = LabMark.BLOCKED
            lastHint = if (skipped.contains(prev)) "SKIPPED_STEP" else prev
            reason = "prev not satisfied"
            return state
        }
        done.add(id)
        stats = stats.copy(doneCount = stats.doneCount + 1)
        lastMark = LabMark.PLAIN
        lastHint = null
        refresh()
        return state
    }

    private fun onSkip(id: String): LabState {
        if (!loaded) {
            reject("NOT_LOADED")
            stage = LabStage.Empty
            return state
        }
        val step = state.steps.firstOrNull { it.id == id }
        if (step == null) {
            reject("UNKNOWN_STEP")
            return state
        }
        if (done.contains(id)) {
            reject("ALREADY_DONE")
            return state
        }
        if (skipped.add(id)) {
            stats = stats.copy(skippedCount = stats.skippedCount + 1)
        }
        lastMark = LabMark.SKIPPED
        lastHint = null
        refresh()
        return state
    }

    private fun onReset(): LabState {
        done.clear()
        skipped.clear()
        loaded = false
        hasCycle = false
        terminal = null
        state = LabState(emptyList(), emptySet(), null)
        stage = LabStage.Empty
        reason = null
        lastMark = LabMark.PLAIN
        lastHint = null
        return state
    }

    private fun refresh() {
        state = state.copy(done = done.toSet(), current = resolveCurrent(state.steps))
        terminal = if (state.steps.all { it.id in done || it.id in skipped }) {
            LabTerminal.Done
        } else {
            null
        }
        stage = when {
            state.steps.isEmpty() -> LabStage.Empty
            hasCycle || stats.blockedCount > 0 -> LabStage.Degraded
            else -> LabStage.Ready
        }
    }

    private fun resolveCurrent(steps: List<LabStep>): String? =
        steps.firstOrNull { isRunnable(it) }?.id

    private fun isRunnable(step: LabStep): Boolean =
        step.id !in done && step.id !in skipped &&
            (step.requiredPrev == null || step.requiredPrev in done)

    /** DFS 三色标记判环：WHITE 未访 / GRAY 在栈 / BLACK 已访；回边遇到 GRAY 即成环。 */
    private fun hasCycle(steps: List<LabStep>): Boolean {
        val byId = steps.associateBy { it.id }
        val color = steps.associate { it.id to Color.WHITE }.toMutableMap()

        fun dfs(id: String): Boolean {
            color[id] = Color.GRAY
            val prev = byId[id]?.requiredPrev
            if (prev != null && byId.containsKey(prev)) {
                when (color[prev]) {
                    Color.GRAY -> return true
                    Color.WHITE -> if (dfs(prev)) return true
                    Color.BLACK -> Unit
                    null -> Unit
                }
            }
            color[id] = Color.BLACK
            return false
        }

        return steps.any { color[it.id] == Color.WHITE && dfs(it.id) }
    }

    private fun reject(hint: String) {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = LabMark.INVALID
        lastHint = hint
    }

    private enum class Color { WHITE, GRAY, BLACK }
}
