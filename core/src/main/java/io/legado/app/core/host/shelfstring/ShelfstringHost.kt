package io.legado.app.core.host.shelfstring

import io.legado.app.core.host.shelfstring.ShelfstringEvent
import io.legado.app.core.host.shelfstring.ShelfstringMark
import io.legado.app.core.host.shelfstring.ShelfstringStage
import io.legado.app.core.host.shelfstring.ShelfstringStats
import io.legado.app.core.host.shelfstring.StringSpec
import io.legado.app.core.host.shelfstring.StringState
import kotlin.math.min

/**
 * 拉线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，抗摆动与松弛
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① wireDiameterMm 钳到 [0.5, 4]，越界计 clamped。
 * - ② tensionN 钳到 [0, 200]，越界计 clamped。
 * - ③ antiSway = min(1, 线径/4 × 0.4 + 张力/200 × 0.6)，钳到 [0, 1]。
 * - ④ tensionN < 30 时 slack=true，计 slack。
 * - ⑤ 同 diameter+tension 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / slack）/ Empty（未设线径）/ Failed。
 */
class ShelfstringHost {

    private companion object {
        /** 线径下限（判据①）。 */
        const val DIAMETER_MIN = 0.5f

        /** 线径上限（判据①）。 */
        const val DIAMETER_MAX = 4f

        /** 张力下限（判据②）。 */
        const val TENSION_MIN = 0f

        /** 张力上限（判据②）。 */
        const val TENSION_MAX = 200f

        /** 抗摆动归一上限（判据③）。 */
        const val SWAY_MAX = 1f

        /** 松弛张力阈值（判据④，严格小于）。 */
        const val SLACK_THRESHOLD = 30f
    }

    /** 当前拉线快照（不可变，外部只读）。 */
    var state: StringState = StringState(
        spec = StringSpec(wireDiameterMm = DIAMETER_MIN, tensionN = TENSION_MIN),
        antiSway = 0f,
        slack = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfstringStage = ShelfstringStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfstringMark = ShelfstringMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfstringStats = ShelfstringStats.Empty
        private set

    /** 线径是否已设置；未设置落 Empty（判据⑥）。 */
    private var diameterSet: Boolean = false

    /** 当前线径（钳制后）。 */
    private var diameter: Float = DIAMETER_MIN

    /** 当前张力（钳制后）。 */
    private var tension: Float = TENSION_MIN

    /** 上一条原始线径；用于判据⑤幂等比对。 */
    private var lastRawDiameter: Float? = null

    /** 上一条原始张力；用于判据⑤幂等比对。 */
    private var lastRawTension: Float? = null

    /** 降级置位：发生过 clamped / slack 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfstringEvent): StringState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfstringEvent.SetDiameter -> onSetDiameter(event.d)
            is ShelfstringEvent.SetTension -> onSetTension(event.t)
            ShelfstringEvent.Reset -> onReset()
        }
    }

    private fun onSetDiameter(d: Float): StringState {
        if (stage == ShelfstringStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("线径非有限值：$d")
            return state
        }

        val clamped = d < DIAMETER_MIN || d > DIAMETER_MAX
        diameter = d.coerceIn(DIAMETER_MIN, DIAMETER_MAX)
        diameterSet = true
        val idempotent = lastRawDiameter != null && lastRawTension != null &&
            lastRawDiameter == d && lastRawTension == tension
        lastRawDiameter = d
        lastRawTension = tension

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfstringMark.CLAMPED
            }
            tension < SLACK_THRESHOLD -> {
                degraded = true
                stats = stats.copy(slackCount = stats.slackCount + 1)
                lastMark = ShelfstringMark.SLACK
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfstringMark.IDEMPOTENT
            }
            else -> lastMark = ShelfstringMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTension(t: Float): StringState {
        if (stage == ShelfstringStage.Failed) {
            return reject()
        }
        // 判据⑥：未设线径时张力动作被拒，快照保持空态。
        if (!diameterSet) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("张力非有限值：$t")
            return state
        }

        val clamped = t < TENSION_MIN || t > TENSION_MAX
        tension = t.coerceIn(TENSION_MIN, TENSION_MAX)
        val idempotent = lastRawDiameter != null && lastRawTension != null &&
            lastRawDiameter == diameter && lastRawTension == t
        lastRawDiameter = diameter
        lastRawTension = t

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfstringMark.CLAMPED
            }
            tension < SLACK_THRESHOLD -> {
                degraded = true
                stats = stats.copy(slackCount = stats.slackCount + 1)
                lastMark = ShelfstringMark.SLACK
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfstringMark.IDEMPOTENT
            }
            else -> lastMark = ShelfstringMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): StringState {
        diameter = DIAMETER_MIN
        tension = TENSION_MIN
        diameterSet = false
        lastRawDiameter = null
        lastRawTension = null
        degraded = false
        stage = ShelfstringStage.Empty
        reason = null
        lastMark = ShelfstringMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfstringStage.Failed) {
            return
        }
        stage = when {
            !diameterSet -> ShelfstringStage.Empty
            degraded -> ShelfstringStage.Degraded
            else -> ShelfstringStage.Ready
        }
    }

    private fun reject(): StringState {
        lastMark = ShelfstringMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfstringStage.Failed
        lastMark = ShelfstringMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): StringState {
        val antiSway = computeAntiSway()
        state = StringState(
            spec = StringSpec(wireDiameterMm = diameter, tensionN = tension),
            antiSway = antiSway,
            slack = tension < SLACK_THRESHOLD,
        )
        return state
    }

    /** 抗摆动 = min(1, 线径/4×0.4 + 张力/200×0.6)，钳到 [0, 1]（判据③）。 */
    private fun computeAntiSway(): Float {
        val diameterTerm = diameter / DIAMETER_MAX * 0.4f
        val tensionTerm = tension / TENSION_MAX * 0.6f
        return min(SWAY_MAX, (diameterTerm + tensionTerm).coerceIn(0f, SWAY_MAX))
    }
}
