package io.legado.app.core.host.gesturetap2

import io.legado.app.core.host.gesturetap2.Tap2Decision
import io.legado.app.core.host.gesturetap2.Tap2Event
import io.legado.app.core.host.gesturetap2.Tap2Mark
import io.legado.app.core.host.gesturetap2.Tap2Stage
import io.legado.app.core.host.gesturetap2.Tap2State
import kotlin.math.max

/**
 * 点按手势判定宿主（纯 JVM，可单测）。
 *
 * - 偏移 = max(|dx|, |dy|)；偏移 > slopPx 记误触；
 * - 未越 slop：时长 ≥ longPressMs 记长按，否则记单击；
 * - 可点区域为半开矩形 [x, x+w) × [y, y+h)，区域非正宽高时落点记区域外；
 * - 时长非正 / 阈值为负：Failed；误触：Degraded；单击 / 长按：Ready；无样本：Empty。
 */
class Gesturetap2Host(
    private var slopPx: Int = 8,
    private var longPressMs: Int = 400,
) {

    /** 当前点按判定快照（不可变，外部只读）。 */
    var state: Tap2State = Tap2State(
        decision = Tap2Decision.NONE,
        offsetPx = 0,
        durationMs = 0L,
        insideRegion = false,
        reason = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Tap2Stage = Tap2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Tap2Mark = Tap2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Gesturetap2Stats = Gesturetap2Stats.Empty
        private set

    /** 替换阈值；负值整组拒收，保持原阈值不变。 */
    fun configure(slopPx: Int, longPressMs: Int) {
        if (slopPx >= 0 && longPressMs >= 0) {
            this.slopPx = slopPx
            this.longPressMs = longPressMs
        }
    }

    /** 状态机入口：只收 [Tap2Event]，不落平台类型。 */
    fun handle(event: Tap2Event) {
        when (event) {
            is Tap2Event.Press -> onPress(event)
            Tap2Event.Reset -> onReset()
        }
    }

    private fun onReset() {
        state = Tap2State(Tap2Decision.NONE, 0, 0L, false, "")
        stage = Tap2Stage.Empty
        reason = ""
        lastMark = Tap2Mark.PLAIN
    }

    private fun onPress(e: Tap2Event.Press) {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val durationMs = e.upMs - e.downMs
        if (durationMs <= 0) {
            reject("duration non-positive: $durationMs")
            return
        }
        if (slopPx < 0 || longPressMs < 0) {
            reject("threshold negative")
            return
        }
        val offset = max(absOf(e.upX - e.downX), absOf(e.upY - e.downY))
        val inside = insideRegion(
            x = e.upX,
            y = e.upY,
            regionX = e.regionX,
            regionY = e.regionY,
            regionW = e.regionW,
            regionH = e.regionH,
        )
        val decision = when {
            offset > slopPx -> Tap2Decision.ACCIDENTAL
            durationMs >= longPressMs.toLong() -> Tap2Decision.LONG_PRESS
            else -> Tap2Decision.SINGLE_TAP
        }
        val mark = when (decision) {
            Tap2Decision.ACCIDENTAL -> Tap2Mark.SLID
            Tap2Decision.LONG_PRESS -> Tap2Mark.HOLD
            Tap2Decision.SINGLE_TAP -> Tap2Mark.PLAIN
            Tap2Decision.NONE -> Tap2Mark.PLAIN
        }
        state = Tap2State(
            decision = decision,
            offsetPx = offset,
            durationMs = durationMs,
            insideRegion = inside,
            reason = "",
        )
        reason = ""
        lastMark = mark
        stats = if (decision == Tap2Decision.ACCIDENTAL) {
            stats.copy(clampedCount = stats.clampedCount + 1)
        } else {
            stats.copy(finishedCount = stats.finishedCount + 1)
        }
        stage = if (decision == Tap2Decision.ACCIDENTAL) Tap2Stage.Degraded else Tap2Stage.Ready
    }

    private fun insideRegion(x: Int, y: Int, regionX: Int, regionY: Int, regionW: Int, regionH: Int): Boolean {
        if (regionW <= 0 || regionH <= 0) {
            return false
        }
        val right = regionX.toLong() + regionW.toLong()
        val bottom = regionY.toLong() + regionH.toLong()
        return x.toLong() >= regionX.toLong() && x.toLong() < right &&
            y.toLong() >= regionY.toLong() && y.toLong() < bottom
    }

    private fun reject(msg: String) {
        state = Tap2State(Tap2Decision.NONE, 0, 0L, false, msg)
        stage = Tap2Stage.Failed
        reason = msg
        lastMark = Tap2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun absOf(v: Int): Int = if (v < 0) -v else v
}
