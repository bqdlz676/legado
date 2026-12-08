package io.legado.app.core.host.shelfspine

import io.legado.app.core.host.shelfspine.SpineSpec
import io.legado.app.core.host.shelfspine.SpineState
import io.legado.app.core.host.shelfspine.ShelfspineEvent
import io.legado.app.core.host.shelfspine.ShelfspineMark
import io.legado.app.core.host.shelfspine.ShelfspineStage
import io.legado.app.core.host.shelfspine.ShelfspineStats
import kotlin.math.min

/**
 * 书架书脊面状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间距钳制、
 * 识别率折算与难寻判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① spineGapMm 钳到 [0, 40]，越界计 clamped。
 * - ② tiltDeg 钳到 [0, 30]，越界计 clamped。
 * - ③ recognizability = min(1, (1 − gap/40) × 0.6 + (1 − tilt/30) × 0.4)，钳到 [0,1]。
 * - ④ recognizability < 0.3 时 hardToFind=true，计 hardToFind。
 * - ⑤ 同间距同倾角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / hardToFind）/ Empty（未设间距）/ Failed。
 */
class ShelfspineHost {

    private companion object {
        /** 间距下限（判据①）。 */
        const val GAP_MIN = 0f

        /** 间距上限（判据①）。 */
        const val GAP_MAX = 40f

        /** 倾角下限（判据②）。 */
        const val TILT_MIN = 0f

        /** 倾角上限（判据②）。 */
        const val TILT_MAX = 30f

        /** 难寻阈值：识别率低于该值判难寻（判据④）。 */
        const val HARD_FIND = 0.3f
    }

    /** 当前书脊快照（不可变，外部只读）。 */
    var state: SpineState = SpineState(
        spec = SpineSpec(spineGapMm = 0f, tiltDeg = 0f),
        recognizability = 0f,
        hardToFind = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfspineStage = ShelfspineStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfspineMark = ShelfspineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfspineStats = ShelfspineStats.Empty
        private set

    /** 当前间距（已钳制）。 */
    private var gapMm: Float = 0f

    /** 当前倾角（已钳制）。 */
    private var tiltDeg: Float = 0f

    /** 是否已设间距（判据⑥ Empty 口径）。 */
    private var gapKnown: Boolean = false

    /** 当前难寻标记（快照回读）。 */
    private var hardToFind: Boolean = false

    /** 当前识别率（快照回读）。 */
    private var recognizability: Float = 0f

    /** 上一条原始间距；用于判据⑤幂等比对。 */
    private var rawGap: Float? = null

    /** 上一条原始倾角；用于判据⑤幂等比对。 */
    private var rawTilt: Float? = null

    /** 降级置位：发生过 clamped / hardToFind 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 难寻边沿记忆：仅 false→true 新进入难寻累计 hardToFindCount，延续态后续事件只回读不重复累计。 */
    private var wasHard: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfspineEvent): SpineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfspineEvent.SetGap -> onSetGap(event.g)
            is ShelfspineEvent.SetTilt -> onSetTilt(event.t)
            ShelfspineEvent.Reset -> onReset()
        }
    }

    private fun onSetGap(g: Float): SpineState {
        if (stage == ShelfspineStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("间距非有限值：$g")
            return state
        }
        gapKnown = true

        // 判据⑤：连续同间距同倾角幂等，早退不改状态，避免重复累加难寻 / 钳制计数。
        val idempotent = rawGap != null && rawGap == g && rawTilt != null && rawTilt == tiltDeg
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfspineMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        gapMm = g.coerceIn(GAP_MIN, GAP_MAX)
        rawGap = g
        rawTilt = tiltDeg

        recomputeRec()
        hardToFind = recognizability < HARD_FIND
        if (hardToFind) degraded = true
        if (hardToFind && !wasHard) {
            stats = stats.copy(hardToFindCount = stats.hardToFindCount + 1)
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfspineMark.CLAMPED
            }
            hardToFind -> lastMark = ShelfspineMark.HARDFIND
            else -> lastMark = ShelfspineMark.PLAIN
        }
        wasHard = hardToFind
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTilt(t: Float): SpineState {
        if (stage == ShelfspineStage.Failed) {
            return reject()
        }
        // 判据⑥：未设间距时倾角上报被拒，快照保持 Empty。
        if (!gapKnown) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("倾角非有限值：$t")
            return state
        }

        // 判据⑤：连续同倾角同间距幂等，早退不改状态。
        val idempotent = rawGap != null && rawTilt != null && rawTilt == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfspineMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TILT_MIN || t > TILT_MAX
        tiltDeg = t.coerceIn(TILT_MIN, TILT_MAX)
        rawTilt = t

        recomputeRec()
        hardToFind = recognizability < HARD_FIND
        if (hardToFind) degraded = true
        if (hardToFind && !wasHard) {
            stats = stats.copy(hardToFindCount = stats.hardToFindCount + 1)
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfspineMark.CLAMPED
            }
            hardToFind -> lastMark = ShelfspineMark.HARDFIND
            else -> lastMark = ShelfspineMark.PLAIN
        }
        wasHard = hardToFind
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SpineState {
        gapMm = 0f
        tiltDeg = 0f
        gapKnown = false
        hardToFind = false
        recognizability = 0f
        rawGap = null
        rawTilt = null
        wasHard = false
        degraded = false
        stage = ShelfspineStage.Empty
        reason = null
        lastMark = ShelfspineMark.PLAIN
        return publish()
    }

    /** 判据③：识别率 = min(1, (1 − gap/40) × 0.6 + (1 − tilt/30) × 0.4)，再钳到 [0,1]。 */
    private fun recomputeRec() {
        val gapPart = (1f - gapMm / GAP_MAX) * 0.6f
        val tiltPart = (1f - tiltDeg / TILT_MAX) * 0.4f
        recognizability = min(1f, gapPart + tiltPart).coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ShelfspineStage.Failed) {
            return
        }
        stage = when {
            !gapKnown -> ShelfspineStage.Empty
            degraded -> ShelfspineStage.Degraded
            else -> ShelfspineStage.Ready
        }
    }

    private fun reject(): SpineState {
        lastMark = ShelfspineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfspineStage.Failed
        lastMark = ShelfspineMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): SpineState {
        state = SpineState(
            spec = SpineSpec(spineGapMm = gapMm, tiltDeg = tiltDeg),
            recognizability = recognizability,
            hardToFind = hardToFind,
        )
        return state
    }
}
