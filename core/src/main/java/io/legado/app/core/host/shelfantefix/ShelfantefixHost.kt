package io.legado.app.core.host.shelfantefix

import kotlin.math.min

/**
 * 书架瓦檐尖饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，尖饰数 / 仰角钳制、
 * 天际韵律折算与断脊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① finialCount 钳到 [1, 24]，越界计 clamped。
 * - ② tiltDeg 钳到 [0, 60]，越界计 clamped。
 * - ③ skyline = min(1, 尖饰数/24×0.6 + 仰角/60×0.4)，钳到 [0, 1]。
 * - ④ tiltDeg > 45 时 ridgeBroken=true，计 ridgeBroken。
 * - ⑤ 同尖饰同仰角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / ridgeBroken）/ Empty（未设尖饰）/ Failed。
 */
class ShelfantefixHost {

    private companion object {
        /** 尖饰数下限（判据①）。 */
        const val FINIALS_MIN = 1

        /** 尖饰数上限（判据①）。 */
        const val FINIALS_MAX = 24

        /** 尖饰数折算基准：24 个时尖饰项为 1（判据③）。 */
        const val FINIALS_BASE = 24f

        /** 仰角下限（度，判据②）。 */
        const val TILT_MIN = 0f

        /** 仰角上限（度，判据②）。 */
        const val TILT_MAX = 60f

        /** 仰角折算基准：60° 时仰角项为 1（判据③）。 */
        const val TILT_BASE = 60f

        /** 尖饰项权重（判据③）。 */
        const val FINIALS_WEIGHT = 0.6f

        /** 仰角项权重（判据③）。 */
        const val TILT_WEIGHT = 0.4f

        /** 天际韵律下限（判据③）。 */
        const val SKY_MIN = 0f

        /** 天际韵律上限（判据③）。 */
        const val SKY_MAX = 1f

        /** 断脊闸门：仰角严格大于 45° 才计入（判据④）。 */
        const val RIDGE_GATE = 45f
    }

    /** 当前瓦檐尖饰快照（不可变，外部只读）。 */
    var state: AntefixState = AntefixState(
        spec = AntefixSpec(finialCount = FINIALS_MIN, tiltDeg = TILT_MIN),
        skyline = 0f,
        ridgeBroken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfantefixStage = ShelfantefixStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfantefixMark = ShelfantefixMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfantefixStats = ShelfantefixStats.Empty
        private set

    /** 当前尖饰数（已钳制）。 */
    private var finials: Int = FINIALS_MIN

    /** 当前仰角（已钳制）。 */
    private var tilt: Float = TILT_MIN

    /** 是否已设尖饰数（判据⑥ Empty 口径）。 */
    private var finialsKnown: Boolean = false

    /** 是否已设仰角；未设前不触发断脊标记，避免空数据误报。 */
    private var tiltKnown: Boolean = false

    /** 当前断脊标记（快照回读）。 */
    private var broken: Boolean = false

    /** 当前天际韵律（快照回读）。 */
    private var skyline: Float = 0f

    /** 上一条原始尖饰数；用于判据⑤幂等比对。 */
    private var rawFinials: Int? = null

    /** 上一条原始仰角；用于判据⑤幂等比对。 */
    private var rawTilt: Float? = null

    /** 降级置位：发生过 clamped / ridgeBroken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfantefixEvent): AntefixState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfantefixEvent.SetFinials -> onSetFinials(event.n)
            is ShelfantefixEvent.SetTilt -> onSetTilt(event.a)
            ShelfantefixEvent.Reset -> onReset()
        }
    }

    private fun onSetFinials(n: Int): AntefixState {
        if (stage == ShelfantefixStage.Failed) {
            return reject()
        }
        finialsKnown = true

        // 判据⑤：连续同尖饰同仰角幂等，早退不改状态，避免重复累加断脊 / 钳制计数。
        val idempotent = rawFinials != null && rawFinials == n && rawTilt != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfantefixMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < FINIALS_MIN || n > FINIALS_MAX
        finials = n.coerceIn(FINIALS_MIN, FINIALS_MAX)
        rawFinials = n

        recomputeSkyline()
        // 断脊由仰角闸门判定：尖饰事件只回读快照标记，不重复累计断脊计数，避免同态双计。
        broken = tiltKnown && tilt > RIDGE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfantefixMark.CLAMPED
        } else {
            lastMark = ShelfantefixMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTilt(a: Float): AntefixState {
        if (stage == ShelfantefixStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("仰角非有限值：$a")
            return state
        }
        // 判据⑥：未设尖饰数时仰角上报被拒，快照保持 Empty。
        if (!finialsKnown) {
            return reject()
        }
        tiltKnown = true

        // 判据⑤：连续同仰角同尖饰幂等，早退不改状态。
        val idempotent = rawFinials != null && rawTilt != null && rawTilt == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfantefixMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < TILT_MIN || a > TILT_MAX
        tilt = a.coerceIn(TILT_MIN, TILT_MAX)
        rawTilt = a

        recomputeSkyline()
        broken = tilt > RIDGE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfantefixMark.CLAMPED
            }
            broken -> {
                degraded = true
                stats = stats.copy(ridgeBrokenCount = stats.ridgeBrokenCount + 1)
                lastMark = ShelfantefixMark.RIDGE_BROKEN
            }
            else -> lastMark = ShelfantefixMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：天际韵律 = min(1, 尖饰数/24×0.6 + 仰角/60×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSkyline() {
        val finialsPart = finials.toFloat() / FINIALS_BASE * FINIALS_WEIGHT
        val tiltPart = tilt / TILT_BASE * TILT_WEIGHT
        val rawSkyline = finialsPart + tiltPart
        skyline = min(SKY_MAX, rawSkyline.coerceIn(SKY_MIN, SKY_MAX))
    }

    private fun onReset(): AntefixState {
        finials = FINIALS_MIN
        tilt = TILT_MIN
        finialsKnown = false
        tiltKnown = false
        broken = false
        skyline = 0f
        rawFinials = null
        rawTilt = null
        degraded = false
        stage = ShelfantefixStage.Empty
        reason = null
        lastMark = ShelfantefixMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfantefixStage.Failed) {
            return
        }
        stage = when {
            !finialsKnown -> ShelfantefixStage.Empty
            degraded -> ShelfantefixStage.Degraded
            else -> ShelfantefixStage.Ready
        }
    }

    private fun reject(): AntefixState {
        lastMark = ShelfantefixMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfantefixStage.Failed
        lastMark = ShelfantefixMark.INVALID
    }

    private fun publish(): AntefixState {
        state = AntefixState(
            spec = AntefixSpec(finialCount = finials, tiltDeg = tilt),
            skyline = skyline,
            ridgeBroken = broken,
        )
        return state
    }
}
