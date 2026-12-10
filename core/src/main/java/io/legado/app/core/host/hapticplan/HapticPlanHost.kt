package io.legado.app.core.host.hapticplan

import io.legado.app.core.host.hapticplan.HapticEvent
import io.legado.app.core.host.hapticplan.HapticKind
import io.legado.app.core.host.hapticplan.HapticMark
import io.legado.app.core.host.hapticplan.HapticPlan
import io.legado.app.core.host.hapticplan.HapticStage
import io.legado.app.core.host.hapticplan.Pulse
import io.legado.app.core.host.hapticplan.Strength
import io.legado.app.core.host.hapticplan.HapticPlanStats
import kotlin.math.abs

/**
 * 触感计划状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §4 判据）：
 * - 固定序列：LONG_PRESS 单 MEDIUM 40ms；PAGE_TURN 单 LIGHT 30ms；SELECT_WORD
 *   LIGHT 20ms + LIGHT 20ms（间隔 40ms）；BOUNDARY MEDIUM 30ms + MEDIUM 30ms
 *   （间隔 60ms）；TOGGLE 单 LIGHT 15ms；
 * - 序列总时长上限 [MAX_SPAN_MS]，超限截尾部；单计划 pulse 数上限 [MAX_PULSES]；
 * - 单序列内强度不得递减：HEAVY 之后出现 MEDIUM / LIGHT 钳到前值并计 clamped；
 * - 同 kind 在 [MERGE_MS] 内重复请求只出一份计划；
 * - 未知 kind（事件传 null）→ 空计划，计 unknown 并落 Degraded；DataMissing 落 Failed。
 */
class HapticPlanHost {

    /** 当前计划快照（不可变，外部只读）。 */
    var plan: HapticPlan = HapticPlan(pulses = emptyList())
        private set

    /** 宿主显式状态：Ready / Empty / Degraded / Failed。 */
    var stage: HapticStage = HapticStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: HapticMark = HapticMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: HapticPlanStats = HapticPlanStats.Empty
        private set

    private var lastKind: HapticKind? = null
    private var lastAtMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 先累计 eventTotal 再分流，计数不漏；Failed 态拒收后续请求，避免坏数据覆盖失败留痕。 */
    fun dispatch(event: HapticEvent): HapticPlan {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is HapticEvent.Request -> onRequest(event.kind, event.atMs)
            HapticEvent.Reset -> onReset()
            is HapticEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onRequest(kind: HapticKind?, atMs: Long): HapticPlan {
        if (stage == HapticStage.Failed) {
            lastMark = HapticMark.INVALID
            return plan
        }
        if (kind == null) {
            stats = stats.copy(unknownCount = stats.unknownCount + 1)
            plan = HapticPlan(emptyList())
            // 清掉上次请求指纹，避免后续同类请求拿陈旧 atMs 误合并进空计划。
            lastKind = null
            lastAtMs = 0L
            stage = HapticStage.Degraded
            lastMark = HapticMark.UNKNOWN
            return plan
        }
        if (lastKind == kind && abs(atMs - lastAtMs) < MERGE_MS) {
            stats = stats.copy(mergedCount = stats.mergedCount + 1)
            lastMark = HapticMark.MERGED
            return plan
        }
        val pulses = sequenceFor(kind).map { (strength, durationMs, offset) ->
            Pulse(atMs = atMs + offset, strength = strength, durationMs = durationMs)
        }
        plan = admit(pulses)
        lastKind = kind
        lastAtMs = atMs
        resolveStage()
        return plan
    }

    private fun onReset(): HapticPlan {
        plan = HapticPlan(emptyList())
        lastKind = null
        lastAtMs = 0L
        reason = null
        stage = HapticStage.Empty
        lastMark = HapticMark.PLAIN
        return plan
    }

    private fun onDataMissing(reason: String): HapticPlan {
        this.reason = reason
        stage = HapticStage.Failed
        lastMark = HapticMark.PLAIN
        return plan
    }

    /**
     *  admitting 一条候选脉冲序列：先钳强度非递减，再按总时长与 pulse 数截尾部。
     * 同包测试可借此直接喂入构造脉冲，覆盖钳制 / 截断支路。
     */
    internal fun admit(pulses: List<Pulse>): HapticPlan {
        val (clampedPulses, clamped) = clampNonDecreasing(pulses)
        if (clamped > 0) {
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        val out = clampedPulses.toMutableList()
        var clipped = 0
        while (out.isNotEmpty() && spanMs(out) > MAX_SPAN_MS) {
            out.removeAt(out.size - 1)
            clipped++
        }
        while (out.size > MAX_PULSES) {
            out.removeAt(out.size - 1)
            clipped++
        }
        if (clipped > 0) {
            stats = stats.copy(clippedCount = stats.clippedCount + clipped)
        }
        lastMark = when {
            clamped > 0 -> HapticMark.CLAMPED
            clipped > 0 -> HapticMark.CLIPPED
            else -> HapticMark.PLAIN
        }
        plan = HapticPlan(out.toList())
        return plan
    }

    /** 强度非递减钳制：后值低于历史最高则钳到历史最高，返回钳后列表与钳制次数。 */
    private fun clampNonDecreasing(pulses: List<Pulse>): Pair<List<Pulse>, Int> {
        var maxRank = -1
        var clamped = 0
        val out = pulses.map { pulse ->
            val rank = pulse.strength.ordinal
            if (rank < maxRank) {
                clamped++
                pulse.copy(strength = Strength.entries[maxRank])
            } else {
                maxRank = rank
                pulse
            }
        }
        return out to clamped
    }

    private fun spanMs(list: List<Pulse>): Long {
        val first = list.first().atMs
        val last = list.last()
        return last.atMs + last.durationMs - first
    }

    private fun resolveStage() {
        if (stage == HapticStage.Failed) return
        stage = when {
            stats.unknownCount > 0 -> HapticStage.Degraded
            plan.pulses.isEmpty() -> HapticStage.Empty
            else -> HapticStage.Ready
        }
    }

    private companion object {
        const val MERGE_MS = 80L
        const val MAX_SPAN_MS = 200L
        const val MAX_PULSES = 4

        /** 固定序列表：(强度, 时长 ms, 相对起点偏移 ms)。 */
        fun sequenceFor(kind: HapticKind): List<Triple<Strength, Int, Int>> = when (kind) {
            HapticKind.LONG_PRESS -> listOf(
                Triple(Strength.MEDIUM, 40, 0),
            )
            HapticKind.PAGE_TURN -> listOf(
                Triple(Strength.LIGHT, 30, 0),
            )
            HapticKind.SELECT_WORD -> listOf(
                Triple(Strength.LIGHT, 20, 0),
                Triple(Strength.LIGHT, 20, 60),
            )
            HapticKind.BOUNDARY -> listOf(
                Triple(Strength.MEDIUM, 30, 0),
                Triple(Strength.MEDIUM, 30, 90),
            )
            HapticKind.TOGGLE -> listOf(
                Triple(Strength.LIGHT, 15, 0),
            )
        }
    }
}
