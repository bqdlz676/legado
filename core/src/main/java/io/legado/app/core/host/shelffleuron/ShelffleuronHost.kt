package io.legado.app.core.host.shelffleuron

import io.legado.app.core.host.shelffleuron.FleuronEvent
import io.legado.app.core.host.shelffleuron.FleuronSpec
import io.legado.app.core.host.shelffleuron.FleuronStage
import io.legado.app.core.host.shelffleuron.FleuronState
import io.legado.app.core.host.shelffleuron.FleuronVerdict
import kotlin.math.min

/**
 * 叶饰状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机）。
 *
 * 迁移要点（对应派单主题：叶饰花饰）：
 * - 叶瓣数钳到 [LOBES_MIN, LOBES_MAX]，中脉弯度钳到 [CURVE_MIN, CURVE_MAX]，越界记 clamped；
 * - 生动度 = min(1, 叶瓣数/24×0.45 + 中脉弯度×0.55)，再钳到 [0,1]；
 * - 中脉弯度 < [RIGID_THRESHOLD] 判僵直 rigid；同 lobes+curve 重复事件记幂等；
 * - 四态：Ready（规格完整无降级）/ Degraded（有钳制或僵直）/ Empty（未设叶瓣）/ Failed（输入非法）；
 * - Reset 清空规格回到 Empty；累计统计不随 Reset 清零，便于事后审计全量事件。
 */
class ShelffleuronHost {

    private companion object {
        const val LOBES_MIN = 3
        const val LOBES_MAX = 24
        const val CURVE_MIN = 0f
        const val CURVE_MAX = 1f
        const val RIGID_THRESHOLD = 0.15f
        const val LOBES_WEIGHT = 0.45f
        const val CURVE_WEIGHT = 0.55f
    }

    /** 当前快照（不可变，外部只读）。 */
    var state: FleuronState = FleuronState(FleuronSpec(0, 0f), liveliness = 0f, rigid = false)
        private set

    /** 宿主显式四态。 */
    var stage: FleuronStage = FleuronStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FleuronVerdict = FleuronVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelffleuronStats = ShelffleuronStats.Empty
        private set

    private var lobes: Int = 0
    private var curve: Float = 0f
    private var lobesSet: Boolean = false
    private var curveSet: Boolean = false

    /** 钳制标记跨事件粘滞：任一维度越置位即保持，落定路径回读；Reset 才清。 */
    private var clampedSeen: Boolean = false

    /** 僵直标记上一态；仅 false→true 跃迁计 rigidCount。 */
    private var rigidOn: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FleuronEvent): FleuronState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is FleuronEvent.SetLobes -> onSetLobes(event.n)
            is FleuronEvent.SetCurve -> onSetCurve(event.v)
            FleuronEvent.Reset -> onReset()
        }
        return state
    }

    private fun onSetLobes(n: Int) {
        if (lobesSet && lobes == n) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FleuronVerdict.IDLE
            return
        }
        val clampedLobes = n.coerceIn(LOBES_MIN, LOBES_MAX)
        val clamped = n != clampedLobes
        lobes = clampedLobes
        lobesSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate()
    }

    private fun onSetCurve(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = FleuronStage.Failed
            reason = "midrib curve non-finite"
            lastMark = FleuronVerdict.INVALID
            return
        }
        if (curveSet && curve == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FleuronVerdict.IDLE
            return
        }
        val clampedCurve = v.coerceIn(CURVE_MIN, CURVE_MAX)
        val clamped = v != clampedCurve
        curve = clampedCurve
        curveSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate()
    }

    private fun onReset() {
        lobes = 0
        curve = 0f
        lobesSet = false
        curveSet = false
        clampedSeen = false
        rigidOn = false
        stage = FleuronStage.Empty
        reason = null
        lastMark = FleuronVerdict.PLAIN
        state = FleuronState(FleuronSpec(0, 0f), liveliness = 0f, rigid = false)
    }

    /** 规格齐套后落定快照；任一维度未设则回 Empty。钳制标记跨事件粘滞，落定路径回读。 */
    private fun evaluate() {
        if (!lobesSet || !curveSet) {
            stage = FleuronStage.Empty
            reason = null
            lastMark = FleuronVerdict.PLAIN
            state = FleuronState(FleuronSpec(lobes, curve), liveliness = 0f, rigid = false)
            return
        }
        val rigid = curve < RIGID_THRESHOLD
        val raw = lobes.toFloat() / LOBES_MAX.toFloat() * LOBES_WEIGHT + curve * CURVE_WEIGHT
        val liveliness = min(1f, raw).coerceIn(CURVE_MIN, CURVE_MAX)
        val degraded = clampedSeen || rigid
        if (rigid && !rigidOn) {
            stats = stats.copy(rigidCount = stats.rigidCount + 1)
        }
        rigidOn = rigid
        stats = stats.copy(
            settleCount = stats.settleCount + 1,
        )
        stage = if (degraded) FleuronStage.Degraded else FleuronStage.Ready
        lastMark = when {
            clampedSeen -> FleuronVerdict.CLAMPED
            rigid -> FleuronVerdict.RIGID
            else -> FleuronVerdict.PLAIN
        }
        reason = null
        state = FleuronState(FleuronSpec(lobes, curve), liveliness = liveliness, rigid = rigid)
    }
}
