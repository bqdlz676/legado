package io.legado.app.core.host.readingmisericord

import io.legado.app.core.host.readingmisericord.MisericordSpec
import io.legado.app.core.host.readingmisericord.MisericordState
import io.legado.app.core.host.readingmisericord.ReadingmisericordEvent
import io.legado.app.core.host.readingmisericord.ReadingmisericordMark
import io.legado.app.core.host.readingmisericord.ReadingmisericordStage
import io.legado.app.core.host.readingmisericord.ReadingmisericordStats
import kotlin.math.min

/**
 * 怜座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座宽 / 倚靠角钳制、
 * 耐受折算与麻木判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatWidthMm 钳到 [120, 520]，越界计 clamped。
 * - ② reclineDeg 钳到 [0, 45]，越界计 clamped。
 * - ③ endurance = min(1, 座宽/520×0.55 + 倚靠/45×0.45)，钳到 [0, 1]。
 * - ④ seatWidthMm < 200 时 numbed=true，计 numbed。
 * - ⑤ 同座宽同倚靠幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / numbed）/ Empty（未设座宽）/ Failed。
 */
class ReadingmisericordHost {

    private companion object {
        /** 座宽下限（毫米，判据①）。 */
        const val WIDTH_MIN = 120f

        /** 座宽上限（毫米，判据①）。 */
        const val WIDTH_MAX = 520f

        /** 倚靠角下限（度，判据②）。 */
        const val RECLINE_MIN = 0

        /** 倚靠角上限（度，判据②）。 */
        const val RECLINE_MAX = 45

        /** 座宽满档基准：520mm 时座宽项为 1（判据③）。 */
        const val WIDTH_FULL = 520f

        /** 倚靠满档基准：45 度时倚靠项为 1（判据③）。 */
        const val RECLINE_FULL = 45f

        /** 座宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.55f

        /** 倚靠项权重（判据③）。 */
        const val RECLINE_WEIGHT = 0.45f

        /** 耐受下限（判据③）。 */
        const val ENDURANCE_MIN = 0f

        /** 耐受上限（判据③）。 */
        const val ENDURANCE_MAX = 1f

        /** 麻木座宽闸门：座宽严格小于 200mm 才计入（判据④）。 */
        const val NUMBED_WIDTH_GATE = 200f
    }

    /** 当前怜座快照（不可变，外部只读）。 */
    var state: MisericordState = MisericordState(
        spec = MisericordSpec(seatWidthMm = WIDTH_MIN, reclineDeg = RECLINE_MIN),
        endurance = 0f,
        numbed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingmisericordStage = ReadingmisericordStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingmisericordMark = ReadingmisericordMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingmisericordStats = ReadingmisericordStats.Empty
        private set

    /** 当前座宽（已钳制）。 */
    private var width: Float = WIDTH_MIN

    /** 当前倚靠角（已钳制）。 */
    private var recline: Int = RECLINE_MIN

    /** 是否已设座宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设倚靠；未设前不触发麻木标记，避免空数据误报。 */
    private var reclineKnown: Boolean = false

    /** 当前麻木标记（快照回读）。 */
    private var numbed: Boolean = false

    /** 当前耐受（快照回读）。 */
    private var endurance: Float = 0f

    /** 上一条原始座宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始倚靠角；用于判据⑤幂等比对。 */
    private var rawRecline: Int? = null

    /** 降级置位：发生过 clamped / numbed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingmisericordEvent): MisericordState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingmisericordEvent.SetWidth -> onSetWidth(event.v)
            is ReadingmisericordEvent.SetRecline -> onSetRecline(event.n)
            ReadingmisericordEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(v: Float): MisericordState {
        if (stage == ReadingmisericordStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("座宽非有限值：$v")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同座宽同倚靠幂等，早退不改状态，避免重复累加麻木 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == v && rawRecline != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingmisericordMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        width = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v

        recomputeEndurance()
        // 麻木由座宽闸门单独判定：宽度事件只回读快照标记，不重复累计麻木计数，避免同态双计。
        numbed = width < NUMBED_WIDTH_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingmisericordMark.CLAMPED
        } else {
            lastMark = ReadingmisericordMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRecline(n: Int): MisericordState {
        if (stage == ReadingmisericordStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座宽时倚靠上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        reclineKnown = true

        // 判据⑤：连续同倚靠同座宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawRecline != null && rawRecline == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingmisericordMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RECLINE_MIN || n > RECLINE_MAX
        recline = n.coerceIn(RECLINE_MIN, RECLINE_MAX)
        rawRecline = n

        recomputeEndurance()
        numbed = width < NUMBED_WIDTH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingmisericordMark.CLAMPED
            }
            numbed -> {
                degraded = true
                stats = stats.copy(numbedCount = stats.numbedCount + 1)
                lastMark = ReadingmisericordMark.NUMBED
            }
            else -> lastMark = ReadingmisericordMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：endurance = min(1, 座宽/520×0.55 + 倚靠/45×0.45)，再钳到 [0, 1]。 */
    private fun recomputeEndurance() {
        val widthPart = width / WIDTH_FULL * WIDTH_WEIGHT
        val reclinePart = recline.toFloat() / RECLINE_FULL * RECLINE_WEIGHT
        endurance = min(ENDURANCE_MAX, (widthPart + reclinePart).coerceIn(ENDURANCE_MIN, ENDURANCE_MAX))
    }

    private fun onReset(): MisericordState {
        width = WIDTH_MIN
        recline = RECLINE_MIN
        widthKnown = false
        reclineKnown = false
        numbed = false
        endurance = 0f
        rawWidth = null
        rawRecline = null
        degraded = false
        stage = ReadingmisericordStage.Empty
        reason = null
        lastMark = ReadingmisericordMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingmisericordStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ReadingmisericordStage.Empty
            degraded -> ReadingmisericordStage.Degraded
            else -> ReadingmisericordStage.Ready
        }
    }

    private fun reject(): MisericordState {
        lastMark = ReadingmisericordMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingmisericordStage.Failed
        lastMark = ReadingmisericordMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): MisericordState {
        state = MisericordState(
            spec = MisericordSpec(seatWidthMm = width, reclineDeg = recline),
            endurance = endurance,
            numbed = numbed,
        )
        return state
    }
}
