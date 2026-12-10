package io.legado.app.core.host.bookclasp

import io.legado.app.core.host.bookclasp.BookclaspEvent
import io.legado.app.core.host.bookclasp.BookclaspMark
import io.legado.app.core.host.bookclasp.BookclaspStage
import io.legado.app.core.host.bookclasp.BookclaspStats
import io.legado.app.core.host.bookclasp.ClaspSpec
import io.legado.app.core.host.bookclasp.ClaspState

/**
 * 书扣状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，长度 / 张力钳制与
 * 卡滞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tongueMm 钳到 [4, 40] mm，计 clamped。
 * - ② tension 钳到 [0, 1]，计 clamped。
 * - ③ angleDeg = 30 + tension × 120，钳到 [30, 150]。
 * - ④ tension > 0.85 时 smooth=false（太紧卡滞），计 stiff。
 * - ⑤ Clasp 在未设扣舌时被拒，计 rejected。
 * - ⑥ 四态 Ready / Degraded（clamped / stiff）/ Empty（未设扣舌）/ Failed。
 */
class BookclaspHost {

    private companion object {
        /** 扣舌长度下限 mm（判据①）。 */
        const val TONGUE_MIN = 4f

        /** 扣舌长度上限 mm（判据①）。 */
        const val TONGUE_MAX = 40f

        /** 张力下限（判据②）。 */
        const val TENSION_MIN = 0f

        /** 张力上限（判据②）。 */
        const val TENSION_MAX = 1f

        /** 角度下限（判据③）。 */
        const val ANGLE_MIN = 30f

        /** 角度上限（判据③）。 */
        const val ANGLE_MAX = 150f

        /** 角度基线（判据③）。 */
        const val ANGLE_BASE = 30f

        /** 单位张力折合角度（判据③）。 */
        const val ANGLE_PER_TENSION = 120f

        /** 卡滞阈值：张力严格大于此值判 stiff（判据④）。 */
        const val STIFF_AT = 0.85f
    }

    /** 当前书扣快照（不可变，外部只读）；未设扣舌时规格为零值。 */
    var state: ClaspState = ClaspState(ClaspSpec(tongueMm = 0f, tension = 0f), angleDeg = ANGLE_BASE, smooth = true)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookclaspStage = BookclaspStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookclaspMark = BookclaspMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookclaspStats = BookclaspStats.Empty
        private set

    /** 当前扣舌长度 mm；null 表示未设扣舌（Empty）。 */
    private var tongue: Float? = null

    /** 当前张力（判据②）。 */
    private var tension: Float = 0f

    /** 是否已设过扣舌；未设落 Empty（判据⑥）。 */
    private var tongueSet: Boolean = false

    /** 降级置位：发生过 clamped / stiff 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，钳制与卡滞口径只此一处。 */
    fun dispatch(event: BookclaspEvent): ClaspState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookclaspEvent.SetTongue -> onSetTongue(event.v)
            is BookclaspEvent.SetTension -> onSetTension(event.v)
            is BookclaspEvent.Clasp -> onClasp()
            is BookclaspEvent.Reset -> onReset()
        }
    }

    private fun onSetTongue(raw: Float): ClaspState {
        if (stage == BookclaspStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("扣舌长度含非有限浮点值：$raw")
            return state
        }
        val clamped = raw < TONGUE_MIN || raw > TONGUE_MAX
        tongue = raw.coerceIn(TONGUE_MIN, TONGUE_MAX)
        tongueSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) BookclaspMark.CLAMPED else BookclaspMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTension(raw: Float): ClaspState {
        if (stage == BookclaspStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("张力含非有限浮点值：$raw")
            return state
        }
        val clamped = raw < TENSION_MIN || raw > TENSION_MAX
        tension = raw.coerceIn(TENSION_MIN, TENSION_MAX)
        val stiff = tension > STIFF_AT
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (stiff) {
            degraded = true
            stats = stats.copy(stiffCount = stats.stiffCount + 1)
        }
        lastMark = when {
            stiff -> BookclaspMark.STIFF
            clamped -> BookclaspMark.CLAMPED
            else -> BookclaspMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onClasp(): ClaspState {
        if (stage == BookclaspStage.Failed) {
            return reject()
        }
        // 判据⑤：未设扣舌时扣合校验被拒。
        if (!tongueSet) {
            return reject()
        }
        lastMark = BookclaspMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ClaspState {
        tongue = null
        tension = 0f
        tongueSet = false
        degraded = false
        reason = null
        stage = BookclaspStage.Empty
        lastMark = BookclaspMark.PLAIN
        return publish()
    }

    /** 扣合角度：30 + 张力 × 120，钳到 [30, 150]（判据③）。 */
    private fun angleOf(): Float {
        val raw = ANGLE_BASE + tension * ANGLE_PER_TENSION
        return raw.coerceIn(ANGLE_MIN, ANGLE_MAX)
    }

    /** 顺畅度：张力不超过 0.85 为顺畅，严格大于才卡滞（判据④）。 */
    private fun smoothOf(): Boolean = tension <= STIFF_AT

    private fun refreshStage() {
        if (stage == BookclaspStage.Failed) {
            return
        }
        stage = when {
            !tongueSet -> BookclaspStage.Empty
            degraded -> BookclaspStage.Degraded
            else -> BookclaspStage.Ready
        }
    }

    private fun reject(): ClaspState {
        lastMark = BookclaspMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BookclaspStage.Failed
        lastMark = BookclaspMark.INVALID
    }

    private fun publish(): ClaspState {
        val spec = ClaspSpec(tongueMm = tongue ?: 0f, tension = tension)
        state = ClaspState(spec = spec, angleDeg = angleOf(), smooth = smoothOf())
        return state
    }
}
