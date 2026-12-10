package io.legado.app.core.host.readingtholos

import io.legado.app.core.host.readingtholos.TholosEvent
import io.legado.app.core.host.readingtholos.TholosSpec
import io.legado.app.core.host.readingtholos.TholosStage
import io.legado.app.core.host.readingtholos.TholosState
import io.legado.app.core.host.readingtholos.TholosVerdict
import kotlin.math.min

/**
 * 圆堂状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机）。
 *
 * 迁移要点（对应派单主题：环览通透）：
 * - 环柱数钳到 [COL_MIN, COL_MAX]，堂心直径钳到 [DIA_MIN, DIA_MAX]，越界记 clamped；
 * - 通透度 = min(1, 柱数/40×0.5 + 直径/16×0.5)，再钳到 [0,1]；
 * - 堂心直径 < [CONFINE_THRESHOLD] 判幽闭 confining；同 columns+diameter 重复事件记幂等；
 * - 四态：Ready（规格完整无降级）/ Degraded（有钳制或幽闭）/ Empty（未设柱数）/ Failed（输入非法）；
 * - Reset 清空规格回到 Empty；累计统计不随 Reset 清零，便于事后审计全量事件。
 */
class ReadingtholosHost {

    private companion object {
        const val COL_MIN = 6
        const val COL_MAX = 40
        const val DIA_MIN = 2f
        const val DIA_MAX = 16f
        const val CONFINE_THRESHOLD = 3f
        const val COL_WEIGHT = 0.5f
        const val DIA_WEIGHT = 0.5f
    }

    /** 当前快照（不可变，外部只读）。 */
    var state: TholosState = TholosState(TholosSpec(0, 0f), openness = 0f, confining = false)
        private set

    /** 宿主显式四态。 */
    var stage: TholosStage = TholosStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TholosVerdict = TholosVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingtholosStats = ReadingtholosStats.Empty
        private set

    private var columns: Int = 0
    private var diameter: Float = 0f
    private var columnsSet: Boolean = false
    private var diameterSet: Boolean = false

    /** 钳制标记跨事件粘滞：任一维度越置位即保持，落定路径回读；Reset 才清。 */
    private var clampedSeen: Boolean = false

    /** 上一次落定的幽闭标志；只在 false→true 跃迁累计幽闭计数。 */
    private var confining: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: TholosEvent): TholosState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is TholosEvent.SetColumns -> onSetColumns(event.n)
            is TholosEvent.SetDiameter -> onSetDiameter(event.v)
            TholosEvent.Reset -> onReset()
        }
        return state
    }

    private fun onSetColumns(n: Int) {
        if (columnsSet && columns == n) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = TholosVerdict.IDLE
            return
        }
        val clampedColumns = n.coerceIn(COL_MIN, COL_MAX)
        val clamped = n != clampedColumns
        columns = clampedColumns
        columnsSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate()
    }

    private fun onSetDiameter(v: Float) {
        if (v.isNaN() || v.isInfinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = TholosStage.Failed
            reason = "cella diameter non-finite"
            lastMark = TholosVerdict.INVALID
            return
        }
        if (diameterSet && diameter == v) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = TholosVerdict.IDLE
            return
        }
        val clampedDiameter = v.coerceIn(DIA_MIN, DIA_MAX)
        val clamped = v != clampedDiameter
        diameter = clampedDiameter
        diameterSet = true
        if (clamped) {
            clampedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        evaluate()
    }

    private fun onReset() {
        columns = 0
        diameter = 0f
        columnsSet = false
        diameterSet = false
        clampedSeen = false
        confining = false
        stage = TholosStage.Empty
        reason = null
        lastMark = TholosVerdict.PLAIN
        state = TholosState(TholosSpec(0, 0f), openness = 0f, confining = false)
    }

    /** 规格齐套后落定快照；柱数未设则回 Empty。钳制标记跨事件粘滞，落定路径回读。 */
    private fun evaluate() {
        if (!columnsSet || !diameterSet) {
            stage = TholosStage.Empty
            reason = null
            lastMark = TholosVerdict.PLAIN
            state = TholosState(TholosSpec(columns, diameter), openness = 0f, confining = false)
            return
        }
        val confining = diameter < CONFINE_THRESHOLD
        val wasConfining = this.confining
        this.confining = confining
        val raw = columns.toFloat() / COL_MAX.toFloat() * COL_WEIGHT + diameter / DIA_MAX * DIA_WEIGHT
        val openness = min(1f, raw).coerceIn(0f, 1f)
        val degraded = clampedSeen || confining
        stats = stats.copy(
            confiningCount = stats.confiningCount + if (confining && !wasConfining) 1 else 0,
            settleCount = stats.settleCount + 1,
        )
        stage = if (degraded) TholosStage.Degraded else TholosStage.Ready
        lastMark = when {
            clampedSeen -> TholosVerdict.CLAMPED
            confining -> TholosVerdict.CONFINE
            else -> TholosVerdict.PLAIN
        }
        reason = null
        state = TholosState(TholosSpec(columns, diameter), openness = openness, confining = confining)
    }
}
