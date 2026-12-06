package io.legado.app.core.host.bookcorner

import io.legado.app.core.host.bookcorner.BookcornerEvent
import io.legado.app.core.host.bookcorner.BookcornerMark
import io.legado.app.core.host.bookcorner.BookcornerStage
import io.legado.app.core.host.bookcorner.BookcornerStats
import io.legado.app.core.host.bookcorner.CornerSpec
import io.legado.app.core.host.bookcorner.CornerState

/**
 * 书角折页状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，折角与标记
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① angleDeg 钳到 [0, 180]，越界计 clamped。
 * - ② 已标记时角度强制 180（完全翻折），计 forced。
 * - ③ 无书况信息时 foldable=false 且角度恒 0，事件被拒计 rejected。
 * - ④ 角度为 0 时 marked 一律回落 false，计 cleared。
 * - ⑤ 连续相同角度幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / forced / cleared）/ Empty（无书况）/ Failed。
 */
class BookcornerHost {

    private companion object {
        /** 折角角度下限（判据①）。 */
        const val ANGLE_MIN = 0f

        /** 折角角度上限（判据①②）。 */
        const val ANGLE_MAX = 180f

        /** 完全翻折角（判据②）。 */
        const val FULL_FOLD = 180f
    }

    /** 当前折角快照（不可变，外部只读）。 */
    var state: CornerState = CornerState(spec = CornerSpec(angleDeg = 0f, marked = false), foldable = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookcornerStage = BookcornerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookcornerMark = BookcornerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookcornerStats = BookcornerStats.Empty
        private set

    /** 当前折角角度。 */
    private var angleDeg: Float = 0f

    /** 当前标记状态。 */
    private var marked: Boolean = false

    /** 是否已携入书况信息（判据③ Empty 口径）。 */
    private var conditionKnown: Boolean = false

    /** 当前是否可翻折（判据③）。 */
    private var foldable: Boolean = false

    /** 上一条原始角度；用于判据⑤幂等比对。 */
    private var lastRawAngle: Float? = null

    /** 降级置位：发生过 clamped / forced / cleared 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BookcornerEvent): CornerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BookcornerEvent.SetAngle -> onSetAngle(event.deg)
            is BookcornerEvent.SetMarked -> onSetMarked(event.flag)
            is BookcornerEvent.Reset -> onReset()
        }
    }

    private fun onSetAngle(deg: Float): CornerState {
        if (stage == BookcornerStage.Failed) {
            return reject()
        }
        if (deg.isNaN() || deg.isInfinite()) {
            fail("折角角度非有限值：$deg")
            return state
        }
        // 首条携入书况信息的角度事件落地后，书况视为已知。
        conditionKnown = true

        // 判据⑤：连续相同角度幂等，不改状态。
        if (lastRawAngle != null && lastRawAngle == deg) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BookcornerMark.IDEMPOTENT
            return publish()
        }

        val clamped = deg < ANGLE_MIN || deg > ANGLE_MAX
        val clampedAngle = deg.coerceIn(ANGLE_MIN, ANGLE_MAX)

        val forced = marked && clampedAngle != FULL_FOLD
        val nextAngle = if (marked) FULL_FOLD else clampedAngle
        val cleared = nextAngle == ANGLE_MIN && marked
        val nextMarked = if (nextAngle == ANGLE_MIN) false else marked

        angleDeg = nextAngle
        marked = nextMarked
        foldable = nextAngle > ANGLE_MIN
        lastRawAngle = deg

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (forced) {
            degraded = true
            stats = stats.copy(forcedCount = stats.forcedCount + 1)
        }
        if (cleared) {
            degraded = true
            stats = stats.copy(clearedCount = stats.clearedCount + 1)
        }
        lastMark = when {
            forced -> BookcornerMark.FORCED
            cleared -> BookcornerMark.CLEARED
            clamped -> BookcornerMark.CLAMPED
            else -> BookcornerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMarked(flag: Boolean): CornerState {
        if (stage == BookcornerStage.Failed) {
            return reject()
        }
        // 判据③：无书况信息时标记动作被拒，快照 foldable=false、角度恒 0。
        if (!conditionKnown) {
            return reject()
        }

        var nextMarked = flag
        var forced = false
        var cleared = false
        if (angleDeg == ANGLE_MIN) {
            // 判据④：角度为 0，标记一律回落 false。
            nextMarked = false
            cleared = true
        } else if (nextMarked) {
            // 判据②：已标记强制完全翻折。
            forced = angleDeg != FULL_FOLD
            if (forced) {
                angleDeg = FULL_FOLD
            }
        }
        marked = nextMarked
        foldable = angleDeg > ANGLE_MIN

        if (forced) {
            degraded = true
            stats = stats.copy(forcedCount = stats.forcedCount + 1)
        }
        if (cleared) {
            degraded = true
            stats = stats.copy(clearedCount = stats.clearedCount + 1)
        }
        lastMark = when {
            forced -> BookcornerMark.FORCED
            cleared -> BookcornerMark.CLEARED
            else -> BookcornerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CornerState {
        angleDeg = 0f
        marked = false
        conditionKnown = false
        foldable = false
        lastRawAngle = null
        degraded = false
        stage = BookcornerStage.Empty
        reason = null
        lastMark = BookcornerMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == BookcornerStage.Failed) {
            return
        }
        stage = when {
            !conditionKnown -> BookcornerStage.Empty
            degraded -> BookcornerStage.Degraded
            else -> BookcornerStage.Ready
        }
    }

    private fun reject(): CornerState {
        lastMark = BookcornerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BookcornerStage.Failed
        lastMark = BookcornerMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): CornerState {
        state = CornerState(spec = CornerSpec(angleDeg = angleDeg, marked = marked), foldable = foldable)
        return state
    }
}
