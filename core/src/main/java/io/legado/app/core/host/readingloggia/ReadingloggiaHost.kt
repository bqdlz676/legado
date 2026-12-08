package io.legado.app.core.host.readingloggia

import io.legado.app.core.host.readingloggia.LoggiaMark
import io.legado.app.core.host.readingloggia.LoggiaSpec
import io.legado.app.core.host.readingloggia.LoggiaStage
import io.legado.app.core.host.readingloggia.LoggiaState
import io.legado.app.core.host.readingloggia.ReadingloggiaEvent
import io.legado.app.core.host.readingloggia.ReadingloggiaStats
import kotlin.math.min

/**
 * 阅读凉廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雨天可用度与飘雨
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bayWidthDp 钳到 [300, 1200]，越界计 clamped。
 * - ② eaveOverhangDp 钳到 [0, 500]，越界计 clamped。
 * - ③ rainReady = min(1, 出挑/500×0.8 + (1 − 开间/1200)×0.2)，钳到 [0, 1]。
 * - ④ rainReady < 0.3 时 splashed=true，计 splashed。
 * - ⑤ 同 bay+eave 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / splashed）/ Empty（未设开间）/ Failed。
 */
class ReadingloggiaHost {

    private companion object {
        /** 开间下限（判据①）。 */
        const val BAY_MIN = 300f

        /** 开间上限（判据①）。 */
        const val BAY_MAX = 1200f

        /** 出挑下限（判据②）。 */
        const val EAVE_MIN = 0f

        /** 出挑上限（判据②）。 */
        const val EAVE_MAX = 500f

        /** 可用度归一上限（判据③）。 */
        const val READY_MAX = 1f

        /** 飘雨可用度阈值（判据④，严格小于）。 */
        const val SPLASHED_THRESHOLD = 0.3f
    }

    /** 当前凉廊快照（不可变，外部只读）。 */
    var state: LoggiaState = LoggiaState(
        spec = LoggiaSpec(bayWidthDp = BAY_MIN, eaveOverhangDp = EAVE_MIN),
        rainReady = 0f,
        splashed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LoggiaStage = LoggiaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LoggiaMark = LoggiaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingloggiaStats = ReadingloggiaStats.Empty
        private set

    /** 开间是否已设置；未设置落 Empty（判据⑥）。 */
    private var baySet: Boolean = false

    /** 当前开间（钳制后）。 */
    private var bay: Float = BAY_MIN

    /** 当前出挑（钳制后）。 */
    private var eave: Float = EAVE_MIN

    /** 当前飘雨标记（快照回读；记忆前值供边沿收口，避免同态二次累计）。 */
    private var splashed: Boolean = false

    /** 上一条原始开间；用于判据⑤幂等比对。 */
    private var lastRawBay: Float? = null

    /** 上一条原始出挑；用于判据⑤幂等比对。 */
    private var lastRawEave: Float? = null

    /** 降级置位：发生过 clamped / splashed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingloggiaEvent): LoggiaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingloggiaEvent.SetBay -> onSetBay(event.w)
            is ReadingloggiaEvent.SetEave -> onSetEave(event.o)
            ReadingloggiaEvent.Reset -> onReset()
        }
    }

    private fun onSetBay(w: Float): LoggiaState {
        if (stage == LoggiaStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("开间宽非有限值：$w")
            return state
        }

        val clamped = w < BAY_MIN || w > BAY_MAX
        bay = w.coerceIn(BAY_MIN, BAY_MAX)
        baySet = true
        val idempotent = lastRawBay != null && lastRawEave != null &&
            lastRawBay == w && lastRawEave == eave
        lastRawBay = w
        lastRawEave = eave

        val wasSplashed = splashed
        splashed = computeRainReady() < SPLASHED_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = LoggiaMark.CLAMPED
            }
            splashed && !wasSplashed -> {
                degraded = true
                stats = stats.copy(splashedCount = stats.splashedCount + 1)
                lastMark = LoggiaMark.SPLASHED
            }
            splashed -> {
                degraded = true
                lastMark = LoggiaMark.SPLASHED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = LoggiaMark.IDEMPOTENT
            }
            else -> lastMark = LoggiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetEave(o: Float): LoggiaState {
        if (stage == LoggiaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设开间时出挑动作被拒，快照保持空态。
        if (!baySet) {
            return reject()
        }
        if (o.isNaN() || o.isInfinite()) {
            fail("檐出挑非有限值：$o")
            return state
        }

        val clamped = o < EAVE_MIN || o > EAVE_MAX
        eave = o.coerceIn(EAVE_MIN, EAVE_MAX)
        val idempotent = lastRawBay != null && lastRawEave != null &&
            lastRawBay == bay && lastRawEave == o
        lastRawBay = bay
        lastRawEave = o

        val wasSplashed = splashed
        splashed = computeRainReady() < SPLASHED_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = LoggiaMark.CLAMPED
            }
            splashed && !wasSplashed -> {
                degraded = true
                stats = stats.copy(splashedCount = stats.splashedCount + 1)
                lastMark = LoggiaMark.SPLASHED
            }
            splashed -> {
                degraded = true
                lastMark = LoggiaMark.SPLASHED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = LoggiaMark.IDEMPOTENT
            }
            else -> lastMark = LoggiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LoggiaState {
        bay = BAY_MIN
        eave = EAVE_MIN
        baySet = false
        lastRawBay = null
        lastRawEave = null
        splashed = false
        degraded = false
        stage = LoggiaStage.Empty
        reason = null
        lastMark = LoggiaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == LoggiaStage.Failed) {
            return
        }
        stage = when {
            !baySet -> LoggiaStage.Empty
            degraded -> LoggiaStage.Degraded
            else -> LoggiaStage.Ready
        }
    }

    private fun reject(): LoggiaState {
        lastMark = LoggiaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = LoggiaStage.Failed
        lastMark = LoggiaMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): LoggiaState {
        val ready = computeRainReady()
        state = LoggiaState(
            spec = LoggiaSpec(bayWidthDp = bay, eaveOverhangDp = eave),
            rainReady = ready,
            splashed = splashed,
        )
        return state
    }

    /** 可用度 = min(1, 出挑/500×0.8 + (1 − 开间/1200)×0.2)，钳到 [0, 1]（判据③）。 */
    private fun computeRainReady(): Float {
        val eaveTerm = eave / EAVE_MAX * 0.8f
        val bayTerm = (1f - bay / BAY_MAX) * 0.2f
        return min(READY_MAX, (eaveTerm + bayTerm).coerceIn(0f, READY_MAX))
    }
}
