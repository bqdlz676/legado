package io.legado.app.core.host.shelfreturn

import io.legado.app.core.host.shelfreturn.ReturnSpec
import io.legado.app.core.host.shelfreturn.ReturnState
import io.legado.app.core.host.shelfreturn.ShelfreturnEvent
import io.legado.app.core.host.shelfreturn.ShelfreturnMark
import io.legado.app.core.host.shelfreturn.ShelfreturnStage
import io.legado.app.core.host.shelfreturn.ShelfreturnStats
import kotlin.math.min

/**
 * 回纹边饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，回环数 / 线宽钳制、
 * 往复节律折算与断线判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① loopCount 钳到 [2, 60]，越界计 clamped。
 * - ② lineWidthMm 钳到 [0.5, 6]，越界计 clamped。
 * - ③ cadence = min(1, 回环数/60×0.6 + 线宽/6×0.4)，钳到 [0, 1]。
 * - ④ lineWidthMm < 1f 时 broken=true，计 broken。
 * - ⑤ 同环同宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / broken）/ Empty（未设回环）/ Failed。
 */
class ShelfreturnHost {

    private companion object {
        /** 回环数下限（判据①）。 */
        const val LOOP_MIN = 2

        /** 回环数上限（判据①）。 */
        const val LOOP_MAX = 60

        /** 回环数折算基准：60 环时回环项为 1（判据③）。 */
        const val LOOP_BASE = 60f

        /** 线宽下限（毫米，判据②）。 */
        const val WIDTH_MIN = 0.5f

        /** 线宽上限（毫米，判据②）。 */
        const val WIDTH_MAX = 6f

        /** 线宽折算基准：6mm 时线宽项为 1（判据③）。 */
        const val WIDTH_BASE = 6f

        /** 回环项权重（判据③）。 */
        const val LOOP_WEIGHT = 0.6f

        /** 线宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.4f

        /** 往复节律下限（判据③）。 */
        const val CADENCE_MIN = 0f

        /** 往复节律上限（判据③）。 */
        const val CADENCE_MAX = 1f

        /** 断线闸门：线宽严格小于 1mm 才计入（判据④）。 */
        const val BROKEN_GATE = 1f
    }

    /** 当前回纹快照（不可变，外部只读）。 */
    var state: ReturnState = ReturnState(
        spec = ReturnSpec(loopCount = LOOP_MIN, lineWidthMm = WIDTH_MIN),
        cadence = 0f,
        broken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfreturnStage = ShelfreturnStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfreturnMark = ShelfreturnMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfreturnStats = ShelfreturnStats.Empty
        private set

    /** 当前回环数（已钳制）。 */
    private var loops: Int = LOOP_MIN

    /** 当前线宽（已钳制）。 */
    private var width: Float = WIDTH_MIN

    /** 是否已设回环数（判据⑥ Empty 口径）。 */
    private var loopsKnown: Boolean = false

    /** 当前断线标记（快照回读）。 */
    private var broken: Boolean = false

    /** 当前往复节律（快照回读）。 */
    private var cadence: Float = 0f

    /** 上一条原始回环数；用于判据⑤幂等比对。 */
    private var rawLoops: Int? = null

    /** 上一条原始线宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 降级置位：发生过 clamped / broken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfreturnEvent): ReturnState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfreturnEvent.SetLoops -> onSetLoops(event.n)
            is ShelfreturnEvent.SetWidth -> onSetWidth(event.w)
            ShelfreturnEvent.Reset -> onReset()
        }
    }

    private fun onSetLoops(n: Int): ReturnState {
        if (stage == ShelfreturnStage.Failed) {
            return reject()
        }
        loopsKnown = true

        // 判据⑤：连续同环同宽幂等，早退不改状态，避免重复累加断线 / 钳制计数。
        val idempotent = rawLoops != null && rawLoops == n && rawWidth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfreturnMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LOOP_MIN || n > LOOP_MAX
        loops = n.coerceIn(LOOP_MIN, LOOP_MAX)
        rawLoops = n

        recomputeCadence()
        // 断线由线宽闸门判定：回环事件只回读快照标记，不重复累计断线计数，避免同态双计。
        broken = width < BROKEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfreturnMark.CLAMPED
            }
            broken -> {
                degraded = true
                stats = stats.copy(brokenCount = stats.brokenCount + 1)
                lastMark = ShelfreturnMark.BROKEN
            }
            else -> lastMark = ShelfreturnMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWidth(w: Float): ReturnState {
        if (stage == ShelfreturnStage.Failed) {
            return reject()
        }
        // 判据⑥：未设回环数时线宽上报被拒，快照保持 Empty。
        if (!loopsKnown) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("线宽非有限值：$w")
            return state
        }

        // 判据⑤：连续同宽同环幂等，早退不改状态。
        val idempotent = rawLoops != null && rawWidth != null && rawWidth == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfreturnMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w

        recomputeCadence()
        broken = width < BROKEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfreturnMark.CLAMPED
            }
            broken -> {
                degraded = true
                stats = stats.copy(brokenCount = stats.brokenCount + 1)
                lastMark = ShelfreturnMark.BROKEN
            }
            else -> lastMark = ShelfreturnMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：往复节律 = min(1, 回环数/60×0.6 + 线宽/6×0.4)，再钳到 [0, 1]。 */
    private fun recomputeCadence() {
        val loopPart = loops.toFloat() / LOOP_BASE * LOOP_WEIGHT
        val widthPart = width / WIDTH_BASE * WIDTH_WEIGHT
        val rawCadence = loopPart + widthPart
        cadence = min(CADENCE_MAX, rawCadence.coerceIn(CADENCE_MIN, CADENCE_MAX))
    }

    private fun onReset(): ReturnState {
        loops = LOOP_MIN
        width = WIDTH_MIN
        loopsKnown = false
        broken = false
        cadence = 0f
        rawLoops = null
        rawWidth = null
        degraded = false
        stage = ShelfreturnStage.Empty
        reason = null
        lastMark = ShelfreturnMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfreturnStage.Failed) {
            return
        }
        stage = when {
            !loopsKnown -> ShelfreturnStage.Empty
            degraded -> ShelfreturnStage.Degraded
            else -> ShelfreturnStage.Ready
        }
    }

    private fun reject(): ReturnState {
        lastMark = ShelfreturnMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfreturnStage.Failed
        lastMark = ShelfreturnMark.INVALID
    }

    private fun publish(): ReturnState {
        state = ReturnState(
            spec = ReturnSpec(loopCount = loops, lineWidthMm = width),
            cadence = cadence,
            broken = broken,
        )
        return state
    }
}
