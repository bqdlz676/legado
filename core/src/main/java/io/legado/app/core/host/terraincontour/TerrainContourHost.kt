package io.legado.app.core.host.terraincontour

import io.legado.app.core.host.terraincontour.ContourEvent
import io.legado.app.core.host.terraincontour.ContourLevel
import io.legado.app.core.host.terraincontour.ContourMark
import io.legado.app.core.host.terraincontour.ContourStage
import io.legado.app.core.host.terraincontour.ContourState
import io.legado.app.core.host.terraincontour.TerrainContourStats
import kotlin.math.abs

/**
 * 地形等高线层级迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 层级按 elevation 升序重排；重复海拔只留首个，丢弃条数计 deduped；
 * - density 恒钳在 [0,1]，越界计 clamped；
 * - 密度联动标签频率：高密度 labelEvery 取 1，低密度取 5；返回值必 ∈ {1,2,3,5}；
 * - [ContourEvent.ToggleLevel] 按海拔精确匹配（浮点 [EPS] 容差），无匹配计 invalid；
 * - 零层级进 Empty；Ready / Degraded / Empty / Failed 显式落态。
 */
class TerrainContourHost {

    /** 当前等高线状态（不可变，外部只读）。 */
    var state: ContourState = ContourState(emptyList(), DEFAULT_DENSITY)
        private set

    /** 宿主显式状态。 */
    var stage: ContourStage = ContourStage.Empty
        private set

    /** 异常携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ContourMark = ContourMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TerrainContourStats = TerrainContourStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: ContourEvent): ContourState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ContourEvent.SetLevels -> onSetLevels(event.levels)
            is ContourEvent.SetDensity -> onSetDensity(event.density)
            is ContourEvent.ToggleLevel -> onToggle(event.elevation)
            ContourEvent.Reset -> onReset()
        }
    }

    private fun onSetLevels(input: List<ContourLevel>): ContourState {
        if (input.isEmpty()) {
            state = ContourState(emptyList(), state.density)
            stage = ContourStage.Empty
            lastMark = ContourMark.PLAIN
            lastHint = null
            return state
        }
        val kept = mutableListOf<ContourLevel>()
        var deduped = 0
        for (lvl in input) {
            val clash = kept.any { abs(it.elevation - lvl.elevation) <= EPS }
            if (clash) {
                deduped += 1
                continue
            }
            kept.add(lvl)
        }
        val relabeled = kept.sortedBy { it.elevation }
            .map { it.copy(labelEvery = labelEveryFor(state.density)) }
        state = state.copy(levels = relabeled)
        stats = stats.copy(
            dedupedCount = stats.dedupedCount + deduped,
            appliedCount = stats.appliedCount + 1,
        )
        lastMark = if (deduped > 0) ContourMark.DEDUPED else ContourMark.PLAIN
        lastHint = null
        refresh()
        return state
    }

    private fun onSetDensity(density: Float): ContourState {
        // 非有限值（NaN / ±Inf）不进钳制：区间比较两头都拦不住 NaN，放过会把密度写进快照。
        if (!density.isFinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ContourMark.INVALID
            lastHint = "NON_FINITE"
            refresh()
            return state
        }
        val clamped = when {
            density < 0f -> 0f
            density > 1f -> 1f
            else -> density
        }
        if (clamped != density) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val relabeled = state.levels.map { it.copy(labelEvery = labelEveryFor(clamped)) }
        state = state.copy(density = clamped, levels = relabeled)
        stats = stats.copy(appliedCount = stats.appliedCount + 1)
        lastMark = if (clamped != density) ContourMark.CLAMPED else ContourMark.PLAIN
        lastHint = null
        refresh()
        return state
    }

    private fun onToggle(elevation: Float): ContourState {
        val index = state.levels.indexOfFirst { abs(it.elevation - elevation) <= EPS }
        if (index < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ContourMark.INVALID
            lastHint = "NO_MATCH"
            refresh()
            return state
        }
        val current = state.levels[index]
        val flipped = current.copy(visible = !current.visible)
        val nextLevels = state.levels.toMutableList()
        nextLevels[index] = flipped
        state = state.copy(levels = nextLevels)
        stats = stats.copy(appliedCount = stats.appliedCount + 1)
        lastMark = ContourMark.PLAIN
        lastHint = null
        refresh()
        return state
    }

    private fun onReset(): ContourState {
        state = ContourState(emptyList(), DEFAULT_DENSITY)
        stage = ContourStage.Empty
        reason = null
        lastMark = ContourMark.PLAIN
        lastHint = null
        return state
    }

    private fun refresh() {
        stage = when {
            state.levels.isEmpty() -> ContourStage.Empty
            stats.clampedCount > 0 || stats.invalidCount > 0 -> ContourStage.Degraded
            else -> ContourStage.Ready
        }
    }

    /** 密度 → 标签频率：越密标签越密（labelEvery 越小）；返回值必 ∈ {1,2,3,5}。 */
    private fun labelEveryFor(density: Float): Int = when {
        density >= 0.75f -> 1
        density >= 0.5f -> 2
        density >= 0.25f -> 3
        else -> 5
    }

    companion object {
        /** 浮点海拔比较容差。 */
        const val EPS: Float = 1e-3f

        /** 默认密度。 */
        const val DEFAULT_DENSITY: Float = 0.5f
    }
}
