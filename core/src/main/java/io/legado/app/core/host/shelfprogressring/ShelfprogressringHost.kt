package io.legado.app.core.host.shelfprogressring

import io.legado.app.core.host.shelfprogressring.RingEvent
import io.legado.app.core.host.shelfprogressring.RingMark
import io.legado.app.core.host.shelfprogressring.RingSpec
import io.legado.app.core.host.shelfprogressring.RingStage
import io.legado.app.core.host.shelfprogressring.RingState
import io.legado.app.core.host.shelfprogressring.ShelfprogressringStats
import kotlin.math.floor
import kotlin.math.round

/**
 * 书架进度环状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、不可变快照出，弧长折算收口
 * 在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：total ≤ 0 视为未开卷，环不可用计 rejected；
 * - 判据②：read 钳到 [0,total]，越界计 clamped；
 * - 判据③：snapped=true 时 arcTurns 吸附到 12 等分（四舍五入到最近 1/12）计 snapped，否则原样取整；
 * - 判据④：arcTurns 恒在 [0,12]；
 * - 判据⑤：图书记录 total 变化时 read 按比例重算并计 remapped；
 * - 判据⑥：四态 Ready / Degraded(有 clamped/remapped) / Empty(未开卷) / Failed(契约对称预留)。
 */
class ShelfprogressringHost {

    /** 当前进度环快照（不可变，外部只读）。 */
    var state: RingState = RingState(
        spec = RingSpec(read = 0, total = 0, snapped = false),
        arcTurns = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RingStage = RingStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RingMark = RingMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfprogressringStats = ShelfprogressringStats.Empty
        private set

    /** 是否曾开卷：空态靠这个标志判，不能看 state.spec.total。 */
    private var hasBook: Boolean = false

    /** 上一次被接受的已读 / 总页数，供总量变化时按比例重算。 */
    private var currentRead: Int = 0
    private var currentTotal: Int = 1

    /** 累计是否出现过钳制 / 重算：Degraded 判定取累计口径，复位时一并清。 */
    private var anyClamped: Boolean = false
    private var anyRemapped: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RingEvent): RingState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RingEvent.SetRead -> onSetRead(event.read, event.total)
            is RingEvent.SetSnapped -> onSetSnapped(event.flag)
            RingEvent.Reset -> onReset()
        }
    }

    private fun onSetRead(rawRead: Int, total: Int): RingState {
        if (total <= 0) {
            // 判据①：未开卷，环不可用；快照不动。
            lastMark = RingMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            if (!hasBook) {
                stage = RingStage.Empty
            }
            return state
        }

        var remapped = false
        var read: Int = rawRead
        if (hasBook && total != currentTotal) {
            // 判据⑤：总量变化，已读页按旧比例重算，入参 read 让位给重算值。
            val ratio = currentRead.toFloat() / currentTotal.toFloat()
            read = round(ratio * total.toFloat()).toInt()
            remapped = true
            anyRemapped = true
            stats = stats.copy(remappedCount = stats.remappedCount + 1)
        }

        // 判据②：已读页钳到 [0,total]。
        val clamped = read < 0 || read > total
        if (clamped) {
            anyClamped = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        read = read.coerceIn(0, total)

        val snapped = state.spec.snapped
        val turns = computeTurns(read, total, snapped)
        if (snapped) {
            // 判据③：吸附档下每次重算都计 snapped。
            stats = stats.copy(snappedCount = stats.snappedCount + 1)
        }

        currentRead = read
        currentTotal = total
        hasBook = true
        state = RingState(spec = RingSpec(read = read, total = total, snapped = snapped), arcTurns = turns)
        lastMark = when {
            remapped -> RingMark.REMAPPED
            clamped -> RingMark.CLAMPED
            snapped -> RingMark.SNAPPED
            else -> RingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onSetSnapped(flag: Boolean): RingState {
        if (hasBook) {
            val turns = computeTurns(currentRead, currentTotal, flag)
            state = state.copy(
                spec = state.spec.copy(snapped = flag),
                arcTurns = turns,
            )
            if (flag) {
                stats = stats.copy(snappedCount = stats.snappedCount + 1)
                lastMark = RingMark.SNAPPED
            } else {
                lastMark = RingMark.PLAIN
            }
        } else {
            // 未开卷：只存开关，弧长留待首次 SetRead 计算。
            state = state.copy(spec = state.spec.copy(snapped = flag))
            lastMark = RingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): RingState {
        hasBook = false
        anyClamped = false
        anyRemapped = false
        currentRead = 0
        currentTotal = 1
        state = RingState(spec = RingSpec(read = 0, total = 0, snapped = false), arcTurns = 0)
        stage = RingStage.Empty
        reason = null
        lastMark = RingMark.PLAIN
        return state
    }

    /**
     * 折算十二分位弧长：进度 × 12；吸附档四舍五入，非吸附档向下取整；
     * 判据④：结果恒钳在 [0,12]，不出现越界格数。
     */
    private fun computeTurns(read: Int, total: Int, snapped: Boolean): Int {
        val progress = read.toFloat() / total.toFloat()
        val raw = progress * TURNS_MAX.toFloat()
        val turns = if (snapped) round(raw).toInt() else floor(raw).toInt()
        return turns.coerceIn(0, TURNS_MAX)
    }

    /** 状态收口：未开卷 Empty；曾有钳制 / 重算 Degraded；其余 Ready。 */
    private fun refreshStage() {
        stage = when {
            !hasBook -> RingStage.Empty
            anyClamped || anyRemapped -> RingStage.Degraded
            else -> RingStage.Ready
        }
    }

    companion object {
        /** 弧长满环对应的十二分位格数。 */
        private const val TURNS_MAX: Int = 12
    }
}
