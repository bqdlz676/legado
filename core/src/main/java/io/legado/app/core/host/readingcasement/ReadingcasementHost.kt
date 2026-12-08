package io.legado.app.core.host.readingcasement

import io.legado.app.core.host.readingcasement.CasementSpec
import io.legado.app.core.host.readingcasement.CasementState
import io.legado.app.core.host.readingcasement.ReadingcasementEvent
import io.legado.app.core.host.readingcasement.ReadingcasementMark
import io.legado.app.core.host.readingcasement.ReadingcasementStage
import io.legado.app.core.host.readingcasement.ReadingcasementStats
import kotlin.math.min

/**
 * 窗扇状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，通风与逆光
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sashWidthDp 钳到 [300, 1200]，越界计 clamped。
 * - ② openAngleDeg 钳到 [0, 90]，越界计 clamped。
 * - ③ ventilation = min(1, 扇宽/1200 × 0.4 + 角度/90 × 0.6)，钳到 [0, 1]。
 * - ④ openAngleDeg < 15 时 backlit=true，计 backlit。
 * - ⑤ 同 width+angle 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / backlit）/ Empty（未设扇宽）/ Failed。
 */
class ReadingcasementHost {

    private companion object {
        /** 扇宽下限（判据①）。 */
        const val WIDTH_MIN = 300f

        /** 扇宽上限（判据①）。 */
        const val WIDTH_MAX = 1200f

        /** 角度下限（判据②）。 */
        const val ANGLE_MIN = 0f

        /** 角度上限（判据②）。 */
        const val ANGLE_MAX = 90f

        /** 通风归一上限（判据③）。 */
        const val VENT_MAX = 1f

        /** 逆光角度阈值（判据④，严格小于）。 */
        const val BACKLIT_GATE = 15f
    }

    /** 当前窗扇快照（不可变，外部只读）。 */
    var state: CasementState = CasementState(
        spec = CasementSpec(sashWidthDp = WIDTH_MIN, openAngleDeg = ANGLE_MIN),
        ventilation = 0f,
        backlit = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcasementStage = ReadingcasementStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcasementMark = ReadingcasementMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcasementStats = ReadingcasementStats.Empty
        private set

    /** 扇宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var widthSet: Boolean = false

    /** 开启角是否已设置；未设前逆光标记不按默认 0 误判（次维齐套守卫）。 */
    private var angleSet: Boolean = false

    /** 当前扇宽（钳制后）。 */
    private var width: Float = WIDTH_MIN

    /** 当前角度（钳制后）。 */
    private var angle: Float = ANGLE_MIN

    /** 上一条原始扇宽；用于判据⑤幂等比对。 */
    private var lastRawWidth: Float? = null

    /** 上一条原始角度；用于判据⑤幂等比对。 */
    private var lastRawAngle: Float? = null

    /** 当前逆光标记（快照回读）。 */
    private var backlit: Boolean = false

    /** 降级置位：发生过 clamped / backlit 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcasementEvent): CasementState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcasementEvent.SetWidth -> onSetWidth(event.w)
            is ReadingcasementEvent.SetAngle -> onSetAngle(event.a)
            ReadingcasementEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): CasementState {
        if (stage == ReadingcasementStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("扇宽非有限值：$w")
            return state
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        widthSet = true
        val idempotent = lastRawWidth != null && lastRawAngle != null &&
            lastRawWidth == w && lastRawAngle == angle
        lastRawWidth = w
        lastRawAngle = angle

        val wasBacklit = backlit
        val backlitNow = angleSet && angle < BACKLIT_GATE
        backlit = backlitNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcasementMark.CLAMPED
            }
            backlitNow -> {
                degraded = true
                if (!wasBacklit) {
                    stats = stats.copy(backlitCount = stats.backlitCount + 1)
                }
                lastMark = ReadingcasementMark.BACKLIT
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingcasementMark.IDEMPOTENT
            }
            else -> lastMark = ReadingcasementMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetAngle(a: Float): CasementState {
        if (stage == ReadingcasementStage.Failed) {
            return reject()
        }
        // 判据⑥：未设扇宽时角度动作被拒，快照保持空态。
        if (!widthSet) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("开启角非有限值：$a")
            return state
        }

        val clamped = a < ANGLE_MIN || a > ANGLE_MAX
        angle = a.coerceIn(ANGLE_MIN, ANGLE_MAX)
        angleSet = true
        val idempotent = lastRawWidth != null && lastRawAngle != null &&
            lastRawWidth == width && lastRawAngle == a
        lastRawWidth = width
        lastRawAngle = a

        val wasBacklit = backlit
        val backlitNow = angle < BACKLIT_GATE
        backlit = backlitNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcasementMark.CLAMPED
            }
            backlitNow -> {
                degraded = true
                if (!wasBacklit) {
                    stats = stats.copy(backlitCount = stats.backlitCount + 1)
                }
                lastMark = ReadingcasementMark.BACKLIT
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingcasementMark.IDEMPOTENT
            }
            else -> lastMark = ReadingcasementMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): CasementState {
        width = WIDTH_MIN
        angle = ANGLE_MIN
        widthSet = false
        angleSet = false
        lastRawWidth = null
        lastRawAngle = null
        backlit = false
        degraded = false
        stage = ReadingcasementStage.Empty
        reason = null
        lastMark = ReadingcasementMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcasementStage.Failed) {
            return
        }
        stage = when {
            !widthSet -> ReadingcasementStage.Empty
            degraded -> ReadingcasementStage.Degraded
            else -> ReadingcasementStage.Ready
        }
    }

    private fun reject(): CasementState {
        lastMark = ReadingcasementMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingcasementStage.Failed
        lastMark = ReadingcasementMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): CasementState {
        // 未设态下发显式空快照：派生通风量归 0、坏布尔 false；统计字段保留不清零。
        val ventilation = if (widthSet) computeVentilation() else 0f
        state = CasementState(
            spec = CasementSpec(sashWidthDp = width, openAngleDeg = angle),
            ventilation = ventilation,
            backlit = widthSet && angleSet && backlit,
        )
        return state
    }

    /** 通风 = min(1, 扇宽/1200×0.4 + 角度/90×0.6)，钳到 [0, 1]（判据③）。 */
    private fun computeVentilation(): Float {
        val widthTerm = width / WIDTH_MAX * 0.4f
        val angleTerm = angle / ANGLE_MAX * 0.6f
        return min(VENT_MAX, (widthTerm + angleTerm).coerceIn(0f, VENT_MAX))
    }
}
